"""Écoute à distance : le boîtier appelle le téléphone du propriétaire (commande "monitor").

- réservée au PROPRIÉTAIRE du véhicule (même un admin ne peut pas écouter le véhicule d'un client)
- le boîtier doit la supporter (option "supporte l'écoute" réglée par l'admin)
- consentement légal obligatoire à la 1re utilisation (case à cocher)
- chaque utilisation est journalisée
"""

from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.config import settings
from app.database import get_db
from app.dependencies import get_current_user
from app.models.listen import STATUS_FAILED, STATUS_SENT, STATUS_SIMULATED, ListenCommand
from app.models.user import User
from app.models.vehicle import Vehicle
from app.routers.vehicles import _get_vehicle_for_user
from app.schemas.listen import (
    CONSENT_TEXT,
    CONSENT_VERSION,
    ListenCommandOut,
    ListenInfoOut,
    ListenRequest,
)
from app.services import positions
from app.services.traccar import TraccarError

router = APIRouter(prefix="/vehicles", tags=["listen"])


def _commands(db: Session, vehicle: Vehicle) -> list[ListenCommand]:
    return list(db.scalars(
        select(ListenCommand).where(ListenCommand.vehicle_id == vehicle.id)
        .order_by(ListenCommand.created_at.desc(), ListenCommand.id.desc()).limit(20)
    ))


def _log(db: Session, vehicle: Vehicle, user: User, phone: str, status_: str, detail: str) -> ListenCommand:
    entry = ListenCommand(vehicle_id=vehicle.id, user_id=user.id, user_email=user.email,
                          phone=phone, status=status_, detail=detail[:255])
    db.add(entry)
    db.commit()
    db.refresh(entry)
    return entry


def build_command(phone: str) -> str:
    """Texte envoyé au boîtier, ex. "MONITOR,+212612345678#" (espaces retirés)."""
    compact = "".join(ch for ch in phone if ch.isdigit() or ch == "+")
    return settings.listen_command_template.replace("{phone}", compact)


@router.get("/{vehicle_id}/listen", response_model=ListenInfoOut)
def listen_info(vehicle_id: int, current_user: User = Depends(get_current_user),
                db: Session = Depends(get_db)) -> ListenInfoOut:
    """Le bouton "Écouter le véhicule" est affiché seulement si allowed = true."""
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    owner = vehicle.user_id == current_user.id
    return ListenInfoOut(
        supported=vehicle.supports_listen,
        allowed=vehicle.supports_listen and owner,
        consent_given=current_user.listen_consent_at is not None,
        consent_text=CONSENT_TEXT,
        consent_version=CONSENT_VERSION,
        phone=current_user.phone if owner else None,
        commands=[ListenCommandOut.model_validate(c) for c in _commands(db, vehicle)] if owner else [],
    )


@router.post("/{vehicle_id}/listen", response_model=ListenCommandOut)
def listen(vehicle_id: int, data: ListenRequest, current_user: User = Depends(get_current_user),
           db: Session = Depends(get_db)) -> ListenCommand:
    """Envoie la commande d'écoute : le boîtier appelle le numéro du propriétaire."""
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    if vehicle.user_id != current_user.id:
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN,
                            detail="Seul le propriétaire du véhicule peut utiliser l'écoute")
    if not vehicle.supports_listen:
        raise HTTPException(status_code=status.HTTP_409_CONFLICT,
                            detail="Le boîtier de ce véhicule ne supporte pas l'écoute à distance")

    # Consentement légal : obligatoire la 1re fois, puis mémorisé sur le compte
    if current_user.listen_consent_at is None:
        if not data.consent:
            raise HTTPException(status_code=status.HTTP_428_PRECONDITION_REQUIRED,
                                detail="Vous devez accepter les conditions d'utilisation de l'écoute")
        current_user.listen_consent_at = datetime.now(timezone.utc)

    # Numéro à rappeler : celui envoyé (enregistré sur le compte) ou celui du compte
    if data.phone:
        current_user.phone = data.phone
    phone = current_user.phone
    if not phone:
        db.commit()  # garder le consentement
        raise HTTPException(status_code=422,
                            detail="Indiquez le numéro de téléphone que le boîtier doit appeler")
    db.commit()

    if settings.simulation:
        return _log(db, vehicle, current_user, phone, STATUS_SIMULATED,
                    "Simulation : demande enregistrée, aucun appel ne sera passé")
    command = build_command(phone)
    try:
        positions.get_traccar_client().send_command(vehicle.imei, "custom", {"data": command})
    except TraccarError as exc:
        _log(db, vehicle, current_user, phone, STATUS_FAILED, str(exc))
        raise HTTPException(status_code=status.HTTP_502_BAD_GATEWAY, detail=f"Commande non envoyée : {exc}")
    return _log(db, vehicle, current_user, phone, STATUS_SENT,
                f"Commande envoyée au boîtier ({command}) : il va appeler le {phone}")
