"""Rapports de kilométrage : par jour (d'un mois) et par mois (d'une année).

- Simulation : calcul à partir des points simulés (un toutes les 2 min).
- Traccar : rapport "summary" de Traccar (/api/reports/summary, daily=true),
  une seule requête pour toute la période.
"""

from calendar import monthrange
from dataclasses import dataclass
from datetime import date, datetime, time, timedelta
from functools import lru_cache
from zoneinfo import ZoneInfo

from fastapi import HTTPException, status

from app.config import settings
from app.models.vehicle import Vehicle
from app.services import positions, simulation
from app.services.geo import distance_m
from app.services.simulation import GpsPoint
from app.services.traccar import KNOTS_TO_KMH, TraccarDeviceNotFound, TraccarError

MIN_SEGMENT_M = 50          # à l'arrêt, on ignore les petits déplacements (bruit GPS)
MAX_GAP_MINUTES = 10        # au-delà, un trou dans les données ne compte pas comme conduite


@dataclass
class DayStats:
    day: date
    distance_km: float = 0.0
    driving_minutes: int = 0
    max_speed_kmh: float = 0.0


def stats_from_points(day: date, points: list[GpsPoint]) -> DayStats:
    """Distance, temps de conduite et vitesse max d'une suite de points (triés)."""
    stats = DayStats(day)
    meters = 0.0
    minutes = 0.0
    for a, b in zip(points, points[1:]):
        d = distance_m(a.latitude, a.longitude, b.latitude, b.longitude)
        if a.moving or b.moving or d >= MIN_SEGMENT_M:
            meters += d
        if a.moving:
            minutes += min((b.timestamp - a.timestamp).total_seconds() / 60, MAX_GAP_MINUTES)
    stats.distance_km = round(meters / 1000, 1)
    stats.driving_minutes = round(minutes)
    stats.max_speed_kmh = round(max((p.speed_kmh for p in points), default=0.0), 1)
    return stats


@lru_cache(maxsize=4096)
def _simulated_past_day(imei: str, day: date, tz_name: str) -> DayStats:
    """Journée passée (ne change plus) : gardée en mémoire."""
    return stats_from_points(day, simulation.generate_day(imei, day, ZoneInfo(tz_name)))


def _simulated_day(imei: str, day: date, now: datetime) -> DayStats:
    if day < now.date():
        return _simulated_past_day(imei, day, settings.timezone)
    return stats_from_points(day, simulation.get_history(imei, day, now))


def _traccar_days(vehicle: Vehicle, first: date, last: date, now: datetime) -> dict[date, DayStats]:
    """Rapport "summary" journalier de Traccar entre first et last (inclus)."""
    tz = ZoneInfo(settings.timezone)
    start = datetime.combine(first, time(0, 0), tzinfo=tz)
    end = min(datetime.combine(last, time(23, 59, 59), tzinfo=tz), now)
    try:
        rows = positions.get_traccar_client().summary(vehicle.imei, start, end, daily=True)
    except TraccarDeviceNotFound as exc:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail=str(exc))
    except TraccarError as exc:
        raise HTTPException(status_code=status.HTTP_503_SERVICE_UNAVAILABLE, detail=str(exc))
    result: dict[date, DayStats] = {}
    for row in rows:
        raw = row.get("startTime")
        if not raw:
            continue
        day = datetime.fromisoformat(raw.replace("Z", "+00:00")).astimezone(tz).date()
        stats = result.setdefault(day, DayStats(day))
        stats.distance_km = round(stats.distance_km + float(row.get("distance") or 0) / 1000, 1)
        stats.driving_minutes += round(float(row.get("engineHours") or 0) / 60000)
        stats.max_speed_kmh = max(stats.max_speed_kmh, round(float(row.get("maxSpeed") or 0) * KNOTS_TO_KMH, 1))
    return result


def days_stats(vehicle: Vehicle, first: date, last: date) -> list[DayStats]:
    """Une ligne par jour de first à last (inclus), sans dépasser aujourd'hui."""
    positions._ensure_source_available()
    now = positions.local_now()
    last = min(last, now.date())
    if first > last:
        return []
    days = [first + timedelta(days=i) for i in range((last - first).days + 1)]
    if settings.simulation:
        return [_simulated_day(vehicle.imei, d, now) for d in days]
    found = _traccar_days(vehicle, first, last, now)
    return [found.get(d, DayStats(d)) for d in days]


def month_bounds(year: int, month: int) -> tuple[date, date]:
    return date(year, month, 1), date(year, month, monthrange(year, month)[1])
