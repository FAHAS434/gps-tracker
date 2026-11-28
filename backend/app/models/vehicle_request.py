from datetime import datetime

from sqlalchemy import DateTime, ForeignKey, String
from sqlalchemy.orm import Mapped, mapped_column

from app.database import Base
from app.models.alert import utcnow

STATUS_PENDING = "pending"  # en attente
STATUS_DONE = "done"        # traitée par l'atelier


class VehicleRequest(Base):
    """Demande d'ajout de véhicule faite par un client (l'admin crée ensuite le véhicule)."""

    __tablename__ = "vehicle_requests"

    id: Mapped[int] = mapped_column(primary_key=True)
    user_id: Mapped[int] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"), index=True)
    brand: Mapped[str] = mapped_column(String(50))
    model: Mapped[str] = mapped_column(String(50))
    plate: Mapped[str] = mapped_column(String(20))
    status: Mapped[str] = mapped_column(String(10), default=STATUS_PENDING, index=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow)
    handled_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True))
    handled_by: Mapped[int | None] = mapped_column(ForeignKey("users.id", ondelete="SET NULL"))
