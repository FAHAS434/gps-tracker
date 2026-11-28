from datetime import date

from pydantic import BaseModel


class DayRow(BaseModel):
    date: date
    distance_km: float
    driving_minutes: int
    max_speed_kmh: float
    fuel_liters: float | None = None     # null = consommation non réglée
    fuel_cost_dh: float | None = None    # null = consommation ou prix non réglés


class MonthRow(BaseModel):
    month: str            # "2026-11"
    distance_km: float
    driving_minutes: int
    max_speed_kmh: float
    fuel_liters: float | None = None
    fuel_cost_dh: float | None = None


class DailyReportOut(BaseModel):
    vehicle_id: int
    vehicle_name: str
    plate: str
    month: str            # "2026-11"
    simulated: bool
    total_km: float
    total_driving_minutes: int
    total_fuel_liters: float | None = None
    total_fuel_cost_dh: float | None = None
    days: list[DayRow]


class MonthlyReportOut(BaseModel):
    vehicle_id: int
    vehicle_name: str
    plate: str
    year: int
    simulated: bool
    total_km: float
    total_driving_minutes: int
    total_fuel_liters: float | None = None
    total_fuel_cost_dh: float | None = None
    months: list[MonthRow]
