"""Écran véhicule : trajets du jour (+ résumé) et état actuel (adresse, boîtier)."""

import time
from datetime import date, datetime, timedelta

from fastapi import APIRouter, Depends, HTTPException, Query
from sqlalchemy.orm import Session

from app.config import settings
from app.database import get_db
from app.dependencies import get_current_user
from app.models.user import User
from app.models.vehicle import Vehicle
from app.routers.vehicles import _get_vehicle_for_user
from app.schemas.vehicle_day import DayTripsOut, DaySummaryOut, DeviceOut, PlaceOut, TripOut, VehicleStatusOut
from app.services import geocoding, positions
from app.services.reports import stats_from_points
from app.services.simulation import GpsPoint
from app.services.traccar import TraccarError
from app.services.trips import detect_trips

router = APIRouter(prefix="/vehicles", tags=["vehicle-day"])

GEOCODE_PER_REQUEST = 4          # requêtes Nominatim max par appel (le reste vient du cache)
STOPPED_CACHE_SECONDS = 60       # "à l'arrêt depuis" : recalculé au plus 1 fois par minute
_stopped_cache: dict[int, tuple[float, datetime | None, bool]] = {}


def clear_caches() -> None:
    _stopped_cache.clear()


def _place(db: Session, point: GpsPoint, budget: geocoding.Budget) -> PlaceOut:
    return PlaceOut(latitude=point.latitude, longitude=point.longitude, time=point.timestamp,
                    address=geocoding.reverse(db, point.latitude, point.longitude, budget))


@router.get("/{vehicle_id}/trips", response_model=DayTripsOut)
def day_trips(
    vehicle_id: int,
    day: date = Query(alias="date", description="Jour au format YYYY-MM-DD"),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> DayTripsOut:
    """Trajets du jour (départ -> arrivée, heures, durée, km) et résumé."""
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    points = positions.get_position_history(vehicle, day)
    trips = detect_trips(points)
    stats = stats_from_points(day, points)
    budget = geocoding.Budget(GEOCODE_PER_REQUEST)
    # Les trajets les plus récents d'abord pour l'adresse (budget limité)
    out = []
    for t in reversed(trips):
        out.append(TripOut(start=_place(db, t.start, budget), end=_place(db, t.end, budget),
                           distance_km=t.distance_km, duration_minutes=t.duration_minutes,
                           max_speed_kmh=t.max_speed_kmh, ongoing=t.ongoing))
    out.reverse()
    return DayTripsOut(
        vehicle_id=vehicle.id, date=day, simulated=settings.simulation,
        summary=DaySummaryOut(distance_km=stats.distance_km, driving_minutes=stats.driving_minutes,
                              max_speed_kmh=stats.max_speed_kmh, stops=max(0, len(trips) - 1),
                              trips=len(trips)),
        trips=out,
    )


def gsm_bars(value) -> int | None:
    """Signal GSM -> 0 à 5 barres (les traceurs l'envoient sous des formes différentes)."""
    if value is None:
        return None
    try:
        v = float(value)
    except (TypeError, ValueError):
        return None
    if v < 0:                      # dBm (-113 très faible ... -51 excellent)
        return max(0, min(5, round((v + 113) / 62 * 5)))
    if v <= 5:                     # déjà en barres
        return int(v)
    return max(0, min(5, round(min(v, 31) / 31 * 5)))  # CSQ 0..31


def _number(attrs: dict, key: str) -> float | None:
    try:
        return round(float(attrs[key]), 2) if attrs.get(key) is not None else None
    except (TypeError, ValueError):
        return None


def _device(vehicle: Vehicle, point: GpsPoint) -> DeviceOut:
    if settings.simulation:
        # Valeurs vraisemblables : alternateur en charge quand le moteur tourne
        return DeviceOut(online=True, last_communication=point.timestamp,
                         external_voltage=13.9 if point.ignition else 12.6, battery_voltage=4.1,
                         battery_level=96, satellites=10 if point.moving else 8, gsm_signal=4)
    client = positions.get_traccar_client()
    try:
        device = client.device(vehicle.imei)
        raw = client.latest_raw(vehicle.imei) or {}
    except TraccarError:
        return DeviceOut(online=None, last_communication=None, external_voltage=None, battery_voltage=None,
                         battery_level=None, satellites=None, gsm_signal=None)
    attrs = raw.get("attributes") or {}
    last = device.get("lastUpdate")
    level = _number(attrs, "batteryLevel")
    sats = _number(attrs, "sat")
    return DeviceOut(
        online={"online": True, "offline": False}.get(device.get("status")),
        last_communication=datetime.fromisoformat(last.replace("Z", "+00:00")) if last else None,
        external_voltage=_number(attrs, "power"),
        battery_voltage=_number(attrs, "battery"),
        battery_level=int(level) if level is not None else None,
        satellites=int(sats) if sats is not None else None,
        gsm_signal=gsm_bars(attrs.get("rssi")),
    )


def _stopped_since(vehicle: Vehicle, point: GpsPoint) -> tuple[datetime | None, bool]:
    """Depuis quand le véhicule est à l'arrêt (cherche sur 24 h ; mis en cache 1 min)."""
    if point.moving:
        return None, False
    cached = _stopped_cache.get(vehicle.id)
    if cached and time.monotonic() - cached[0] < STOPPED_CACHE_SECONDS:
        return cached[1], cached[2]
    now = positions.local_now()
    points = positions.get_points_between(vehicle, now - timedelta(hours=24), now)
    since, over_24h = None, False
    for previous, following in zip(reversed(points[:-1]), reversed(points)):
        if previous.moving:
            since = following.timestamp
            break
    if since is None:
        over_24h = True
        since = points[0].timestamp if points else None
    _stopped_cache[vehicle.id] = (time.monotonic(), since, over_24h)
    return since, over_24h


@router.get("/{vehicle_id}/status", response_model=VehicleStatusOut)
def vehicle_status(
    vehicle_id: int,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> VehicleStatusOut:
    """Panneau "Maintenant" + "Boîtier"."""
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    point = positions.get_latest_position(vehicle)
    try:
        since, over_24h = _stopped_since(vehicle, point)
    except HTTPException:
        since, over_24h = None, False
    return VehicleStatusOut(
        vehicle_id=vehicle.id, simulated=settings.simulation, timestamp=point.timestamp,
        latitude=point.latitude, longitude=point.longitude,
        address=geocoding.reverse(db, point.latitude, point.longitude, geocoding.Budget(1)),
        speed_kmh=point.speed_kmh, course=point.course, moving=point.moving, ignition=point.ignition,
        stopped_since=since, stopped_more_than_24h=over_24h, device=_device(vehicle, point),
    )


