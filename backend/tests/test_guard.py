"""Mode Garde : activation, déclenchement (contact / 100 m), push FCM, alarme SMS, journal."""

import json
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

import httpx
import pytest
from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from sqlalchemy import select

from app.config import settings
from app.database import SessionLocal
from app.models.alert import Alert
from app.models.guard import DeviceToken
from app.models.user import User
from app.models.vehicle import Vehicle
from app.services import alerts, guard, positions, push, simulation
from app.services.simulation import GpsPoint
from tests.fake_traccar import FakeTraccar

TZ = ZoneInfo("Africa/Casablanca")
DAY = datetime(2026, 11, 20, tzinfo=TZ).date()
ALICE_IMEI = "111111111111111"
TOKEN = "fcm-token-telephone-alice-0123456789"


@pytest.fixture
def clock(monkeypatch):
    state = {"now": datetime(2026, 11, 20, 3, 0, tzinfo=TZ)}  # 3 h du matin : garé, contact coupé
    monkeypatch.setattr(positions, "local_now", lambda: state["now"])
    return state


def first_departure():
    for p in simulation.generate_day(ALICE_IMEI, DAY, TZ):
        if p.ignition:
            return p.timestamp
    raise AssertionError("aucun départ simulé")


def check(vid, now):
    with SessionLocal() as db:
        v = db.get(Vehicle, vid)
        return [a.message for a in alerts.check_vehicle(db, v, now)]


class FakeGoogle:
    """Faux serveur OAuth + FCM."""

    def __init__(self):
        self.messages = []
        self.status = 200

    def handler(self, request: httpx.Request) -> httpx.Response:
        if request.url.host == "oauth2.googleapis.com":
            return httpx.Response(200, json={"access_token": "ya29.test", "expires_in": 3600})
        assert request.headers["Authorization"] == "Bearer ya29.test"
        self.messages.append(json.loads(request.content))
        if self.status != 200:
            return httpx.Response(self.status, json={"error": {"status": "NOT_FOUND", "message": "UNREGISTERED"}})
        return httpx.Response(200, json={"name": "projects/p/messages/1"})


@pytest.fixture
def fcm(monkeypatch):
    key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    pem = key.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8,
                            serialization.NoEncryption()).decode()
    monkeypatch.setattr(settings, "fcm_service_account_json", json.dumps(
        {"project_id": "gps-test", "client_email": "fcm@gps-test.iam.gserviceaccount.com", "private_key": pem}))
    fake = FakeGoogle()
    push.set_transport(httpx.MockTransport(fake.handler))
    yield fake
    push.set_transport(None)


def test_arm_refused_when_ignition_on(client, data, alice_h, clock):
    vid = data["alice_vehicles"][0]
    clock["now"] = first_departure() + timedelta(minutes=5)
    r = client.post(f"/vehicles/{vid}/guard", json={"enabled": True}, headers=alice_h)
    assert r.status_code == 409 and "contact" in r.json()["detail"]


def test_guard_triggers_once_on_departure_with_push(client, data, alice_h, clock, fcm):
    vid = data["alice_vehicles"][0]
    assert client.post("/devices", json={"token": TOKEN}, headers=alice_h).status_code == 204
    check(vid, clock["now"])  # 1er contrôle : mémorise l'état
    r = client.post(f"/vehicles/{vid}/guard", json={"enabled": True}, headers=alice_h)
    assert r.status_code == 200, r.text
    body = r.json()
    assert body["enabled"] is True and body["triggered_at"] is None and body["push_configured"] is True
    assert client.get("/vehicles", headers=alice_h).json()[0]["guard_enabled"] is True

    # Toujours garé : rien
    assert check(vid, clock["now"] + timedelta(minutes=30)) == []
    # Départ du matin : alerte immédiate
    created = check(vid, first_departure() + timedelta(minutes=10))
    guard_alerts = [m for m in created if m.startswith("Votre véhicule a démarré !")]
    assert len(guard_alerts) == 1 and "contact allumé" in guard_alerts[0]
    assert len(fcm.messages) == 1
    msg = fcm.messages[0]["message"]
    assert msg["token"] == TOKEN and msg["android"]["priority"] == "high"
    assert msg["data"]["type"] == "guard" and msg["data"]["vehicle_id"] == str(vid)

    # Une seule alerte par activation
    assert not [m for m in check(vid, first_departure() + timedelta(hours=3)) if "démarré" in m]
    st = client.get(f"/vehicles/{vid}/guard", headers=alice_h).json()
    assert st["triggered_at"] is not None
    assert [e["kind"] for e in st["events"]] == ["triggered", "armed"]
    assert st["events"][0]["reason"] == "ignition" and "1 téléphone" in st["events"][0]["detail"]
    types = [a["type"] for a in client.get("/alerts", headers=alice_h).json()]
    assert "guard" in types


def test_guard_movement_without_ignition():
    v = Vehicle(name="V", plate="P", imei="1", user_id=1, guard_enabled=True,
                guard_since=datetime(2026, 11, 20, 3, 0, tzinfo=TZ), guard_latitude=33.5, guard_longitude=-7.6)

    def pt(lat, minute, ignition=None):
        return GpsPoint(timestamp=datetime(2026, 11, 20, 3, minute, tzinfo=TZ), latitude=lat, longitude=-7.6,
                        speed_kmh=0.0, course=0.0, moving=False, ignition=ignition)
    assert guard.evaluate(v, pt(33.5005, 5)) is None             # ~55 m : bruit GPS
    reason, dist = guard.evaluate(v, pt(33.5012, 6))            # ~133 m : remorquage / vol
    assert reason == "movement" and dist > 100
    assert guard.evaluate(v, pt(33.5012, 0)) is None             # point antérieur à l'activation
    assert guard.evaluate(v, pt(33.5, 7, ignition=True))[0] == "ignition"
    v.guard_enabled = False
    assert guard.evaluate(v, pt(33.6, 8)) is None


def test_disarm_and_journal(client, data, alice_h, clock):
    vid = data["alice_vehicles"][0]
    client.post(f"/vehicles/{vid}/guard", json={"enabled": True}, headers=alice_h)
    r = client.post(f"/vehicles/{vid}/guard", json={"enabled": False}, headers=alice_h)
    assert r.json()["enabled"] is False
    assert [e["kind"] for e in r.json()["events"]] == ["disarmed", "armed"]
    assert r.json()["events"][1]["user_email"] == "alice@test.com"


def test_guard_other_client_404(client, data, bob_h):
    vid = data["alice_vehicles"][0]
    assert client.get(f"/vehicles/{vid}/guard", headers=bob_h).status_code == 404
    assert client.post(f"/vehicles/{vid}/guard", json={"enabled": True}, headers=bob_h).status_code == 404


def test_push_without_config_or_phone_does_not_fail(client, data, alice_h, clock):
    vid = data["alice_vehicles"][0]
    check(vid, clock["now"])
    client.post(f"/vehicles/{vid}/guard", json={"enabled": True}, headers=alice_h)
    created = check(vid, first_departure() + timedelta(minutes=10))
    assert any("démarré" in m for m in created)
    ev = client.get(f"/vehicles/{vid}/guard", headers=alice_h).json()["events"][0]
    assert "Aucune notification" in ev["detail"]


def test_unregistered_token_is_deleted(client, data, alice_h, fcm):
    client.post("/devices", json={"token": TOKEN}, headers=alice_h)
    fcm.status = 404
    with SessionLocal() as db:
        assert push.send_to_user(db, data["alice"], {"type": "test"}) == 0
        assert list(db.scalars(select(DeviceToken))) == []


def test_devices_register_and_unregister(client, data, alice_h, bob_h):
    assert client.post("/devices", json={"token": "court"}, headers=alice_h).status_code == 422
    client.post("/devices", json={"token": TOKEN}, headers=alice_h)
    client.post("/devices", json={"token": TOKEN}, headers=alice_h)  # pas de doublon
    with SessionLocal() as db:
        assert len(list(db.scalars(select(DeviceToken)))) == 1
    client.post("/devices", json={"token": TOKEN}, headers=bob_h)    # même téléphone, autre compte
    client.post("/devices/unregister", json={"token": TOKEN}, headers=bob_h)
    with SessionLocal() as db:
        assert list(db.scalars(select(DeviceToken))) == []


# ---------------------------------------------------------------- alarme SMS du boîtier

def set_phone(email, phone):
    with SessionLocal() as db:
        db.scalar(select(User).where(User.email == email)).phone = phone
        db.commit()


def test_sms_alarm_needs_phone_and_is_logged_in_simulation(client, data, alice_h):
    vid = data["alice_vehicles"][0]
    r = client.post(f"/vehicles/{vid}/guard/sms-alarm", json={"enabled": True}, headers=alice_h)
    assert r.status_code == 422
    set_phone("alice@test.com", "+212 6 12 34 56 78")
    r = client.post(f"/vehicles/{vid}/guard/sms-alarm", json={"enabled": True}, headers=alice_h)
    assert r.status_code == 200 and r.json()["sms_alarm"] is True
    assert "SOS,A,+212612345678#" in r.json()["events"][0]["detail"]


@pytest.fixture
def traccar(monkeypatch):
    fake = FakeTraccar()
    monkeypatch.setattr(settings, "simulation", False)
    monkeypatch.setattr(settings, "traccar_url", "https://traccar.test")
    positions.set_traccar_client(fake.client())
    yield fake
    positions.set_traccar_client(None)


def test_sms_alarm_sends_commands_to_traccar(client, data, alice_h, traccar):
    traccar.add_device(10, ALICE_IMEI)
    vid = data["alice_vehicles"][0]
    set_phone("alice@test.com", "0612345678")
    r = client.post(f"/vehicles/{vid}/guard/sms-alarm", json={"enabled": True}, headers=alice_h)
    assert r.status_code == 200
    assert [c["attributes"]["data"] for c in traccar.commands] == ["SOS,A,0612345678#", "ACCALM,ON,1#"]
    client.post(f"/vehicles/{vid}/guard/sms-alarm", json={"enabled": False}, headers=alice_h)
    assert traccar.commands[-1]["attributes"]["data"] == "ACCALM,OFF#"
    traccar.command_status = 500
    r = client.post(f"/vehicles/{vid}/guard/sms-alarm", json={"enabled": True}, headers=alice_h)
    assert r.status_code == 502


def test_guard_with_traccar_ignition(client, data, alice_h, traccar):
    traccar.add_device(10, ALICE_IMEI)
    traccar.add_position(10, "2026-06-10T02:00:00Z", 33.5, -7.6, ignition=False)
    vid = data["alice_vehicles"][0]
    with SessionLocal() as db:
        alerts.check_vehicle(db, db.get(Vehicle, vid), datetime(2026, 6, 10, 3, 1, tzinfo=TZ))
    assert client.post(f"/vehicles/{vid}/guard", json={"enabled": True}, headers=alice_h).status_code == 200
    traccar.add_position(10, "2026-06-10T02:05:00Z", 33.5, -7.6, ignition=True)
    with SessionLocal() as db:
        created = alerts.check_vehicle(db, db.get(Vehicle, vid), datetime(2026, 6, 10, 3, 10, tzinfo=TZ))
        assert any(a.type == "guard" for a in created)
    with SessionLocal() as db:
        assert db.scalar(select(Alert).where(Alert.type == "guard")) is not None
