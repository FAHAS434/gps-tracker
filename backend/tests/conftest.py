"""Configuration des tests.

Les tests utilisent une base SÉPARÉE (gps_tracker_test par défaut) qui est
vidée avant chaque test. Ne jamais pointer TEST_DB_NAME vers la vraie base.
"""

import os

# Doit être fait AVANT d'importer l'application (les variables
# d'environnement ont priorité sur le fichier .env).
os.environ["DB_NAME"] = os.environ.get("TEST_DB_NAME", "gps_tracker_test")
# SÉCURITÉ : ne jamais utiliser une DATABASE_URL du .env (ex. Neon) pour les tests,
# car ils SUPPRIMENT toutes les tables. Variable d'env vide = prioritaire sur .env.
os.environ["DATABASE_URL"] = ""
# Pas de création d'admin automatique pendant les tests
os.environ["ADMIN_EMAIL"] = ""
os.environ["SIMULATION"] = "true"
os.environ["ALERT_CHECK_INTERVAL"] = "0"  # pas de contrôle de fond pendant les tests
os.environ["GEOCODING_ENABLED"] = "false"  # jamais d'appel à Nominatim dans les tests
os.environ.setdefault("JWT_SECRET_KEY", "test-secret-key-only-for-tests-0123456789")

import pytest  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402

from app.database import Base, SessionLocal, engine  # noqa: E402
from app.main import app  # noqa: E402
from app.models.user import User, UserRole  # noqa: E402
from app.models.vehicle import Vehicle  # noqa: E402
from app.security import hash_password  # noqa: E402

PASSWORD = "Secret123!"


# Dernier garde-fou : refuse de vider une base dont le nom ne finit pas par "_test"
assert engine.url.database.endswith("_test"), f"Base de test invalide : {engine.url.database}"


@pytest.fixture(autouse=True)
def clean_db():
    Base.metadata.drop_all(bind=engine)
    Base.metadata.create_all(bind=engine)
    yield


@pytest.fixture
def client():
    with TestClient(app) as c:
        yield c


@pytest.fixture
def data():
    """Un admin, deux clients (A et B) et leurs véhicules."""
    with SessionLocal() as db:
        admin = User(name="Admin", email="admin@test.com", password_hash=hash_password(PASSWORD), role=UserRole.admin)
        alice = User(name="Alice", email="alice@test.com", password_hash=hash_password(PASSWORD), role=UserRole.client)
        bob = User(name="Bob", email="bob@test.com", password_hash=hash_password(PASSWORD), role=UserRole.client)
        db.add_all([admin, alice, bob])
        db.flush()
        db.add_all([
            Vehicle(name="Alice 1", plate="A-1", imei="111111111111111", user_id=alice.id),
            Vehicle(name="Alice 2", plate="A-2", imei="111111111111112", user_id=alice.id),
            Vehicle(name="Bob 1", plate="B-1", imei="222222222222221", user_id=bob.id),
        ])
        db.commit()
        ids = {
            "admin": admin.id,
            "alice": alice.id,
            "bob": bob.id,
            "alice_vehicles": [v.id for v in alice.vehicles],
            "bob_vehicles": [v.id for v in bob.vehicles],
        }
    return ids


def auth_headers(client: TestClient, email: str) -> dict[str, str]:
    r = client.post("/auth/login", json={"email": email, "password": PASSWORD})
    assert r.status_code == 200, r.text
    return {"Authorization": f"Bearer {r.json()['access_token']}"}


@pytest.fixture
def admin_h(client, data):
    return auth_headers(client, "admin@test.com")


@pytest.fixture
def alice_h(client, data):
    return auth_headers(client, "alice@test.com")


@pytest.fixture
def bob_h(client, data):
    return auth_headers(client, "bob@test.com")
