"""Vitesse de la journée, bilan kilométrage (jour / semaine / mois) et consommation estimée."""

from datetime import date, datetime, timedelta

from fastapi import APIRouter, Depends, Query
from sqlalchemy.orm import Session

from app.config import settings
from app.database import get_db
from app.dependencies import get_current_user
from app.models.user import User
from app.models.vehicle import Vehicle
from app.routers.vehicles import _get_vehicle_for_user
from app.schemas.stats import MileageOut, OverspeedOut, PeriodOut, SpeedDayOut, SpeedPointOut
from app.schemas.vehicle import FuelSettings, VehicleOut
from app.services import fuel, positions
from app.services.reports import days_stats
from app.services.simulation import GpsPoint

router = APIRouter(prefix="/vehicles", tags=["stats"])

BUCKET_MINUTES = 2   # graphique : une valeur (la plus haute) toutes les 2 minutes


# ---------------------------------------------------------------- vitesse

def speed_points(points: list[GpsPoint]) -> list[SpeedPointOut]:
    """Réduit la courbe à 1 point / 2 min en gardant la vitesse MAX de chaque tranche
    (les pics restent visibles sur le graphique)."""
    buckets: dict[int, GpsPoint] = {}
    for p in points:
        local = p.timestamp
        key = (local.hour * 60 + local.minute) // BUCKET_MINUTES
        best = buckets.get(key)
        if best is None or p.speed_kmh > best.speed_kmh:
            buckets[key] = p
    return [SpeedPointOut(time=p.timestamp, speed_kmh=round(p.speed_kmh, 1))
            for _, p in sorted(buckets.items())]


def overspeeds(points: list[GpsPoint], limit: int | None) -> list[OverspeedOut]:
    """Épisodes où la vitesse dépasse la limite (points consécutifs au-dessus)."""
    if not limit:
        return []
    result: list[OverspeedOut] = []
    episode: list[GpsPoint] = []
    for p in points + [None]:
        if p is not None and p.speed_kmh > limit:
            episode.append(p)
            continue
        if episode:
            start, end = episode[0].timestamp, episode[-1].timestamp
            result.append(OverspeedOut(
                start=start, end=end,
                max_speed_kmh=round(max(e.speed_kmh for e in episode), 1),
                duration_minutes=max(1, round((end - start).total_seconds() / 60)),
            ))
            episode = []
    return result


@router.get("/{vehicle_id}/speed", response_model=SpeedDayOut)
def speed_day(
    vehicle_id: int,
    day: date = Query(alias="date", description="Jour au format YYYY-MM-DD"),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> SpeedDayOut:
    """Courbe de vitesse de la journée, vitesse max et dépassements de la limite."""
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    points = positions.get_position_history(vehicle, day)
    top = max(points, key=lambda p: p.speed_kmh, default=None)
    return SpeedDayOut(
        vehicle_id=vehicle.id, date=day, simulated=settings.simulation,
        speed_limit_kmh=vehicle.speed_limit_kmh,
        max_speed_kmh=round(top.speed_kmh, 1) if top else 0.0,
        max_speed_at=top.timestamp if top and top.speed_kmh > 0 else None,
        points=speed_points(points),
        overspeeds=overspeeds(points, vehicle.speed_limit_kmh),
    )


# ---------------------------------------------------------------- bilan kilométrage

def period_bounds(today: date) -> list[tuple[str, date, date, date, date]]:
    """(nom, début, fin, début précédent, fin précédente). La période précédente a la même
    longueur : semaine du lundi à aujourd'hui vs mêmes jours de la semaine dernière ;
    mois du 1er à aujourd'hui vs 1er au même jour du mois dernier."""
    monday = today - timedelta(days=today.weekday())
    first = today.replace(day=1)
    prev_month_last = first - timedelta(days=1)
    prev_first = prev_month_last.replace(day=1)
    prev_same_day = prev_first.replace(day=min(today.day, prev_month_last.day))
    return [
        ("day", today, today, today - timedelta(days=1), today - timedelta(days=1)),
        ("week", monday, today, monday - timedelta(days=7), today - timedelta(days=7)),
        ("month", first, today, prev_first, prev_same_day),
    ]


def _km(by_day: dict[date, float], start: date, end: date) -> float:
    return round(sum(km for d, km in by_day.items() if start <= d <= end), 1)


@router.get("/{vehicle_id}/mileage", response_model=MileageOut)
def mileage(vehicle_id: int, current_user: User = Depends(get_current_user),
            db: Session = Depends(get_db)) -> MileageOut:
    """Kilomètres du jour, de la semaine et du mois + comparaison avec la période précédente,
    avec litres et coût estimés si la consommation est réglée."""
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    today = positions.local_now().date()
    bounds = period_bounds(today)
    first_needed = min(b[3] for b in bounds)
    by_day = {row.day: row.distance_km for row in days_stats(vehicle, first_needed, today)}
    periods = []
    for name, start, end, p_start, p_end in bounds:
        km, prev = _km(by_day, start, end), _km(by_day, p_start, p_end)
        periods.append(PeriodOut(
            period=name, start=start, end=end, distance_km=km,
            previous_start=p_start, previous_end=p_end, previous_km=prev,
            change_km=round(km - prev, 1),
            change_percent=round((km - prev) / prev * 100) if prev > 0 else None,
            fuel_liters=fuel.liters(vehicle, km), fuel_cost_dh=fuel.cost_dh(vehicle, km),
            previous_fuel_cost_dh=fuel.cost_dh(vehicle, prev),
        ))
    return MileageOut(vehicle_id=vehicle.id, simulated=settings.simulation,
                      fuel_consumption_l100=vehicle.fuel_consumption_l100,
                      fuel_price_dh=vehicle.fuel_price_dh, periods=periods)


# ---------------------------------------------------------------- consommation

@router.put("/{vehicle_id}/fuel", response_model=VehicleOut)
def set_fuel(vehicle_id: int, data: FuelSettings, current_user: User = Depends(get_current_user),
             db: Session = Depends(get_db)) -> Vehicle:
    """Règle la consommation (L/100 km) et le prix du litre (DH). Propriétaire ou admin."""
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    vehicle.fuel_consumption_l100 = data.fuel_consumption_l100
    vehicle.fuel_price_dh = data.fuel_price_dh
    db.commit()
    db.refresh(vehicle)
    return vehicle
