"""Géofencing : alerte quand un véhicule entre dans une zone ou en sort.

S'ajoute à la détection des alertes (app.services.alerts.POINT_HOOKS).
"""

from sqlalchemy import select
from sqlalchemy.orm import Session

from app.models.alert import ALERT_GEOFENCE_ENTER, ALERT_GEOFENCE_EXIT, Alert
from app.models.vehicle import Vehicle
from app.models.zone import Zone
from app.services import alerts
from app.services.geo import distance_m
from app.services.simulation import GpsPoint


def is_inside(zone: Zone, point: GpsPoint) -> bool:
    return distance_m(zone.latitude, zone.longitude, point.latitude, point.longitude) <= zone.radius_m


def evaluate_zone(vehicle: Vehicle, zone: Zone, point: GpsPoint, initial: bool = False) -> Alert | None:
    """Met à jour l'état de la zone ; renvoie une alerte si le véhicule entre / sort."""
    inside = is_inside(zone, point)
    previous = zone.last_inside
    zone.last_inside = inside
    if initial or previous is None or previous == inside:
        return None  # 1re évaluation (zone neuve) ou pas de changement
    if inside and zone.alert_on_enter:
        return alerts._new_alert(vehicle, ALERT_GEOFENCE_ENTER, point,
                                 f"{vehicle.name} : entrée dans la zone « {zone.name} »", zone_name=zone.name)
    if not inside and zone.alert_on_exit:
        return alerts._new_alert(vehicle, ALERT_GEOFENCE_EXIT, point,
                                 f"{vehicle.name} : sortie de la zone « {zone.name} »", zone_name=zone.name)
    return None


def zones_hook(db: Session, vehicle: Vehicle):
    """Charge les zones du véhicule UNE fois, puis évalue chaque point."""
    zones = list(db.scalars(select(Zone).where(Zone.vehicle_id == vehicle.id)))

    def on_point(point: GpsPoint, initial: bool) -> list[Alert]:
        found = [evaluate_zone(vehicle, z, point, initial) for z in zones]
        return [a for a in found if a is not None]

    return on_point


# Enregistrement auprès de la détection des alertes
if zones_hook not in alerts.POINT_HOOKS:
    alerts.POINT_HOOKS.append(zones_hook)
