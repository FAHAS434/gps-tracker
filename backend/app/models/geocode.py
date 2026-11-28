from datetime import datetime

from sqlalchemy import DateTime, Integer, String, UniqueConstraint
from sqlalchemy.orm import Mapped, mapped_column

from app.database import Base
from app.models.alert import utcnow


class GeocodeCache(Base):
    """Adresses déjà trouvées (Nominatim exige un cache). Clé : position arrondie à ~110 m."""

    __tablename__ = "geocode_cache"
    __table_args__ = (UniqueConstraint("lat_key", "lon_key"),)

    id: Mapped[int] = mapped_column(primary_key=True)
    lat_key: Mapped[int] = mapped_column(Integer)   # round(latitude * 1000)
    lon_key: Mapped[int] = mapped_column(Integer)
    address: Mapped[str] = mapped_column(String(255))  # "" = aucune adresse à cet endroit
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow)
