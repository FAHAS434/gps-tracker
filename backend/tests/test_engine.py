"""Coupure moteur : sécurité (vitesse), journal, simulation et Traccar."""

from datetime import datetime
from zoneinfo import ZoneInfo

import pytest
from sqlalchemy import select

from app.config import settings
from app.database import SessionLocal
from app.models.engine import EngineCommand
from app.services import positions, simulation
from tests.fake_traccar import FakeTraccar

TZ = ZoneInfo("Africa/Casablanca")
DAY = datetime(2026, 11, 20, tzinfo=TZ).date()
ALICE_IMEI = "111111111111111"


@pytest.fixture
def clock(monkeypatch):
    state = {"now": datetime(2026, 11, 20, 3, 0, tzinfo=TZ)}  # 3 h du matin : garé
    monkeypatch.setattr(positions, "local_now", lambda: state["now"])
    return state


def moving_time():
    """Un instant où le véhicule simulé roule à plus de 5 km/h."""
    for p in simulation.generate_day(ALICE_IMEI, DAY, TZ):
        if p.speed_kmh > 20:
            return p.timestamp
    raise AssertionError("aucun trajet simulé")


def test_stop_when_parked_is_recorded_in_simulation(client, data, alice_h, clock):
    vid = data["alice_vehicles"][0]
    r = client.post(f"/vehicles/{vid}/engine-stop", headers=alice_h)
    assert r.status_code == 200, r.text
    body = r.json()
    assert (body["command"], body["status"], body["user_email"]) == ("stop", "simulated", "alice@test.com")
    assert body["speed_kmh"] == 0.0
    st = client.get(f"/vehicles/{vid}/engine-commands", headers=alice_h).json()
    assert st["engine_stopped"] is True and len(st["commands"]) == 1


def test_stop_refused_when_moving_and_refusal_logged(client, data, alice_h, clock):
    vid = data["alice_vehicles"][0]
    clock["now"] = moving_time()
    r = client.post(f"/vehicles/{vid}/engine-stop", headers=alice_h)
    assert r.status_code == 409
    assert "en mouvement" in r.json()["detail"]
    st = client.get(f"/vehicles/{vid}/engine-commands", headers=alice_h).json()
    assert st["engine_stopped"] is False
    assert [(c["command"], c["status"]) for c in st["commands"]] == [("stop", "refused")]
    assert st["commands"][0]["speed_kmh"] > 5


def test_resume_is_allowed_and_updates_state(client, data, alice_h, clock):
    vid = data["alice_vehicles"][0]
    client.post(f"/vehicles/{vid}/engine-stop", headers=alice_h)
    clock["now"] = moving_time()   # rétablir ne vérifie pas la vitesse
    r = client.post(f"/vehicles/{vid}/engine-resume", headers=alice_h)
    assert r.status_code == 200 and r.json()["command"] == "resume"
    st = client.get(f"/vehicles/{vid}/engine-commands", headers=alice_h).json()
    assert st["engine_stopped"] is False
    assert [c["command"] for c in st["commands"]] == ["resume", "stop"]   # plus récente d'abord


def test_access_rules(client, data, alice_h, admin_h, clock):
    bob_vid = data["bob_vehicles"][0]
    assert client.post(f"/vehicles/{bob_vid}/engine-stop", headers=alice_h).status_code == 404
    assert client.get(f"/vehicles/{bob_vid}/engine-commands", headers=alice_h).status_code == 404
    assert client.post(f"/vehicles/{bob_vid}/engine-stop").status_code == 401
    r = client.post(f"/vehicles/{bob_vid}/engine-stop", headers=admin_h)
    assert r.status_code == 200 and r.json()["user_email"] == "admin@test.com"
    with SessionLocal() as db:   # la tentative d'Alice n'a rien journalisé (404 avant)
        assert [c.user_email for c in db.scalars(select(EngineCommand))] == ["admin@test.com"]


# ---------- Mode réel (faux Traccar) ----------

@pytest.fixture
def traccar(monkeypatch):
    fake = FakeTraccar()
    monkeypatch.setattr(settings, "simulation", False)
    monkeypatch.setattr(settings, "traccar_url", "https://traccar.test")
    positions.set_traccar_client(fake.client())
    yield fake
    positions.set_traccar_client(None)


def test_traccar_receives_engine_commands(client, data, alice_h, traccar):
    traccar.add_device(10, ALICE_IMEI)
    traccar.add_position(10, "2026-06-10T09:00:00Z", 33.5, -7.6, speed_knots=1)  # 1,9 km/h
    vid = data["alice_vehicles"][0]
    r = client.post(f"/vehicles/{vid}/engine-stop", headers=alice_h)
    assert r.status_code == 200 and r.json()["status"] == "sent"
    client.post(f"/vehicles/{vid}/engine-resume", headers=alice_h)
    assert traccar.commands == [{"deviceId": 10, "type": "engineStop"}, {"deviceId": 10, "type": "engineResume"}]


def test_traccar_refuses_when_moving(client, data, alice_h, traccar):
    traccar.add_device(10, ALICE_IMEI)
    traccar.add_position(10, "2026-06-10T09:00:00Z", 33.5, -7.6, speed_knots=30)  # 55,6 km/h
    r = client.post(f"/vehicles/{data['alice_vehicles'][0]}/engine-stop", headers=alice_h)
    assert r.status_code == 409
    assert traccar.commands == []   # rien n'est envoyé au véhicule


def test_unknown_speed_refuses_stop(client, data, alice_h, traccar):
    traccar.add_device(10, ALICE_IMEI)   # aucun point reçu
    vid = data["alice_vehicles"][0]
    r = client.post(f"/vehicles/{vid}/engine-stop", headers=alice_h)
    assert r.status_code == 409 and "Vitesse inconnue" in r.json()["detail"]
    assert traccar.commands == []
    st = client.get(f"/vehicles/{vid}/engine-commands", headers=alice_h).json()
    assert st["commands"][0]["status"] == "refused"


def test_traccar_failure_is_502_and_logged(client, data, alice_h, traccar):
    traccar.add_device(10, ALICE_IMEI)
    traccar.add_position(10, "2026-06-10T09:00:00Z", 33.5, -7.6)
    traccar.command_status = 400
    vid = data["alice_vehicles"][0]
    r = client.post(f"/vehicles/{vid}/engine-stop", headers=alice_h)
    assert r.status_code == 502
    st = client.get(f"/vehicles/{vid}/engine-commands", headers=alice_h).json()
    assert st["commands"][0]["status"] == "failed" and st["engine_stopped"] is False


def test_log_keeps_email_after_user_deleted(client, data, alice_h, admin_h, clock):
    vid = data["alice_vehicles"][0]
    assert client.post(f"/vehicles/{vid}/engine-stop", headers=alice_h).status_code == 200
    # Le véhicule passe à Bob, puis le compte d'Alice est supprimé
    client.patch(f"/vehicles/{vid}", headers=admin_h, json={"user_id": data["bob"]})
    assert client.delete(f"/users/{data['alice']}", headers=admin_h).status_code == 204
    with SessionLocal() as db:
        entry = db.scalars(select(EngineCommand)).one()
        assert entry.user_id is None                   # compte supprimé
        assert entry.user_email == "alice@test.com"    # mais on sait toujours QUI a coupé
