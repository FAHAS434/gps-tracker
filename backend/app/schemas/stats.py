from datetime import date, datetime

from pydantic import BaseModel


class SpeedPointOut(BaseModel):
    time: datetime
    speed_kmh: float


class OverspeedOut(BaseModel):
    start: datetime
    end: datetime
    max_speed_kmh: float
    duration_minutes: int


class SpeedDayOut(BaseModel):
    vehicle_id: int
    date: date
    simulated: bool
    speed_limit_kmh: int | None          # null = pas de limite réglée (pas de dépassements)
    max_speed_kmh: float
    max_speed_at: datetime | None
    points: list[SpeedPointOut]          # au plus 1 point / 2 min (vitesse max de chaque tranche)
    overspeeds: list[OverspeedOut]


class PeriodOut(BaseModel):
    period: str                          # day | week | month
    start: date
    end: date
    distance_km: float
    previous_start: date
    previous_end: date
    previous_km: float
    change_km: float                     # distance_km - previous_km
    change_percent: float | None         # null si la période précédente vaut 0 km
    fuel_liters: float | None            # null = consommation non réglée
    fuel_cost_dh: float | None           # null = consommation ou prix non réglés
    previous_fuel_cost_dh: float | None


class MileageOut(BaseModel):
    vehicle_id: int
    simulated: bool
    fuel_consumption_l100: float | None
    fuel_price_dh: float | None
    periods: list[PeriodOut]
