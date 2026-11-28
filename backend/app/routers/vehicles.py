from datetime import date

from fastapi import APIRouter, Depends, HTTPException, Query, Response, status
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.database import get_db
from app.dependencies import get_current_user, require_admin
from app.models.user import User, UserRole
from app.models.vehicle import Vehicle
from app.config import settings
from app.schemas.position import PositionOut, VehicleHistoryOut, VehiclePositionOut
from app.schemas.vehicle import VehicleCreate, VehicleOut, VehicleUpdate
from app.services.positions import get_latest_position, get_position_history

router = APIRouter(prefix="/vehicles", tags=["vehicles"])


def _get_vehicle_for_user(vehicle_id: int, user: User, db: Session) -> Vehicle:
    """Renvoie le véhicule si l'utilisateur y a droit, sinon 404.

    Un client reçoit 404 (et non 403) pour le véhicule d'un autre :
    il ne peut même pas savoir que ce véhicule existe.
    """
    vehicle = db.get(Vehicle, vehicle_id)
    if vehicle is None or (user.role != UserRole.admin and vehicle.user_id != user.id):
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Véhicule introuvable")
    return vehicle


def _check_owner_exists(user_id: int, db: Session) -> None:
    if db.get(User, user_id) is None:
        raise HTTPException(
            status_code=422,
            detail=f"Utilisateur {user_id} introuvable",
        )


def _commit_or_conflict(db: Session) -> None:
    """Commit ; si plaque ou IMEI déjà utilisé -> 409."""
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Plaque ou IMEI déjà utilisé par un autre véhicule",
        )


# ---------- Lecture : admin = tout, client = ses véhicules ----------


@router.get("", response_model=list[VehicleOut])
def list_vehicles(
    user_id: int | None = None,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> list[Vehicle]:
    query = select(Vehicle).order_by(Vehicle.id)
    if current_user.role == UserRole.admin:
        # L'admin peut filtrer par propriétaire : /vehicles?user_id=2
        if user_id is not None:
            query = query.where(Vehicle.user_id == user_id)
    else:
        # Un client ne voit QUE ses véhicules (le paramètre user_id est ignoré)
        query = query.where(Vehicle.user_id == current_user.id)
    return list(db.scalars(query))


@router.get("/{vehicle_id}", response_model=VehicleOut)
def get_vehicle(
    vehicle_id: int,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> Vehicle:
    return _get_vehicle_for_user(vehicle_id, current_user, db)


# ---------- Positions GPS (mêmes droits que la lecture) ----------


@router.get("/{vehicle_id}/position", response_model=VehiclePositionOut)
def get_vehicle_position(
    vehicle_id: int,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> VehiclePositionOut:
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    point = get_latest_position(vehicle)
    return VehiclePositionOut(
        vehicle_id=vehicle.id, simulated=settings.simulation, **point.__dict__
    )


@router.get("/{vehicle_id}/history", response_model=VehicleHistoryOut)
def get_vehicle_history(
    vehicle_id: int,
    day: date = Query(alias="date", description="Jour au format YYYY-MM-DD"),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> VehicleHistoryOut:
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    points = get_position_history(vehicle, day)
    return VehicleHistoryOut(
        vehicle_id=vehicle.id,
        date=day,
        simulated=settings.simulation,
        count=len(points),
        positions=[PositionOut(**p.__dict__) for p in points],
    )


# ---------- Écriture : admin uniquement ----------


@router.post("", response_model=VehicleOut, status_code=status.HTTP_201_CREATED)
def create_vehicle(
    data: VehicleCreate,
    _admin: User = Depends(require_admin),
    db: Session = Depends(get_db),
) -> Vehicle:
    _check_owner_exists(data.user_id, db)
    vehicle = Vehicle(**data.model_dump())
    db.add(vehicle)
    _commit_or_conflict(db)
    db.refresh(vehicle)
    return vehicle


@router.patch("/{vehicle_id}", response_model=VehicleOut)
def update_vehicle(
    vehicle_id: int,
    data: VehicleUpdate,
    admin: User = Depends(require_admin),
    db: Session = Depends(get_db),
) -> Vehicle:
    vehicle = _get_vehicle_for_user(vehicle_id, admin, db)
    changes = data.model_dump(exclude_unset=True)

    # Les champs obligatoires ne peuvent pas être mis à null
    for field, value in changes.items():
        if value is None and field not in ("speed_limit_kmh", "brand", "model",
                                           "fuel_consumption_l100", "fuel_price_dh"):  # facultatifs
            raise HTTPException(
                status_code=422,
                detail=f"Le champ '{field}' ne peut pas être vide",
            )
    if "user_id" in changes:
        _check_owner_exists(changes["user_id"], db)

    for field, value in changes.items():
        setattr(vehicle, field, value)
    _commit_or_conflict(db)
    db.refresh(vehicle)
    return vehicle


@router.delete("/{vehicle_id}", status_code=status.HTTP_204_NO_CONTENT)
def delete_vehicle(
    vehicle_id: int,
    admin: User = Depends(require_admin),
    db: Session = Depends(get_db),
) -> Response:
    vehicle = _get_vehicle_for_user(vehicle_id, admin, db)
    db.delete(vehicle)
    db.commit()
    return Response(status_code=status.HTTP_204_NO_CONTENT)
