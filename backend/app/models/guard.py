from datetime import datetime

from sqlalchemy import DateTime, Float, ForeignKey, String
from sqlalchemy.orm import Mapped, mapped_column

from app.database import Base
from app.models.alert import utcnow

# Événements du journal du Mode Garde
EVENT_ARMED = "armed"              # Mode Garde activé
EVENT_DISARMED = "disarmed"        # Mode Garde désactivé
EVENT_TRIGGERED = "triggered"      # déclenchement : contact allumé ou déplacement > 100 m
EVENT_SMS_ON = "sms_on"            # alarme SMS du boîtier activée
EVENT_SMS_OFF = "sms_off"          # alarme SMS du boîtier désactivée


class GuardEvent(Base):
    """Journal du Mode Garde (activation, désactivation, déclenchements, alarme SMS)."""

    __tablename__ = "guard_events"

    id: Mapped[int] = mapped_column(primary_key=True)
    vehicle_id: Mapped[int] = mapped_column(ForeignKey("vehicles.id", ondelete="CASCADE"), index=True)
    kind: Mapped[str] = mapped_column(String(12))
    reason: Mapped[str | None] = mapped_column(String(12))  # ignition | movement (déclenchement)
    detail: Mapped[str | None] = mapped_column(String(255))
    user_email: Mapped[str | None] = mapped_column(String(255))  # qui a activé / désactivé
    latitude: Mapped[float | None] = mapped_column(Float)
    longitude: Mapped[float | None] = mapped_column(Float)
    speed_kmh: Mapped[float | None] = mapped_column(Float)
    distance_m: Mapped[float | None] = mapped_column(Float)   # distance au point de garde
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, index=True)


class DeviceToken(Base):
    """Téléphone qui reçoit les notifications push (jeton Firebase Cloud Messaging)."""

    __tablename__ = "device_tokens"

    id: Mapped[int] = mapped_column(primary_key=True)
    user_id: Mapped[int] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"), index=True)
    token: Mapped[str] = mapped_column(String(500), unique=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow)
