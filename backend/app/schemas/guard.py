from datetime import datetime

from pydantic import BaseModel, ConfigDict, Field


class GuardSwitch(BaseModel):
    enabled: bool


class DeviceTokenIn(BaseModel):
    token: str = Field(min_length=20, max_length=500)


class GuardEventOut(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: int
    kind: str                 # armed | disarmed | triggered | sms_on | sms_off
    reason: str | None        # ignition | movement (déclenchement)
    detail: str | None
    user_email: str | None
    latitude: float | None
    longitude: float | None
    speed_kmh: float | None
    distance_m: float | None
    created_at: datetime


class GuardOut(BaseModel):
    vehicle_id: int
    enabled: bool
    since: datetime | None
    latitude: float | None             # point de garde
    longitude: float | None
    triggered_at: datetime | None      # déclenché depuis l'activation (None = calme)
    distance_m: float                  # seuil de déplacement
    sms_alarm: bool
    push_configured: bool              # FCM configuré sur le serveur
    simulated: bool
    events: list[GuardEventOut]        # 50 derniers
