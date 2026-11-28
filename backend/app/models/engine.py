from datetime import datetime

from sqlalchemy import DateTime, Float, ForeignKey, String
from sqlalchemy.orm import Mapped, mapped_column

from app.database import Base
from app.models.alert import utcnow

COMMAND_STOP = "stop"
COMMAND_RESUME = "resume"

STATUS_SIMULATED = "simulated"  # simulation : enregistrée, rien n'est envoyé
STATUS_SENT = "sent"            # envoyée au traceur via Traccar
STATUS_REFUSED = "refused"      # refusée (véhicule en mouvement, vitesse inconnue)
STATUS_FAILED = "failed"        # Traccar n'a pas pu l'envoyer


class EngineCommand(Base):
    """Journal de CHAQUE demande de coupure / rétablissement du moteur (même refusée)."""

    __tablename__ = "engine_commands"

    id: Mapped[int] = mapped_column(primary_key=True)
    vehicle_id: Mapped[int] = mapped_column(ForeignKey("vehicles.id", ondelete="CASCADE"), index=True)
    # Qui : id (vide si le compte est supprimé plus tard) + email gardé pour l'historique
    user_id: Mapped[int | None] = mapped_column(ForeignKey("users.id", ondelete="SET NULL"))
    user_email: Mapped[str] = mapped_column(String(255))
    command: Mapped[str] = mapped_column(String(10))
    status: Mapped[str] = mapped_column(String(10))
    detail: Mapped[str | None] = mapped_column(String(255))
    speed_kmh: Mapped[float | None] = mapped_column(Float)  # vitesse au moment de la demande
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, index=True)
