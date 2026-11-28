from datetime import datetime, timedelta, timezone

import bcrypt
import jwt

from app.config import settings
from app.models.user import UserRole

# bcrypt ne prend en compte que les 72 premiers octets d'un mot de passe
BCRYPT_MAX_BYTES = 72


def hash_password(password: str) -> str:
    """Hache un mot de passe avec bcrypt (sel aléatoire inclus dans le hash)."""
    data = password.encode("utf-8")
    if len(data) > BCRYPT_MAX_BYTES:
        raise ValueError("Mot de passe trop long (72 octets maximum).")
    return bcrypt.hashpw(data, bcrypt.gensalt()).decode("utf-8")


def verify_password(password: str, password_hash: str) -> bool:
    """Vérifie un mot de passe en clair contre son hash bcrypt."""
    data = password.encode("utf-8")
    if len(data) > BCRYPT_MAX_BYTES:
        return False
    try:
        return bcrypt.checkpw(data, password_hash.encode("utf-8"))
    except ValueError:
        # hash invalide en base
        return False


# Hash factice : utilisé quand l'email n'existe pas, pour que la réponse
# prenne le même temps (évite de deviner quels emails existent).
DUMMY_PASSWORD_HASH = hash_password("dummy-password-for-timing")


def token_lifetime(role: UserRole) -> timedelta:
    """Durée de validité du token selon le rôle.

    - admin  : courte (back-office web, ACCESS_TOKEN_EXPIRE_MINUTES, 60 min par défaut)
    - client : longue (app mobile, CLIENT_TOKEN_EXPIRE_DAYS, 30 jours par défaut)
    """
    if role == UserRole.admin:
        return timedelta(minutes=settings.access_token_expire_minutes)
    return timedelta(days=settings.client_token_expire_days)


def create_access_token(user_id: int, lifetime: timedelta) -> str:
    """Crée un JWT signé contenant l'id de l'utilisateur (claim "sub")."""
    now = datetime.now(timezone.utc)
    payload = {
        "sub": str(user_id),
        "iat": now,
        "exp": now + lifetime,
    }
    return jwt.encode(payload, settings.jwt_secret_key, algorithm=settings.jwt_algorithm)


def decode_access_token(token: str) -> int | None:
    """Renvoie l'id utilisateur du token, ou None si le token est invalide/expiré."""
    try:
        payload = jwt.decode(
            token,
            settings.jwt_secret_key,
            algorithms=[settings.jwt_algorithm],
            options={"require": ["sub", "exp"]},
        )
        return int(payload["sub"])
    except (jwt.PyJWTError, ValueError, TypeError):
        return None
