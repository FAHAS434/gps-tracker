"""Ajouts pour l'espace admin Android : téléphone client, marque/modèle, carte de la flotte."""

from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

import pytest
from sqlalchemy import text

from app.config import settings
from app.database import engine
from app.migrations import run_migrations
from app.services import positions
from tests.fake_traccar import FakeTraccar

TZ = ZoneInfo("Africa/Casablanca")
NEW = {"name": "Karim", "email": "karim@test.com", "password": "Motdepasse1"}


# ---------- Téléphone des clients ----------

def test_client_phone_create_update_clear(client, data, admin_h):
    r = client.post("/users", headers=admin_h, json={**NEW, "phone": " +212 6 68-47-66-89 "})
    assert r.status_code == 201, r.text
    uid = r.json()["id"]
    assert r.json()["phone"] == "+212 6 68-47-66-89"
    assert client.patch(f"/users/{uid}", headers=admin_h, json={"phone": "0612345678"}).json()["phone"] == "0612345678"
    assert client.patch(f"/users/{uid}", headers=admin_h, json={"phone": None}).json()["phone"] is None
    assert client.post("/users", headers=admin_h, json={**NEW, "email": "x@test.com"}).json()["phone"] is None


@pytest.mark.parametrize("phone", ["abc", "12", "+212 6 68 47 66 89 12 34 56", "06-12-34-56-78-x"])
def test_invalid_phone_is_422(client, data, admin_h, phone):
    assert client.post("/users", headers=admin_h, json={**NEW, "phone": phone}).status_code == 422


# ---------- Marque / modèle des véhicules ----------

def test_vehicle_brand_model(client, data, admin_h):
    r = client.post("/vehicles", headers=admin_h, json={
        "name": "Dacia Duster", "brand": " Dacia ", "model": "Duster", "plate": "9-A-9",
        "imei": "359710000000099", "user_id": data["alice"], "speed_limit_kmh": 90})
    assert r.status_code == 201, r.text
    v = r.json()
    assert (v["brand"], v["model"], v["speed_limit_kmh"]) == ("Dacia", "Duster", 90)
    r = client.patch(f"/vehicles/{v['id']}", headers=admin_h, json={"model": "Sandero", "brand": None})
    assert (r.json()["brand"], r.json()["model"]) == (None, "Sandero")
    # véhicule sans marque/modèle : toujours accepté (compatibilité)
    assert client.post("/vehicles", headers=admin_h, json={
        "name": "X", "plate": "9-B-9", "imei": "359710000000098", "user_id": data["alice"]}).status_code == 201


def test_migration_adds_new_columns(data):
    with engine.begin() as conn:
        conn.execute(text("ALTER TABLE users DROP COLUMN phone"))
        conn.execute(text("ALTER TABLE vehicles DROP COLUMN brand"))
        conn.execute(text("ALTER TABLE vehicles DROP COLUMN model"))
    run_migrations(engine)
    with engine.connect() as conn:
        cols = set(conn.execute(text(
            "SELECT table_name || '.' || column_name FROM information_schema.columns "
            "WHERE table_name IN ('users', 'vehicles')")).scalars())
    assert {"users.phone", "vehicles.brand", "vehicles.model"} <= cols


# ---------- Carte de la flotte ----------

def test_fleet_simulation_admin_sees_all_client_own(client, data, admin_h, alice_h):
    fleet = client.get("/fleet/positions", headers=admin_h).json()
    assert len(fleet) == 3
    assert all(v["status"] == "online" and v["latitude"] for v in fleet)
    assert {v["owner_name"] for v in fleet} == {"Alice", "Bob"}
    own = client.get("/fleet/positions", headers=alice_h).json()
    assert sorted(v["vehicle_id"] for v in own) == sorted(data["alice_vehicles"])
    assert client.get("/fleet/positions").status_code == 401


def test_fleet_traccar_statuses(client, data, admin_h, monkeypatch):
    """Vérifier qu'un boîtier émet : en ligne / silencieux / jamais émis / IMEI inconnu."""
    now = datetime(2026, 6, 10, 12, 0, tzinfo=TZ)
    monkeypatch.setattr(positions, "local_now", lambda: now)
    fake = FakeTraccar()
    monkeypatch.setattr(settings, "simulation", False)
    monkeypatch.setattr(settings, "traccar_url", "https://traccar.test")
    positions.set_traccar_client(fake.client())
    try:
        utc = lambda m: (now - timedelta(minutes=m)).astimezone(ZoneInfo("UTC")).strftime("%Y-%m-%dT%H:%M:%SZ")
        fake.add_device(10, "111111111111111")                 # Alice 1 : en ligne (il y a 3 min)
        fake.add_position(10, utc(3), 33.5, -7.6, speed_knots=20)
        fake.add_device(11, "111111111111112")                 # Alice 2 : silencieux (2 h)
        fake.add_position(11, utc(120), 33.6, -7.5)
        fake.add_device(12, "222222222222221")                 # Bob 1 : installé, jamais émis
        fleet = {v["plate"]: v for v in client.get("/fleet/positions", headers=admin_h).json()}
        assert (fleet["A-1"]["status"], fleet["A-1"]["minutes_ago"]) == ("online", 3)
        assert fleet["A-1"]["speed_kmh"] == 37.0
        assert (fleet["A-2"]["status"], fleet["A-2"]["minutes_ago"]) == ("stale", 120)
        assert fleet["B-1"]["status"] == "no_position" and fleet["B-1"]["latitude"] is None

        fake.devices = [d for d in fake.devices if d["id"] != 12]      # IMEI absent de Traccar
        positions.set_traccar_client(fake.client())
        fleet = {v["plate"]: v for v in client.get("/fleet/positions", headers=admin_h).json()}
        assert fleet["B-1"]["status"] == "unknown_device" and "IMEI" in fleet["B-1"]["detail"]

        fake.down = True
        fleet = client.get("/fleet/positions", headers=admin_h).json()
        assert {v["status"] for v in fleet} == {"error"}               # jamais de plantage
    finally:
        positions.set_traccar_client(None)
