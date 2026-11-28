"""Carte de la flotte : dernière position de TOUS les véhicules en une requête.

Sert notamment à vérifier qu'un boîtier qui vient d'être installé émet bien.
"""

from datetime import datetime

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.database import get_db
from app.dependencies import get_current_user
from app.models.user import User, UserRole
from app.models.vehicle import Vehicle
from app.services import positions

router = APIRouter(prefix="/fleet", tags=["fleet"])

ONLINE_MINUTES = 10  # position de moins de 10 min = boîtier en ligne

# Statuts : online | stale (silencieux depuis > 10 min) | no_position (jamais émis)
#           | unknown_device (IMEI inconnu dans Traccar) | error (source GPS injoignable)


class FleetVehicleOut(BaseModel):
    vehicle_id: int
    name: str
    plate: str
    imei: str
    user_id: int
    owner_name: str
    status: str
    detail: str | None = None
    latitude: float | None = None
    longitude: float | None = None
    speed_kmh: float | None = None
    moving: bool | None = None
    timestamp: datetime | None = None
    minutes_ago: int | None = None


@router.get("/positions", response_model=list[FleetVehicleOut])
def fleet_positions(
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> list[FleetVehicleOut]:
    """Admin : tous les véhicules. Client : les siens."""
    query = select(Vehicle, User).join(User, User.id == Vehicle.user_id).order_by(Vehicle.id)
    if current_user.role != UserRole.admin:
        query = query.where(Vehicle.user_id == current_user.id)
    now = positions.local_now()
    result = []
    for vehicle, owner in db.execute(query):
        item = FleetVehicleOut(vehicle_id=vehicle.id, name=vehicle.name, plate=vehicle.plate, imei=vehicle.imei,
                               user_id=vehicle.user_id, owner_name=owner.name, status="error")
        try:
            point = positions.get_latest_position(vehicle)
        except HTTPException as exc:
            detail = str(exc.detail)
            if exc.status_code == 404:
                item.status = "unknown_device" if "IMEI" in detail else "no_position"
            item.detail = detail
            result.append(item)
            continue
        minutes = max(0, int((now - point.timestamp).total_seconds() // 60))
        item.status = "online" if minutes < ONLINE_MINUTES else "stale"
        item.latitude, item.longitude = point.latitude, point.longitude
        item.speed_kmh, item.moving, item.timestamp = point.speed_kmh, point.moving, point.timestamp
        item.minutes_ago = minutes
        result.append(item)
    return result

