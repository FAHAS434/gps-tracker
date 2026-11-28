from fastapi import APIRouter, Depends, Query
from sqlalchemy import select, update
from sqlalchemy.orm import Session

from app.database import get_db
from app.dependencies import get_current_user
from app.models.alert import Alert
from app.models.user import User, UserRole
from app.models.vehicle import Vehicle
from app.schemas.alert import AlertOut, MarkReadIn, MarkReadOut
from app.services.alerts import check_vehicles

router = APIRouter(prefix="/alerts", tags=["alerts"])


def _visible_vehicles(user: User, db: Session) -> list[Vehicle]:
    query = select(Vehicle)
    if user.role != UserRole.admin:
        query = query.where(Vehicle.user_id == user.id)
    return list(db.scalars(query))


@router.get("", response_model=list[AlertOut])
def list_alerts(
    vehicle_id: int | None = None,
    unread_only: bool = False,
    limit: int = Query(default=100, ge=1, le=500),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> list[AlertOut]:
    """Alertes des véhicules de l'utilisateur (admin : tous), les plus récentes d'abord."""
    vehicles = _visible_vehicles(current_user, db)
    # Rattrapage : analyse les points reçus depuis le dernier contrôle
    # (utile si le serveur était en veille et la vérification de fond arrêtée).
    check_vehicles(db, vehicles)

    ids = [v.id for v in vehicles if vehicle_id is None or v.id == vehicle_id]
    names = {v.id: v.name for v in vehicles}
    if not ids:
        return []
    query = select(Alert).where(Alert.vehicle_id.in_(ids))
    if unread_only:
        query = query.where(Alert.read.is_(False))
    query = query.order_by(Alert.occurred_at.desc(), Alert.id.desc()).limit(limit)
    return [
        AlertOut(
            id=a.id, vehicle_id=a.vehicle_id, vehicle_name=names[a.vehicle_id], type=a.type,
            message=a.message, occurred_at=a.occurred_at, latitude=a.latitude, longitude=a.longitude,
            speed_kmh=a.speed_kmh, limit_kmh=a.limit_kmh, zone_name=a.zone_name, read=a.read,
        )
        for a in db.scalars(query)
    ]


@router.post("/mark-read", response_model=MarkReadOut)
def mark_read(
    data: MarkReadIn,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> MarkReadOut:
    """Marque comme lues les alertes données (ou toutes) parmi celles visibles."""
    vehicle_ids = [v.id for v in _visible_vehicles(current_user, db)]
    query = update(Alert).where(Alert.vehicle_id.in_(vehicle_ids), Alert.read.is_(False))
    if data.ids is not None:
        query = query.where(Alert.id.in_(data.ids))
    result = db.execute(query.values(read=True))
    db.commit()
    return MarkReadOut(updated=result.rowcount or 0)
