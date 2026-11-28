"""Création du premier compte admin au démarrage (sans terminal ni seed.py)."""

import logging

from sqlalchemy import select
from sqlalchemy.orm import Session

from app.config import settings
from app.models.user import User, UserRole
from app.security import hash_password

logger = logging.getLogger("uvicorn.error")


def ensure_admin(db: Session) -> None:
    """Crée l'admin ADMIN_EMAIL / ADMIN_PASSWORD s'il n'existe pas encore.

    - Rien à faire si les variables sont vides.
    - Si l'email existe déjà, on ne touche à rien (le mot de passe n'est
      jamais écrasé : changer ADMIN_PASSWORD plus tard n'a pas d'effet).
    """
    email = settings.admin_email.strip().lower()
    if not email or not settings.admin_password:
        return
    if db.scalar(select(User).where(User.email == email)):
        return
    if len(settings.admin_password) < 8:
        logger.warning("ADMIN_PASSWORD trop court (8 caractères min.) : admin non créé")
        return
    db.add(
        User(
            name=settings.admin_name,
            email=email,
            password_hash=hash_password(settings.admin_password),
            role=UserRole.admin,
        )
    )
    db.commit()
    logger.info("Compte admin créé : %s", email)
