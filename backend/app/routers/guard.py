"""Mode Garde (anti-vol) : activation, journal, alarme SMS du boîtier, téléphones (push)."""

from fastapi import APIRouter, Depends, HTTPException, Response, status
from sqlalchemy import delete, select
from sqlalchemy.orm import Session

from app.config import settings
from app.database import get_db
from app.dependencies import get_current_user
from app.models.guard import (
    EVENT_ARMED,
    EVENT_DISARMED,
    EVENT_SMS_OFF,
    EVENT_SMS_ON,
    DeviceToken,
    GuardEvent,
)
from app.models.user import User
from app.models.vehicle import Vehicle
from app.routers.vehicles import _get_vehicle_for_user
from app.schemas.guard import DeviceTokenIn, GuardEventOut, GuardOut, GuardSwitch
from app.services import positions, push
from app.services.traccar import TraccarError

router = APIRouter(tags=["guard"])

MAX_SPEED_TO_ARM_KMH = 5.0


def _out(db: Session, vehicle: Vehicle) -> GuardOut:
    events = list(db.scalars(
        select(GuardEvent).where(GuardEvent.vehicle_id == vehicle.id)
        .order_by(GuardEvent.created_at.desc(), GuardEvent.id.desc()).limit(50)
    ))
    return GuardOut(
        vehicle_id=vehicle.id, enabled=vehicle.guard_enabled, since=vehicle.guard_since,
        latitude=vehicle.guard_latitude, longitude=vehicle.guard_longitude,
        triggered_at=vehicle.guard_triggered_at, distance_m=settings.guard_distance_m,
        sms_alarm=vehicle.guard_sms_alarm, push_configured=push.is_configured(),
        simulated=settings.simulation, events=[GuardEventOut.model_validate(e) for e in events],
    )


@router.get("/vehicles/{vehicle_id}/guard", response_model=GuardOut)
def guard_status(vehicle_id: int, current_user: User = Depends(get_current_user),
                 db: Session = Depends(get_db)) -> GuardOut:
    """État du Mode Garde + journal (activations, déclenchements, alarme SMS)."""
    return _out(db, _get_vehicle_for_user(vehicle_id, current_user, db))


@router.post("/vehicles/{vehicle_id}/guard", response_model=GuardOut)
def guard_switch(vehicle_id: int, data: GuardSwitch, current_user: User = Depends(get_current_user),
                 db: Session = Depends(get_db)) -> GuardOut:
    """Active (point de garde = position actuelle) ou désactive le Mode Garde."""
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    if data.enabled:
        point = positions.get_latest_position(vehicle)  # 404 / 503 si pas de position
        if point.ignition or point.speed_kmh > MAX_SPEED_TO_ARM_KMH:
            raise HTTPException(
                status_code=status.HTTP_409_CONFLICT,
                detail="Le véhicule a le contact allumé ou roule : garez-le et coupez le contact "
                       "avant d'activer le Mode Garde")
        vehicle.guard_enabled = True
        vehicle.guard_since = point.timestamp
        vehicle.guard_latitude = point.latitude
        vehicle.guard_longitude = point.longitude
        vehicle.guard_triggered_at = None
        db.add(GuardEvent(vehicle_id=vehicle.id, kind=EVENT_ARMED, user_email=current_user.email,
                          latitude=point.latitude, longitude=point.longitude, speed_kmh=point.speed_kmh,
                          detail=f"Point de garde enregistré (alerte au-delà de {settings.guard_distance_m:g} m "
                                 "ou si le contact s'allume)"))
    else:
        vehicle.guard_enabled = False
        vehicle.guard_triggered_at = None
        db.add(GuardEvent(vehicle_id=vehicle.id, kind=EVENT_DISARMED, user_email=current_user.email))
    db.commit()
    return _out(db, vehicle)


def sms_commands(template: str, phone: str) -> list[str]:
    """"SOS,A,{phone}#|ACCALM,ON,1#" -> ["SOS,A,+2126...#", "ACCALM,ON,1#"]."""
    compact = "".join(ch for ch in phone if ch.isdigit() or ch == "+")
    return [part.strip().replace("{phone}", compact) for part in template.split("|") if part.strip()]


@router.post("/vehicles/{vehicle_id}/guard/sms-alarm", response_model=GuardOut)
def guard_sms_alarm(vehicle_id: int, data: GuardSwitch, current_user: User = Depends(get_current_user),
                    db: Session = Depends(get_db)) -> GuardOut:
    """Option : le boîtier envoie lui-même un SMS d'alarme au client si le contact s'allume."""
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    owner = db.get(User, vehicle.user_id)
    phone = owner.phone if owner else None
    if data.enabled and not phone:
        raise HTTPException(status_code=422,
                            detail="Le client n'a pas de numéro de téléphone : ajoutez-le d'abord")
    commands = sms_commands(settings.guard_sms_on_template if data.enabled else settings.guard_sms_off_template,
                            phone or "")
    kind = EVENT_SMS_ON if data.enabled else EVENT_SMS_OFF
    if settings.simulation:
        detail = "Simulation : rien n'est envoyé au boîtier (" + " puis ".join(commands) + ")"
    else:
        client = positions.get_traccar_client()
        try:
            for command in commands:
                client.send_command(vehicle.imei, "custom", {"data": command})
        except TraccarError as exc:
            db.add(GuardEvent(vehicle_id=vehicle.id, kind=kind, user_email=current_user.email,
                              detail=f"Échec : {exc}"[:255]))
            db.commit()
            raise HTTPException(status_code=status.HTTP_502_BAD_GATEWAY, detail=f"Commande non envoyée : {exc}")
        detail = "Envoyé au boîtier : " + " puis ".join(commands)
    vehicle.guard_sms_alarm = data.enabled
    db.add(GuardEvent(vehicle_id=vehicle.id, kind=kind, user_email=current_user.email, detail=detail[:255]))
    db.commit()
    return _out(db, vehicle)


# ---------------------------------------------------------------- téléphones (push)

@router.post("/devices", status_code=status.HTTP_204_NO_CONTENT)
def register_device(data: DeviceTokenIn, current_user: User = Depends(get_current_user),
                    db: Session = Depends(get_db)) -> Response:
    """Enregistre le jeton Firebase du téléphone (appelé par l'app après la connexion)."""
    existing = db.scalar(select(DeviceToken).where(DeviceToken.token == data.token))
    if existing is None:
        db.add(DeviceToken(user_id=current_user.id, token=data.token))
    else:
        existing.user_id = current_user.id  # téléphone passé à un autre compte
    db.commit()
    return Response(status_code=status.HTTP_204_NO_CONTENT)


@router.post("/devices/unregister", status_code=status.HTTP_204_NO_CONTENT)
def unregister_device(data: DeviceTokenIn, current_user: User = Depends(get_current_user),
                      db: Session = Depends(get_db)) -> Response:
    """Déconnexion : ce téléphone ne reçoit plus les notifications de ce compte."""
    db.execute(delete(DeviceToken).where(DeviceToken.token == data.token,
                                         DeviceToken.user_id == current_user.id))
    db.commit()
    return Response(status_code=status.HTTP_204_NO_CONTENT)
