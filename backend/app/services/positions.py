"""Point d'entrée unique pour récupérer les positions d'un véhicule.

Aujourd'hui : simulation. Plus tard : Traccar (même interface, on changera
uniquement ce fichier, pas les routes).
"""

from datetime import date, datetime
from zoneinfo import ZoneInfo

from fastapi import HTTPException, status

from app.config import settings
from app.models.vehicle import Vehicle
from app.services import simulation
from app.services.simulation import SimPoint


def local_now() -> datetime:
    return datetime.now(ZoneInfo(settings.timezone))


def _ensure_source_available() -> None:
    if not settings.simulation:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Source de positions non configurée (Traccar pas encore branché). "
            "Mettre SIMULATION=true dans .env pour le développement.",
        )


def get_latest_position(vehicle: Vehicle) -> SimPoint:
    _ensure_source_available()
    return simulation.get_latest(vehicle.imei, local_now())


def get_position_history(vehicle: Vehicle, day: date) -> list[SimPoint]:
    _ensure_source_available()
    now = local_now()
    if day > now.date():
        raise HTTPException(status_code=422, detail="La date ne peut pas être dans le futur")
    return simulation.get_history(vehicle.imei, day, now)
