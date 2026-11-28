from datetime import date, datetime

from pydantic import BaseModel


class PositionOut(BaseModel):
    timestamp: datetime
    latitude: float
    longitude: float
    speed_kmh: float
    course: float  # cap en degrés : 0 = nord, 90 = est
    moving: bool


class VehiclePositionOut(PositionOut):
    vehicle_id: int
    simulated: bool


class VehicleHistoryOut(BaseModel):
    vehicle_id: int
    date: date
    simulated: bool
    count: int
    positions: list[PositionOut]
