"""Point d'entrée unique pour récupérer les positions d'un véhicule.

- SIMULATION=true  : positions simulées autour de Casablanca
- SIMULATION=false : positions réelles lues dans Traccar (TRACCAR_URL), véhicule
  relié à l'appareil Traccar par son IMEI
Les routes n'ont pas à savoir d'où viennent les positions.
"""

from datetime import date, datetime, time, timedelta
from zoneinfo import ZoneInfo

from fastapi import HTTPException, status

from app.config import settings
from app.models.vehicle import Vehicle
from app.services import simulation
from app.services.simulation import GpsPoint
from app.services.traccar import TraccarClient, TraccarDeviceNotFound, TraccarError


def local_now() -> datetime:
    return datetime.now(ZoneInfo(settings.timezone))


# ---------- Client Traccar (remplaçable dans les tests) ----------

_traccar_client: TraccarClient | None = None


def get_traccar_client() -> TraccarClient:
    global _traccar_client
    if _traccar_client is None:
        _traccar_client = TraccarClient(
            settings.traccar_url,
            token=settings.traccar_token,
            user=settings.traccar_user,
            password=settings.traccar_password,
            timeout=settings.traccar_timeout,
        )
    return _traccar_client


def set_traccar_client(client: TraccarClient | None) -> None:
    """Pour les tests : injecter un client relié à un faux serveur Traccar."""
    global _traccar_client
    _traccar_client = client


def is_simulation() -> bool:
    return settings.simulation


def _ensure_source_available() -> None:
    if not settings.simulation and not settings.traccar_url:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Source de positions non configurée : mettre SIMULATION=true, "
            "ou renseigner TRACCAR_URL pour le mode réel.",
        )


def _traccar_call(func, *args):
    """Appelle Traccar et traduit ses erreurs en réponses HTTP claires."""
    try:
        return func(*args)
    except TraccarDeviceNotFound as exc:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail=str(exc))
    except TraccarError as exc:
        raise HTTPException(status_code=status.HTTP_503_SERVICE_UNAVAILABLE, detail=str(exc))


def _tz() -> ZoneInfo:
    return ZoneInfo(settings.timezone)


def get_latest_position(vehicle: Vehicle) -> GpsPoint:
    _ensure_source_available()
    if settings.simulation:
        return simulation.get_latest(vehicle.imei, local_now())
    point = _traccar_call(get_traccar_client().latest, vehicle.imei, _tz())
    if point is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Aucune position reçue de ce traceur pour l'instant",
        )
    return point


def get_position_history(vehicle: Vehicle, day: date) -> list[GpsPoint]:
    _ensure_source_available()
    now = local_now()
    if day > now.date():
        raise HTTPException(status_code=422, detail="La date ne peut pas être dans le futur")
    if settings.simulation:
        return simulation.get_history(vehicle.imei, day, now)
    start = datetime.combine(day, time(0, 0), tzinfo=_tz())
    end = min(start + timedelta(days=1) - timedelta(seconds=1), now)
    return _traccar_call(get_traccar_client().history, vehicle.imei, start, end, _tz())


def get_points_between(vehicle: Vehicle, start: datetime, end: datetime) -> list[GpsPoint]:
    """Points GPS dans l'intervalle ]start, end] (utilisé par la détection des alertes)."""
    _ensure_source_available()
    if settings.simulation:
        points: list[GpsPoint] = []
        day = start.astimezone(_tz()).date()
        while day <= end.astimezone(_tz()).date():
            points += simulation.generate_day(vehicle.imei, day, _tz())
            day += timedelta(days=1)
        return [p for p in points if start < p.timestamp <= end]
    return [
        p for p in _traccar_call(get_traccar_client().history, vehicle.imei, start, end, _tz())
        if start < p.timestamp <= end
    ]
