"""Crée des comptes et des véhicules de test.

Usage (depuis le dossier backend, venv activé) :
    python seed.py

Le script peut être relancé sans risque : un utilisateur (email) ou un
véhicule (plaque) qui existe déjà n'est pas recréé.
"""

from sqlalchemy import select

from app import models  # noqa: F401  (enregistre les modèles)
from app.database import Base, SessionLocal, engine
from app.models.user import User, UserRole
from app.models.vehicle import Vehicle
from app.security import hash_password

# Comptes de TEST uniquement - à ne jamais utiliser en production
TEST_USERS = [
    {"name": "Admin Test", "email": "admin@example.com", "password": "Admin123!", "role": UserRole.admin},
    {"name": "Client Test", "email": "client@example.com", "password": "Client123!", "role": UserRole.client},
    {"name": "Client Deux", "email": "client2@example.com", "password": "Client123!", "role": UserRole.client},
]

# Véhicules de test : (email du propriétaire, nom, plaque, IMEI)
TEST_VEHICLES = [
    ("client@example.com", "Dacia Logan", "12345-A-1", "359710000000001"),
    ("client@example.com", "Renault Kangoo", "23456-B-1", "359710000000002"),
    ("client2@example.com", "Peugeot 208", "34567-D-6", "359710000000003"),
]


def main() -> None:
    Base.metadata.create_all(bind=engine)

    with SessionLocal() as db:
        for data in TEST_USERS:
            if db.scalar(select(User).where(User.email == data["email"])):
                print(f"[déjà présent] utilisateur {data['email']}")
                continue
            db.add(
                User(
                    name=data["name"],
                    email=data["email"],
                    password_hash=hash_password(data["password"]),
                    role=data["role"],
                )
            )
            print(f"[créé]         utilisateur {data['email']}  (mot de passe : {data['password']}, rôle : {data['role'].value})")
        db.commit()

        for owner_email, name, plate, imei in TEST_VEHICLES:
            if db.scalar(select(Vehicle).where(Vehicle.plate == plate)):
                print(f"[déjà présent] véhicule {plate}")
                continue
            owner = db.scalar(select(User).where(User.email == owner_email))
            db.add(Vehicle(name=name, plate=plate, imei=imei, user_id=owner.id))
            print(f"[créé]         véhicule {plate} ({name}) -> {owner_email}")
        db.commit()


if __name__ == "__main__":
    main()
