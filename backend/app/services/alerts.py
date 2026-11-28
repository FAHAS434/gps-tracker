"""Détection des alertes à partir des points GPS.

Principe : pour chaque véhicule, on parcourt TOUS les points reçus depuis le
dernier contrôle (au plus 24 h) et on compare à l'état précédent
(VehicleState). Une alerte est créée uniquement au CHANGEMENT d'état :
- contact allumé       : contact éteint -> allumé
- survitesse           : vitesse > limite du véhicule (réarmée sous limite - 5 km/h)
- batterie débranchée  : alimentation OK -> coupée (si Traccar la fournit)
"""

import logging
from datetime import datetime, timedelta

from fastapi import HTTPException
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.models.alert import (
    ALERT_IGNITION_ON,
    ALERT_OVERSPEED,
    ALERT_POWER_CUT,
    Alert,
    VehicleState,
)
from app.models.vehicle import Vehicle
from app.services import positions
from app.services.simulation import GpsPoint

logger = logging.getLogger("uvicorn.error")

MAX_CATCH_UP = timedelta(hours=24)
OVERSPEED_HYSTERESIS_KMH = 5  # évite une alerte à chaque oscillation autour de la limite


def _new_alert(vehicle: Vehicle, alert_type: str, point: GpsPoint, message: str, **extra) -> Alert:
    return Alert(
        vehicle_id=vehicle.id,
        type=alert_type,
        message=message,
        occurred_at=point.timestamp,
        latitude=point.latitude,
        longitude=point.longitude,
        speed_kmh=point.speed_kmh,
        **extra,
    )


def evaluate_point(vehicle: Vehicle, state: VehicleState, point: GpsPoint) -> list[Alert]:
    """Compare un point à l'état précédent, met l'état à jour et renvoie les alertes."""
    alerts: list[Alert] = []

    # Contact allumé
    if point.ignition is not None:
        if point.ignition and state.ignition is False:
            alerts.append(_new_alert(vehicle, ALERT_IGNITION_ON, point, f"{vehicle.name} : contact allumé"))
        state.ignition = point.ignition

    # Survitesse (seulement si une limite est définie pour ce véhicule)
    limit = vehicle.speed_limit_kmh
    if limit:
        if point.speed_kmh > limit and not state.overspeed:
            alerts.append(_new_alert(
                vehicle, ALERT_OVERSPEED, point,
                f"{vehicle.name} : survitesse {round(point.speed_kmh)} km/h (limite {limit} km/h)",
                limit_kmh=limit,
            ))
            state.overspeed = True
        elif state.overspeed and point.speed_kmh <= limit - OVERSPEED_HYSTERESIS_KMH:
            state.overspeed = False
    else:
        state.overspeed = False

    # Batterie / alimentation débranchée (si le traceur le fournit)
    if point.power_cut is not None:
        if point.power_cut and state.power_cut is False:
            alerts.append(_new_alert(vehicle, ALERT_POWER_CUT, point, f"{vehicle.name} : batterie débranchée"))
        state.power_cut = point.power_cut

    return alerts


# Extensions (zones...) : hook(db, vehicle) -> fonction(point, initial) -> [alertes],
# préparée une fois par véhicule puis appelée pour chaque point.
POINT_HOOKS: list = []


def check_vehicle(db: Session, vehicle: Vehicle, now: datetime | None = None) -> list[Alert]:
    """Analyse les nouveaux points d'un véhicule et enregistre les alertes."""
    now = now or positions.local_now()
    state = db.get(VehicleState, vehicle.id)

    if state is None:
        # Premier contrôle : on mémorise l'état actuel SANS créer d'alerte
        # (sinon on recevrait toutes les alertes passées d'un coup).
        point = positions.get_latest_position(vehicle)
        state = VehicleState(
            vehicle_id=vehicle.id,
            last_checked_at=now,
            ignition=point.ignition,
            overspeed=bool(vehicle.speed_limit_kmh and point.speed_kmh > vehicle.speed_limit_kmh),
            power_cut=point.power_cut,
        )
        db.add(state)
        for hook in POINT_HOOKS:
            hook(db, vehicle)(point, True)
        db.commit()
        return []

    start = max(state.last_checked_at, now - MAX_CATCH_UP)
    points = positions.get_points_between(vehicle, start, now)
    created: list[Alert] = []
    point_hooks = [hook(db, vehicle) for hook in POINT_HOOKS]
    for point in points:
        created += evaluate_point(vehicle, state, point)
        for on_point in point_hooks:
            created += on_point(point, False)
    if points:
        state.last_checked_at = points[-1].timestamp
    db.add_all(created)
    db.commit()
    return created


def check_vehicles(db: Session, vehicles: list[Vehicle]) -> int:
    """Contrôle plusieurs véhicules ; une erreur sur l'un n'arrête pas les autres."""
    total = 0
    for vehicle in vehicles:
        try:
            total += len(check_vehicle(db, vehicle))
        except HTTPException as exc:  # source GPS indisponible, traceur inconnu...
            db.rollback()
            logger.info("Alertes : véhicule %s ignoré (%s)", vehicle.id, exc.detail)
        except Exception:  # noqa: BLE001
            db.rollback()
            logger.exception("Alertes : erreur sur le véhicule %s", vehicle.id)
    return total


def check_all(db: Session) -> int:
    return check_vehicles(db, list(db.scalars(select(Vehicle))))
