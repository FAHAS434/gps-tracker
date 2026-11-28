from typing import Annotated

from pydantic import BaseModel, ConfigDict, Field, StringConstraints

MIN_RADIUS_M = 50
MAX_RADIUS_M = 50_000


class ZoneCreate(BaseModel):
    name: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=100)]
    latitude: float = Field(ge=-90, le=90)
    longitude: float = Field(ge=-180, le=180)
    radius_m: int = Field(ge=MIN_RADIUS_M, le=MAX_RADIUS_M)
    alert_on_enter: bool = True
    alert_on_exit: bool = True


class ZoneOut(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: int
    vehicle_id: int
    name: str
    latitude: float
    longitude: float
    radius_m: int
    alert_on_enter: bool
    alert_on_exit: bool
    inside: bool | None = Field(default=None, validation_alias="last_inside")
