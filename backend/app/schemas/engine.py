from datetime import datetime

from pydantic import BaseModel, ConfigDict


class EngineCommandOut(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: int
    vehicle_id: int
    user_email: str
    command: str        # stop | resume
    status: str         # simulated | sent | refused | failed
    detail: str | None
    speed_kmh: float | None
    created_at: datetime


class EngineStatusOut(BaseModel):
    # True = dernière commande réussie : coupure ; False = rétabli (ou jamais coupé)
    engine_stopped: bool
    commands: list[EngineCommandOut]
