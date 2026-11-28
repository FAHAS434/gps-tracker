from sqlalchemy import ForeignKey, Integer, String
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

    user: Mapped["User"] = relationship(back_populates="vehicles")  # noqa: F821
