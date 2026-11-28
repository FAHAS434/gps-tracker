from datetime import datetime

from pydantic import BaseModel


class AlertOut(BaseModel):
    id: int
    vehicle_id: int
    vehicle_name: str
    type: str          # ignition_on | overspeed | power_cut | geofence_enter | geofence_exit
    message: str       # texte français (l'app traduit à partir de "type")
    occurred_at: datetime
    latitude: float | None
    longitude: float | None
    speed_kmh: float | None
    limit_kmh: int | None
    zone_name: str | None
    read: bool


class MarkReadIn(BaseModel):
    ids: list[int] | None = None  # null = toutes les alertes visibles


class MarkReadOut(BaseModel):
    updated: int
