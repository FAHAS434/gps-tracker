from datetime import datetime, timezone

from sqlalchemy import Boolean, DateTime, Float, ForeignKey, Integer, String
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.database import Base

# Types d'alertes (texte, pas d'ENUM PostgreSQL : on peut en ajouter sans migration)
ALERT_IGNITION_ON = "ignition_on"
ALERT_OVERSPEED = "overspeed"
ALERT_POWER_CUT = "power_cut"
ALERT_GEOFENCE_ENTER = "geofence_enter"
ALERT_GEOFENCE_EXIT = "geofence_exit"
ALERT_GUARD = "guard"              # Mode Garde : le véhicule a démarré / bougé


def utcnow() -> datetime:
    return datetime.now(timezone.utc)


class Alert(Base):
    __tablename__ = "alerts"

    id: Mapped[int] = mapped_column(primary_key=True)
    vehicle_id: Mapped[int] = mapped_column(ForeignKey("vehicles.id", ondelete="CASCADE"), index=True)
    type: Mapped[str] = mapped_column(String(30), index=True)
    message: Mapped[str] = mapped_column(String(255))  # texte français (back-office, logs)
    occurred_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), index=True)  # date du point GPS
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow)
    latitude: Mapped[float | None] = mapped_column(Float)
    longitude: Mapped[float | None] = mapped_column(Float)
    speed_kmh: Mapped[float | None] = mapped_column(Float)
    limit_kmh: Mapped[int | None] = mapped_column(Integer)    # survitesse : limite du véhicule
    zone_name: Mapped[str | None] = mapped_column(String(100))  # zones : nom de la zone
    read: Mapped[bool] = mapped_column(Boolean, default=False)

    vehicle: Mapped["Vehicle"] = relationship()  # noqa: F821


class VehicleState(Base):
    """Dernier état connu d'un véhicule, pour ne créer une alerte qu'au CHANGEMENT d'état."""

    __tablename__ = "vehicle_states"

    vehicle_id: Mapped[int] = mapped_column(ForeignKey("vehicles.id", ondelete="CASCADE"), primary_key=True)
    last_checked_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    ignition: Mapped[bool | None] = mapped_column(Boolean)
    overspeed: Mapped[bool] = mapped_column(Boolean, default=False)
    power_cut: Mapped[bool | None] = mapped_column(Boolean)
