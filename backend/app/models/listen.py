from datetime import datetime

from sqlalchemy import DateTime, ForeignKey, String
from sqlalchemy.orm import Mapped, mapped_column

from app.database import Base
from app.models.alert import utcnow

STATUS_SIMULATED = "simulated"  # simulation : enregistrée, rien n'est envoyé
STATUS_SENT = "sent"            # envoyée au traceur via Traccar
STATUS_FAILED = "failed"        # Traccar n'a pas pu l'envoyer


class ListenCommand(Base):
    """Journal de CHAQUE utilisation de l'écoute à distance (qui, quand, quel numéro)."""

    __tablename__ = "listen_commands"

    id: Mapped[int] = mapped_column(primary_key=True)
    vehicle_id: Mapped[int] = mapped_column(ForeignKey("vehicles.id", ondelete="CASCADE"), index=True)
    user_id: Mapped[int | None] = mapped_column(ForeignKey("users.id", ondelete="SET NULL"))
    user_email: Mapped[str] = mapped_column(String(255))
    phone: Mapped[str] = mapped_column(String(20))      # numéro que le boîtier appelle
    status: Mapped[str] = mapped_column(String(10))
    detail: Mapped[str | None] = mapped_column(String(255))
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, index=True)
