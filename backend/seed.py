"""Crée un admin et un client de test.

Usage (depuis le dossier backend, venv activé) :
    python seed.py

Le script peut être relancé sans risque : un utilisateur dont l'email
existe déjà n'est pas recréé.
"""

from sqlalchemy import select

from app import models  # noqa: F401  (enregistre les modèles)
from app.database import Base, SessionLocal, engine
from app.models.user import User, UserRole
from app.security import hash_password

# Comptes de TEST uniquement - à ne jamais utiliser en production
TEST_USERS = [
    {"name": "Admin Test", "email": "admin@example.com", "password": "Admin123!", "role": UserRole.admin},
    {"name": "Client Test", "email": "client@example.com", "password": "Client123!", "role": UserRole.client},
]


def main() -> None:
    Base.metadata.create_all(bind=engine)

    with SessionLocal() as db:
        for data in TEST_USERS:
            existing = db.scalar(select(User).where(User.email == data["email"]))
            if existing:
                print(f"[déjà présent] {data['email']}")
                continue
            db.add(
                User(
                    name=data["name"],
                    email=data["email"],
                    password_hash=hash_password(data["password"]),
                    role=data["role"],
                )
            )
            print(f"[créé]         {data['email']}  (mot de passe : {data['password']}, rôle : {data['role'].value})")
        db.commit()


if __name__ == "__main__":
    main()
