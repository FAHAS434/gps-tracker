from datetime import datetime

from pydantic import BaseModel, Field


class ShareCreate(BaseModel):
    hours: int = Field(ge=1, le=24, description="Durée de validité du lien (1 à 24 h)")


class ShareOut(BaseModel):
    id: int
    url: str
    expires_at: datetime


class PublicPositionOut(BaseModel):
    """Ce que voit une personne qui a le lien : JAMAIS la plaque ni l'IMEI."""

    vehicle_name: str
    latitude: float
    longitude: float
    speed_kmh: float
    moving: bool
    timestamp: datetime
    expires_at: datetime
