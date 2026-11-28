"""Alertes : détection (contact, survitesse, batterie) et routes /alerts."""

from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

import pytest
from sqlalchemy import select, text

from app.config import settings
from app.database import SessionLocal, engine
from app.migrations import run_migrations
from app.models.alert import Alert, VehicleState
from app.models.vehicle import Vehicle
from app.services import positions
from app.services.alerts import evaluate_point
from app.services.simulation import GpsPoint
from tests.fake_traccar import FakeTraccar

TZ = ZoneInfo("Africa/Casablanca")
T0 = datetime(2026, 6, 10, 8, 0, tzinfo=TZ)
ALICE_IMEI = "111111111111111"


def pt(minutes, speed=0.0, ignition=None, power_cut=None):
    return GpsPoint(T0 + timedelta(minutes=minutes), 33.5, -7.6, speed, 0.0, speed > 0, ignition, power_cut)


# ---------- Règles de détection (sans base) ----------

def test_ignition_on_only_when_it_changes():
    v, s = Vehicle(id=1, name="Dacia"), VehicleState(ignition=False, overspeed=False, power_cut=None)
    assert evaluate_point(v, s, pt(0, ignition=False)) == []
    alerts = evaluate_point(v, s, pt(1, ignition=True))
    assert [a.type for a in alerts] == ["ignition_on"]
    assert evaluate_point(v, s, pt(2, ignition=True)) == []        # déjà allumé
    s2 = VehicleState(ignition=None, overspeed=False, power_cut=None)
    assert evaluate_point(v, s2, pt(0, ignition=True)) == []       # état inconnu : pas d'alerte


def test_overspeed_with_limit_and_hysteresis():
    v, s = Vehicle(id=1, name="Dacia", speed_limit_kmh=80), VehicleState(ignition=None, overspeed=False)
    a = evaluate_point(v, s, pt(0, speed=95))
    assert [x.type for x in a] == ["overspeed"] and a[0].limit_kmh == 80 and a[0].speed_kmh == 95
    assert evaluate_point(v, s, pt(1, speed=100)) == []            # toujours en survitesse
    assert evaluate_point(v, s, pt(2, speed=78)) == []             # 78 > 75 : pas encore réarmé
    assert evaluate_point(v, s, pt(3, speed=85)) == []
    evaluate_point(v, s, pt(4, speed=70))                          # sous 75 : réarmé
    assert [x.type for x in evaluate_point(v, s, pt(5, speed=90))] == ["overspeed"]


def test_no_overspeed_without_limit():
    v, s = Vehicle(id=1, name="Dacia", speed_limit_kmh=None), VehicleState(overspeed=False)
    assert evaluate_point(v, s, pt(0, speed=180)) == []


def test_power_cut_only_if_tracker_reports_it():
    v, s = Vehicle(id=1, name="Dacia"), VehicleState(overspeed=False, power_cut=False)
    assert [a.type for a in evaluate_point(v, s, pt(0, power_cut=True))] == ["power_cut"]
    assert evaluate_point(v, s, pt(1, power_cut=True)) == []
    s2 = VehicleState(overspeed=False, power_cut=None)
    assert evaluate_point(v, s2, pt(0, power_cut=None)) == []      # traceur sans info batterie
    assert evaluate_point(v, s2, pt(1, power_cut=True)) == []      # 1re info connue : pas d'alerte


# ---------- De bout en bout avec un faux Traccar ----------

@pytest.fixture
def traccar(monkeypatch):
    fake = FakeTraccar()
    monkeypatch.setattr(settings, "simulation", False)
    monkeypatch.setattr(settings, "traccar_url", "https://traccar.test")
    positions.set_traccar_client(fake.client())
    yield fake
    positions.set_traccar_client(None)


@pytest.fixture
def clock(monkeypatch):
    """Horloge contrôlée par le test."""
    state = {"now": T0}
    monkeypatch.setattr(positions, "local_now", lambda: state["now"])
    return state


def _utc(minutes):
    return (T0 + timedelta(minutes=minutes)).astimezone(ZoneInfo("UTC")).strftime("%Y-%m-%dT%H:%M:%SZ")


def test_alerts_from_traccar_points(client, data, alice_h, admin_h, traccar, clock):
    vid = data["alice_vehicles"][0]
    client.patch(f"/vehicles/{vid}", headers=admin_h, json={"speed_limit_kmh": 80})
    traccar.add_device(10, ALICE_IMEI)
    traccar.add_position(10, _utc(-5), 33.5, -7.6, ignition=False, power=12.5)

    # 1er appel : état mémorisé, aucune alerte (pas d'historique d'alertes d'un coup)
    assert client.get("/alerts", headers=alice_h).json() == []

    # Nouveaux points : contact allumé, survitesse (54 nœuds = 100 km/h), batterie débranchée
    traccar.add_position(10, _utc(1), 33.5, -7.6, ignition=True, power=12.5)
    traccar.add_position(10, _utc(2), 33.51, -7.6, speed_knots=54, ignition=True, power=12.5)
    traccar.add_position(10, _utc(3), 33.52, -7.6, speed_knots=55, ignition=True, power=12.4)
    traccar.add_position(10, _utc(4), 33.53, -7.6, speed_knots=10, ignition=True, alarm="powerCut")
    clock["now"] = T0 + timedelta(minutes=5)

    alerts = client.get("/alerts", headers=alice_h).json()
    assert [a["type"] for a in alerts] == ["power_cut", "overspeed", "ignition_on"]  # plus récentes d'abord
    over = alerts[1]
    assert (over["speed_kmh"], over["limit_kmh"], over["vehicle_name"]) == (100.0, 80, "Alice 1")
    assert over["read"] is False

    # Aucun doublon au 2e appel
    clock["now"] = T0 + timedelta(minutes=6)
    assert len(client.get("/alerts", headers=alice_h).json()) == 3


def test_client_only_sees_own_alerts_admin_sees_all(client, data, alice_h, bob_h, admin_h):
    with SessionLocal() as db:
        for vid, kind in ((data["alice_vehicles"][0], "ignition_on"), (data["bob_vehicles"][0], "power_cut")):
            db.add(Alert(vehicle_id=vid, type=kind, message="x", occurred_at=T0))
        db.commit()
    assert [a["type"] for a in client.get("/alerts", headers=alice_h).json()] == ["ignition_on"]
    assert [a["type"] for a in client.get("/alerts", headers=bob_h).json()] == ["power_cut"]
    assert len(client.get("/alerts", headers=admin_h).json()) == 2
    assert client.get("/alerts").status_code == 401


def test_mark_read(client, data, alice_h, bob_h):
    with SessionLocal() as db:
        a1 = Alert(vehicle_id=data["alice_vehicles"][0], type="ignition_on", message="x", occurred_at=T0)
        a2 = Alert(vehicle_id=data["alice_vehicles"][1], type="overspeed", message="x", occurred_at=T0)
        b1 = Alert(vehicle_id=data["bob_vehicles"][0], type="power_cut", message="x", occurred_at=T0)
        db.add_all([a1, a2, b1])
        db.commit()
        ids = (a1.id, a2.id, b1.id)

    # Alice ne peut pas marquer l'alerte de Bob
    assert client.post("/alerts/mark-read", headers=alice_h, json={"ids": [ids[2]]}).json() == {"updated": 0}
    assert client.post("/alerts/mark-read", headers=alice_h, json={"ids": [ids[0]]}).json() == {"updated": 1}
    unread = client.get("/alerts?unread_only=true", headers=alice_h).json()
    assert [a["id"] for a in unread] == [ids[1]]
    assert client.post("/alerts/mark-read", headers=alice_h, json={}).json() == {"updated": 1}
    assert client.get("/alerts?unread_only=true", headers=alice_h).json() == []
    assert client.get("/alerts?unread_only=true", headers=bob_h).json()[0]["read"] is False


def test_filter_by_vehicle(client, data, alice_h):
    v1, v2 = data["alice_vehicles"]
    with SessionLocal() as db:
        db.add_all([Alert(vehicle_id=v1, type="ignition_on", message="x", occurred_at=T0),
                    Alert(vehicle_id=v2, type="ignition_on", message="x", occurred_at=T0)])
        db.commit()
    assert [a["vehicle_id"] for a in client.get(f"/alerts?vehicle_id={v2}", headers=alice_h).json()] == [v2]
    assert client.get(f"/alerts?vehicle_id={data['bob_vehicles'][0]}", headers=alice_h).json() == []


def test_simulation_produces_ignition_and_overspeed_alerts(client, data, alice_h, admin_h, clock):
    vid = data["alice_vehicles"][0]
    client.patch(f"/vehicles/{vid}", headers=admin_h, json={"speed_limit_kmh": 50})
    clock["now"] = datetime(2026, 11, 20, 5, 0, tzinfo=TZ)   # nuit : véhicule garé
    client.get("/alerts", headers=alice_h)
    clock["now"] = datetime(2026, 11, 20, 21, 0, tzinfo=TZ)  # après la journée de trajets
    types = [a["type"] for a in client.get(f"/alerts?vehicle_id={vid}", headers=alice_h).json()]
    assert types.count("ignition_on") >= 3       # plusieurs trajets dans la journée
    assert types.count("overspeed") >= 1        # vitesses simulées jusqu'à 60 km/h
    assert "power_cut" not in types


def test_alerts_do_not_fail_when_source_is_down(client, data, alice_h, traccar):
    traccar.down = True
    assert client.get("/alerts", headers=alice_h).status_code == 200


def test_speed_limit_validation(client, data, admin_h):
    vid = data["alice_vehicles"][0]
    assert client.patch(f"/vehicles/{vid}", headers=admin_h, json={"speed_limit_kmh": 5}).status_code == 422
    assert client.patch(f"/vehicles/{vid}", headers=admin_h, json={"speed_limit_kmh": 90}).json()["speed_limit_kmh"] == 90
    assert client.patch(f"/vehicles/{vid}", headers=admin_h, json={"speed_limit_kmh": None}).json()["speed_limit_kmh"] is None


def test_deleting_vehicle_deletes_its_alerts(client, data, admin_h):
    vid = data["alice_vehicles"][0]
    with SessionLocal() as db:
        db.add(Alert(vehicle_id=vid, type="ignition_on", message="x", occurred_at=T0))
        db.commit()
    assert client.delete(f"/vehicles/{vid}", headers=admin_h).status_code == 204
    with SessionLocal() as db:
        assert db.scalars(select(Alert)).all() == []


def test_migration_adds_missing_column_and_is_idempotent(data):
    with engine.begin() as conn:
        conn.execute(text("ALTER TABLE vehicles DROP COLUMN speed_limit_kmh"))
    run_migrations(engine)
    run_migrations(engine)  # 2e fois : sans erreur
    with engine.connect() as conn:
        cols = conn.execute(text(
            "SELECT column_name FROM information_schema.columns WHERE table_name='vehicles'")).scalars().all()
    assert "speed_limit_kmh" in cols
