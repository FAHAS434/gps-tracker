"""Mode Garde (anti-vol) : alerte immédiate si, Mode Garde activé,
le contact s'allume OU le véhicule s'éloigne de plus de 100 m du point de garde.

S'ajoute à la détection des alertes (app.services.alerts.POINT_HOOKS) : contrôlé à chaque
passage de la boucle d'alertes (ALERT_CHECK_INTERVAL, 60 s par défaut).
Une seule alerte par activation (pas de rafale) ; le client réactive pour réarmer.
"""

import logging

from sqlalchemy.orm import Session

from app.config import settings
from app.models.alert import ALERT_GUARD, Alert
from app.models.guard import EVENT_TRIGGERED, GuardEvent
from app.models.vehicle import Vehicle
from app.services import alerts, push
from app.services.geo import distance_m
from app.services.simulation import GpsPoint

logger = logging.getLogger("uvicorn.error")

REASON_IGNITION = "ignition"
REASON_MOVEMENT = "movement"


def evaluate(vehicle: Vehicle, point: GpsPoint) -> tuple[str, float] | None:
    """(raison, distance en m) si ce point déclenche le Mode Garde, sinon None."""
    if not vehicle.guard_enabled or vehicle.guard_triggered_at is not None:
        return None
    if vehicle.guard_since is not None and point.timestamp <= vehicle.guard_since:
        return None  # point antérieur à l'activation
    if vehicle.guard_latitude is None or vehicle.guard_longitude is None:
        return None
    dist = distance_m(vehicle.guard_latitude, vehicle.guard_longitude, point.latitude, point.longitude)
    if point.ignition:
        return REASON_IGNITION, dist
    if dist > settings.guard_distance_m:
        return REASON_MOVEMENT, dist
    return None


def message(vehicle: Vehicle, reason: str, dist: float) -> str:
    why = "contact allumé" if reason == REASON_IGNITION else f"déplacé de {round(dist)} m"
    return f"Votre véhicule a démarré ! {vehicle.name} ({vehicle.plate}) : {why}"


def trigger(db: Session, vehicle: Vehicle, point: GpsPoint, reason: str, dist: float) -> Alert:
    vehicle.guard_triggered_at = point.timestamp
    text = message(vehicle, reason, dist)
    alert = alerts._new_alert(vehicle, ALERT_GUARD, point, text[:255])
    event = GuardEvent(vehicle_id=vehicle.id, kind=EVENT_TRIGGERED, reason=reason, latitude=point.latitude,
                       longitude=point.longitude, speed_kmh=point.speed_kmh, distance_m=round(dist))
    db.add(event)
    sent = push.send_to_user(db, vehicle.user_id, {
        "type": ALERT_GUARD,
        "title": "Votre véhicule a démarré !",
        "body": text,
        "vehicle_id": vehicle.id,
        "vehicle_name": vehicle.name,
        "plate": vehicle.plate,
        "reason": reason,
        "latitude": point.latitude,
        "longitude": point.longitude,
        "speed_kmh": round(point.speed_kmh),
        "time": point.timestamp.isoformat(),
    })
    event.detail = (f"Notification envoyée à {sent} téléphone(s)" if sent
                    else "Aucune notification push (pas de téléphone enregistré ou Firebase non configuré)")
    logger.info("Mode Garde déclenché : véhicule %s (%s)", vehicle.id, reason)
    return alert


def guard_hook(db: Session, vehicle: Vehicle):
    def on_point(point: GpsPoint, initial: bool) -> list[Alert]:
        if initial:
            return []
        found = evaluate(vehicle, point)
        if found is None:
            return []
        return [trigger(db, vehicle, point, *found)]
    return on_point


alerts.POINT_HOOKS.append(guard_hook)
