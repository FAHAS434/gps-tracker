from typing import Annotated

from pydantic import BaseModel, ConfigDict, EmailStr, Field, StringConstraints, field_validator

from app.models.user import UserRole
from app.security import BCRYPT_MAX_BYTES

# Téléphone : chiffres, espaces, points, tirets, "+" au début (ex. +212 6 12 34 56 78)
Phone = Annotated[str, StringConstraints(strip_whitespace=True, pattern=r"^\+?[0-9][0-9 .-]{5,19}$")]


class UserOut(BaseModel):
    """Utilisateur renvoyé par l'API (jamais le password_hash)."""

    model_config = ConfigDict(from_attributes=True)

    id: int
    name: str
    email: str
    role: UserRole
    phone: str | None = None


class UserCreate(BaseModel):
    """Création d'un compte par un admin (client par défaut)."""

    name: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=100)]
    email: EmailStr
    password: str = Field(min_length=8)
    role: UserRole = UserRole.client
    phone: Phone | None = None

    @field_validator("email")
    @classmethod
    def lowercase_email(cls, value: str) -> str:
        # Les emails sont stockés en minuscules (le login compare en minuscules)
        return value.lower()

    @field_validator("password")
    @classmethod
    def password_fits_bcrypt(cls, value: str) -> str:
        if len(value.encode("utf-8")) > BCRYPT_MAX_BYTES:
            raise ValueError("Mot de passe trop long (72 octets maximum)")
        return value


class UserUpdate(BaseModel):
    """Modification partielle d'un compte : seuls les champs envoyés changent.
    password : nouveau mot de passe (facultatif)."""

    name: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=100)] | None = None
    email: EmailStr | None = None
    password: str | None = Field(default=None, min_length=8)
    phone: Phone | None = None  # null = effacer le téléphone

    @field_validator("email")
    @classmethod
    def lowercase_email(cls, value: str | None) -> str | None:
        return value.lower() if value else value

    @field_validator("password")
    @classmethod
    def password_fits_bcrypt(cls, value: str | None) -> str | None:
        if value is not None and len(value.encode("utf-8")) > BCRYPT_MAX_BYTES:
            raise ValueError("Mot de passe trop long (72 octets maximum)")
        return value
