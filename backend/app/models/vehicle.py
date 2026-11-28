from datetime import datetime

from sqlalchemy import Boolean, DateTime, Float, ForeignKey, Integer, String, false
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.database import Base


class Vehicle(Base):
    __tablename__ = "vehicles"

    id: Mapped[int] = mapped_column(primary_key=True)
    name: Mapped[str] = mapped_column(String(100))
    brand: Mapped[str | None] = mapped_column(String(50), nullable=True)  # marque (facultatif)
    model: Mapped[str | None] = mapped_column(String(50), nullable=True)  # modèle (facultatif)
    plate: Mapped[str] = mapped_column(String(20), unique=True)
    imei: Mapped[str] = mapped_column(String(20), unique=True, index=True)
    user_id: Mapped[int] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"), index=True)
    # Limite de vitesse pour l'alerte de survitesse (None = pas d'alerte)
    speed_limit_kmh: Mapped[int | None] = mapped_column(Integer, nullable=True)
    # Le boîtier sait-il faire l'écoute à distance (commande "monitor") ? Réglé par l'admin.
    supports_listen: Mapped[bool] = mapped_column(Boolean, default=False, server_default=false())
    # Consommation estimée : litres aux 100 km et prix du litre en DH (None = non réglé)
    fuel_consumption_l100: Mapped[float | None] = mapped_column(Float, nullable=True)
    fuel_price_dh: Mapped[float | None] = mapped_column(Float, nullable=True)
    # Mode Garde (anti-vol) : point de garde = position au moment de l'activation
    guard_enabled: Mapped[bool] = mapped_column(Boolean, default=False, server_default=false())
    guard_since: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    guard_latitude: Mapped[float | None] = mapped_column(Float, nullable=True)
    guard_longitude: Mapped[float | None] = mapped_column(Float, nullable=True)
    # Date du déclenchement (une seule alerte par activation ; None = pas encore déclenché)
    guard_triggered_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    # Alarme SMS du boîtier (commande envoyée au traceur)
    guard_sms_alarm: Mapped[bool] = mapped_column(Boolean, default=False, server_default=false())

    user: Mapped["User"] = relationship(back_populates="vehicles")  # noqa: F821
