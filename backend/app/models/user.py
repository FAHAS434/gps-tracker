import enum

from datetime import datetime

from sqlalchemy import DateTime, Enum, String
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.database import Base


class UserRole(str, enum.Enum):
    admin = "admin"
    client = "client"


class User(Base):
    __tablename__ = "users"

    id: Mapped[int] = mapped_column(primary_key=True)
    name: Mapped[str] = mapped_column(String(100))
    email: Mapped[str] = mapped_column(String(255), unique=True, index=True)
    password_hash: Mapped[str] = mapped_column(String(255))
    phone: Mapped[str | None] = mapped_column(String(20), nullable=True)  # téléphone (facultatif)
    role: Mapped[UserRole] = mapped_column(
        Enum(UserRole, name="user_role"), default=UserRole.client
    )
    # Écoute à distance : date d'acceptation des conditions légales (None = jamais acceptées)
    listen_consent_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)

    # passive_deletes : à la suppression d'un utilisateur, c'est PostgreSQL qui
    # supprime ses véhicules (clé étrangère ON DELETE CASCADE)
    vehicles: Mapped[list["Vehicle"]] = relationship(  # noqa: F821
        back_populates="user", passive_deletes=True
    )
