from datetime import date

from pydantic import BaseModel


class DayRow(BaseModel):
    date: date
    distance_km: float
    driving_minutes: int
    max_speed_kmh: float


class MonthRow(BaseModel):
    month: str            # "2026-11"
    distance_km: float
    driving_minutes: int
    max_speed_kmh: float


class DailyReportOut(BaseModel):
    vehicle_id: int
    vehicle_name: str
    plate: str
    month: str            # "2026-11"
    simulated: bool
    total_km: float
    total_driving_minutes: int
    days: list[DayRow]


class MonthlyReportOut(BaseModel):
    vehicle_id: int
    vehicle_name: str
    plate: str
    year: int
    simulated: bool
    total_km: float
    total_driving_minutes: int
    months: list[MonthRow]
