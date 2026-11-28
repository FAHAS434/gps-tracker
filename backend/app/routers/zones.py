from fastapi import APIRouter, Depends, HTTPException, Response, status
from sqlalchemy import func, select
from sqlalchemy.orm import Session

from app.database import get_db
from app.dependencies import get_current_user
from app.models.user import User, UserRole
from app.models.vehicle import Vehicle
from app.models.zone import Zone
from app.routers.vehicles import _get_vehicle_for_user
from app.schemas.zone import ZoneCreate, ZoneOut

router = APIRouter(tags=["zones"])

MAX_ZONES_PER_VEHICLE = 20


@router.get("/vehicles/{vehicle_id}/zones", response_model=list[ZoneOut])
def list_zones(
    vehicle_id: int,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> list[Zone]:
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    return list(db.scalars(select(Zone).where(Zone.vehicle_id == vehicle.id).order_by(Zone.id)))


@router.post("/vehicles/{vehicle_id}/zones", response_model=ZoneOut, status_code=status.HTTP_201_CREATED)
def create_zone(
    vehicle_id: int,
    data: ZoneCreate,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> Zone:
    """Le CLIENT peut créer des zones pour ses propres véhicules (l'admin pour tous)."""
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    count = db.scalar(select(func.count()).select_from(Zone).where(Zone.vehicle_id == vehicle.id))
    if count >= MAX_ZONES_PER_VEHICLE:
        raise HTTPException(status_code=status.HTTP_409_CONFLICT,
                            detail=f"Maximum {MAX_ZONES_PER_VEHICLE} zones par véhicule")
    zone = Zone(vehicle_id=vehicle.id, **data.model_dump())
    db.add(zone)
    db.commit()
    db.refresh(zone)
    return zone


@router.delete("/zones/{zone_id}", status_code=status.HTTP_204_NO_CONTENT)
def delete_zone(
    zone_id: int,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> Response:
    zone = db.get(Zone, zone_id)
    if zone is not None and current_user.role != UserRole.admin:
        owner = db.get(Vehicle, zone.vehicle_id)
        if owner is None or owner.user_id != current_user.id:
            zone = None  # zone d'un autre client : 404 (on ne révèle pas qu'elle existe)
    if zone is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Zone introuvable")
    db.delete(zone)
    db.commit()
    return Response(status_code=status.HTTP_204_NO_CONTENT)
