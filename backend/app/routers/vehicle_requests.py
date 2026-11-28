"""Demandes d'ajout de véhicule : le client demande, l'atelier (admin) crée le véhicule."""

from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException, Query, status
from sqlalchemy import func, select
from sqlalchemy.orm import Session

from app.database import get_db
from app.dependencies import get_current_user, require_admin
from app.models.user import User, UserRole
from app.models.vehicle_request import STATUS_DONE, STATUS_PENDING, VehicleRequest
from app.schemas.vehicle_request import VehicleRequestCreate, VehicleRequestOut

router = APIRouter(prefix="/vehicle-requests", tags=["vehicle-requests"])

MAX_PENDING_PER_USER = 5  # évite les envois répétés par erreur


def _out(req: VehicleRequest, user: User) -> VehicleRequestOut:
    return VehicleRequestOut(
        id=req.id, user_id=req.user_id, user_name=user.name, user_email=user.email, brand=req.brand,
        model=req.model, plate=req.plate, status=req.status, created_at=req.created_at, handled_at=req.handled_at,
    )


@router.post("", response_model=VehicleRequestOut, status_code=status.HTTP_201_CREATED)
def create_request(
    data: VehicleRequestCreate,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> VehicleRequestOut:
    """Le client demande l'ajout d'un véhicule (il ne peut pas le créer lui-même)."""
    pending = db.scalar(select(func.count()).select_from(VehicleRequest).where(
        VehicleRequest.user_id == current_user.id, VehicleRequest.status == STATUS_PENDING))
    if pending >= MAX_PENDING_PER_USER:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail=f"Vous avez déjà {MAX_PENDING_PER_USER} demandes en attente : l'atelier va les traiter",
        )
    req = VehicleRequest(user_id=current_user.id, brand=data.brand, model=data.model, plate=data.plate.upper())
    db.add(req)
    db.commit()
    db.refresh(req)
    return _out(req, current_user)


@router.get("", response_model=list[VehicleRequestOut])
def list_requests(
    status_filter: str | None = Query(default=None, alias="status", pattern="^(pending|done)$"),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> list[VehicleRequestOut]:
    """Client : ses demandes. Admin : toutes. Les plus récentes d'abord."""
    query = select(VehicleRequest, User).join(User, User.id == VehicleRequest.user_id)
    if current_user.role != UserRole.admin:
        query = query.where(VehicleRequest.user_id == current_user.id)
    if status_filter:
        query = query.where(VehicleRequest.status == status_filter)
    query = query.order_by(VehicleRequest.created_at.desc(), VehicleRequest.id.desc())
    return [_out(req, user) for req, user in db.execute(query)]


@router.post("/{request_id}/done", response_model=VehicleRequestOut)
def mark_done(
    request_id: int,
    admin: User = Depends(require_admin),
    db: Session = Depends(get_db),
) -> VehicleRequestOut:
    """Admin : marque la demande comme traitée."""
    req = db.get(VehicleRequest, request_id)
    if req is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Demande introuvable")
    if req.status != STATUS_DONE:
        req.status = STATUS_DONE
        req.handled_at = datetime.now(timezone.utc)
        req.handled_by = admin.id
        db.commit()
        db.refresh(req)
    return _out(req, db.get(User, req.user_id))
