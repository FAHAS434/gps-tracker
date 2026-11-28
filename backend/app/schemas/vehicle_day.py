from datetime import date, datetime

from pydantic import BaseModel


class PlaceOut(BaseModel):
    latitude: float
    longitude: float
    address: str | None      # null = adresse pas (encore) connue
    time: datetime


class TripOut(BaseModel):
    start: PlaceOut
    end: PlaceOut
    distance_km: float
    duration_minutes: int
    max_speed_kmh: float
    ongoing: bool


class DaySummaryOut(BaseModel):
    distance_km: float
    driving_minutes: int
    max_speed_kmh: float
    stops: int               # arrêts de 3 min ou plus entre deux trajets
    trips: int


class DayTripsOut(BaseModel):
    vehicle_id: int
    date: date
    simulated: bool
    summary: DaySummaryOut
    trips: list[TripOut]


class DeviceOut(BaseModel):
    """Panneau "Boîtier" : chaque valeur est null si le traceur ne la fournit pas."""
    online: bool | None
    last_communication: datetime | None
    external_voltage: float | None   # batterie du véhicule (V)
    battery_voltage: float | None    # batterie interne du boîtier (V)
    battery_level: int | None        # batterie interne (%)
    satellites: int | None           # satellites GPS utilisés
    gsm_signal: int | None           # signal GSM, 0 à 5 barres


class VehicleStatusOut(BaseModel):
    vehicle_id: int
    simulated: bool
    timestamp: datetime
    latitude: float
    longitude: float
    address: str | None
    speed_kmh: float
    course: float
    moving: bool
    ignition: bool | None
    stopped_since: datetime | None   # null si le véhicule roule
    stopped_more_than_24h: bool
    device: DeviceOut
