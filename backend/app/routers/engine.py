"""Coupure / rétablissement du moteur à distance, avec journal de chaque demande."""

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.config import settings
from app.database import get_db
from app.dependencies import get_current_user
from app.models.engine import (
    COMMAND_RESUME,
    COMMAND_STOP,
    STATUS_FAILED,
    STATUS_REFUSED,
    STATUS_SENT,
    STATUS_SIMULATED,
    EngineCommand,
)
from app.models.user import User
from app.models.vehicle import Vehicle
from app.routers.vehicles import _get_vehicle_for_user
from app.schemas.engine import EngineCommandOut, EngineStatusOut
from app.services import positions
from app.services.traccar import TraccarError

router = APIRouter(prefix="/vehicles", tags=["engine"])

MAX_SPEED_FOR_STOP_KMH = 5.0
TRACCAR_COMMANDS = {COMMAND_STOP: "engineStop", COMMAND_RESUME: "engineResume"}
OK_STATUSES = (STATUS_SIMULATED, STATUS_SENT)


def _log(db: Session, vehicle: Vehicle, user: User, command: str, status_: str,
         detail: str | None, speed: float | None) -> EngineCommand:
    entry = EngineCommand(vehicle_id=vehicle.id, user_id=user.id, user_email=user.email,
                          command=command, status=status_, detail=detail, speed_kmh=speed)
    db.add(entry)
    db.commit()
    db.refresh(entry)
    return entry


def _run(command: str, vehicle_id: int, user: User, db: Session) -> EngineCommand:
    vehicle = _get_vehicle_for_user(vehicle_id, user, db)

    # Vitesse actuelle
    speed: float | None = None
    try:
        speed = positions.get_latest_position(vehicle).speed_kmh
    except HTTPException as exc:
        if command == COMMAND_STOP:
            detail = f"Vitesse inconnue ({exc.detail}) : coupure refusée par sécurité"
            _log(db, vehicle, user, command, STATUS_REFUSED, detail[:255], None)
            raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail=detail)

    # Sécurité : jamais de coupure moteur en roulant
    if command == COMMAND_STOP and speed is not None and speed > MAX_SPEED_FOR_STOP_KMH:
        detail = (f"Véhicule en mouvement ({round(speed)} km/h) : coupure refusée "
                  f"(autorisée sous {MAX_SPEED_FOR_STOP_KMH:g} km/h)")
        _log(db, vehicle, user, command, STATUS_REFUSED, detail, speed)
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail=detail)

    if settings.simulation:
        return _log(db, vehicle, user, command, STATUS_SIMULATED,
                    "Simulation : commande enregistrée, rien n'a été envoyé au véhicule", speed)

    try:
        positions.get_traccar_client().send_command(vehicle.imei, TRACCAR_COMMANDS[command])
    except TraccarError as exc:
        _log(db, vehicle, user, command, STATUS_FAILED, str(exc)[:255], speed)
        raise HTTPException(status_code=status.HTTP_502_BAD_GATEWAY,
                            detail=f"Commande non envoyée : {exc}")
    return _log(db, vehicle, user, command, STATUS_SENT, "Commande envoyée au traceur", speed)


@router.post("/{vehicle_id}/engine-stop", response_model=EngineCommandOut)
def engine_stop(vehicle_id: int, current_user: User = Depends(get_current_user),
                db: Session = Depends(get_db)) -> EngineCommand:
    """Coupe le moteur. Refusé si le véhicule roule à plus de 5 km/h (ou vitesse inconnue)."""
    return _run(COMMAND_STOP, vehicle_id, current_user, db)


@router.post("/{vehicle_id}/engine-resume", response_model=EngineCommandOut)
def engine_resume(vehicle_id: int, current_user: User = Depends(get_current_user),
                  db: Session = Depends(get_db)) -> EngineCommand:
    """Rétablit le moteur."""
    return _run(COMMAND_RESUME, vehicle_id, current_user, db)


@router.get("/{vehicle_id}/engine-commands", response_model=EngineStatusOut)
def engine_commands(vehicle_id: int, current_user: User = Depends(get_current_user),
                    db: Session = Depends(get_db)) -> EngineStatusOut:
    """Journal des commandes (50 dernières) et état actuel du moteur."""
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    commands = list(db.scalars(
        select(EngineCommand).where(EngineCommand.vehicle_id == vehicle.id)
        .order_by(EngineCommand.created_at.desc(), EngineCommand.id.desc()).limit(50)
    ))
    last_ok = next((c for c in commands if c.status in OK_STATUSES), None)
    return EngineStatusOut(
        engine_stopped=bool(last_ok and last_ok.command == COMMAND_STOP),
        commands=[EngineCommandOut.model_validate(c) for c in commands],
    )
