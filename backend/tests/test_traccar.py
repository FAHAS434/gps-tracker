"""Mode réel (SIMULATION=false) : positions lues dans un FAUX serveur Traccar."""

from datetime import datetime, timezone
from zoneinfo import ZoneInfo

import httpx
import pytest

from app.config import settings
from app.services import positions
from app.services.traccar import TraccarClient, parse_position
from tests.fake_traccar import FakeTraccar

TZ = ZoneInfo("Africa/Casablanca")
ALICE_IMEI = "111111111111111"  # imei du 1er véhicule d'Alice (conftest)


@pytest.fixture
def traccar(monkeypatch):
    """Active le mode réel avec un faux Traccar."""
    fake = FakeTraccar()
    monkeypatch.setattr(settings, "simulation", False)
    monkeypatch.setattr(settings, "traccar_url", "https://traccar.test")
    positions.set_traccar_client(fake.client())
    yield fake
    positions.set_traccar_client(None)


# ---------- Conversion des positions Traccar ----------

def test_parse_position_converts_knots_and_attributes():
    p = parse_position({
        "fixTime": "2026-06-10T09:30:00.000+00:00", "latitude": 33.57, "longitude": -7.59,
        "speed": 27.0, "course": 90.0, "attributes": {"ignition": True, "motion": True, "power": 12.6},
    }, TZ)
    assert p.speed_kmh == 50.0               # 27 nœuds = 50 km/h
    assert p.timestamp.hour == 10            # 09:30 UTC = 10:30 à Casablanca (UTC+1 en juin)
    assert (p.ignition, p.moving, p.power_cut) == (True, True, False)


def test_parse_position_power_cut_and_unknown_values():
    alarm = parse_position({"fixTime": "2026-06-10T09:30:00Z", "latitude": 1, "longitude": 2,
                            "speed": 0, "attributes": {"alarm": "powerCut"}}, TZ)
    low_volt = parse_position({"fixTime": "2026-06-10T09:30:00Z", "latitude": 1, "longitude": 2,
                               "speed": 0, "attributes": {"power": 0.2}}, TZ)
    unknown = parse_position({"fixTime": "2026-06-10T09:30:00Z", "latitude": 1, "longitude": 2,
                              "speed": 2.0, "attributes": {}}, TZ)
    assert alarm.power_cut is True and low_volt.power_cut is True
    assert unknown.power_cut is None and unknown.ignition is None
    assert unknown.moving is True            # pas d'attribut "motion" : 3,7 km/h > 3 km/h


# ---------- Routes en mode réel ----------

def test_position_comes_from_traccar(client, data, alice_h, traccar):
    traccar.add_device(10, ALICE_IMEI)
    traccar.add_position(10, "2026-06-10T09:00:00Z", 33.50, -7.60, speed_knots=10)
    traccar.add_position(10, "2026-06-10T09:05:00Z", 33.55, -7.62, speed_knots=27, course=45,
                         ignition=True)
    vid = data["alice_vehicles"][0]
    r = client.get(f"/vehicles/{vid}/position", headers=alice_h)
    assert r.status_code == 200, r.text
    body = r.json()
    assert body["simulated"] is False
    assert (body["latitude"], body["longitude"], body["speed_kmh"]) == (33.55, -7.62, 50.0)
    assert body["ignition"] is True
    # le token Traccar est bien envoyé, l'IMEI sert à trouver l'appareil
    assert traccar.requests[0].headers["Authorization"] == f"Bearer {FakeTraccar.TOKEN}"
    assert traccar.requests[0].url.params["uniqueId"] == ALICE_IMEI


def test_history_uses_casablanca_day_in_utc(client, data, alice_h, traccar):
    traccar.add_device(10, ALICE_IMEI)
    traccar.add_position(10, "2026-06-09T22:59:00Z", 33.0, -7.0)  # 23:59 le 9 juin à Casablanca
    traccar.add_position(10, "2026-06-09T23:10:00Z", 33.1, -7.1)  # 00:10 le 10 juin
    traccar.add_position(10, "2026-06-10T12:00:00Z", 33.2, -7.2)
    traccar.add_position(10, "2026-06-10T23:30:00Z", 33.3, -7.3)  # 00:30 le 11 juin
    vid = data["alice_vehicles"][0]
    r = client.get(f"/vehicles/{vid}/history?date=2026-06-10", headers=alice_h)
    assert r.status_code == 200
    assert [p["latitude"] for p in r.json()["positions"]] == [33.1, 33.2]
    request = traccar.requests[-1]
    assert request.url.params["from"] == "2026-06-09T23:00:00Z"   # 00:00 à Casablanca (UTC+1)
    assert request.url.params["to"] == "2026-06-10T22:59:59Z"


def test_unknown_imei_in_traccar_is_404(client, data, alice_h, traccar):
    vid = data["alice_vehicles"][0]
    r = client.get(f"/vehicles/{vid}/position", headers=alice_h)
    assert r.status_code == 404
    assert "IMEI" in r.json()["detail"]


def test_no_position_yet_is_404(client, data, alice_h, traccar):
    traccar.add_device(10, ALICE_IMEI)
    r = client.get(f"/vehicles/{data['alice_vehicles'][0]}/position", headers=alice_h)
    assert r.status_code == 404
    assert "Aucune position" in r.json()["detail"]


def test_traccar_down_is_503(client, data, alice_h, traccar):
    traccar.down = True
    r = client.get(f"/vehicles/{data['alice_vehicles'][0]}/position", headers=alice_h)
    assert r.status_code == 503
    assert "injoignable" in r.json()["detail"]


def test_bad_traccar_credentials_is_503(client, data, alice_h, traccar):
    traccar.add_device(10, ALICE_IMEI)
    positions.set_traccar_client(traccar.client(token="mauvais"))
    r = client.get(f"/vehicles/{data['alice_vehicles'][0]}/position", headers=alice_h)
    assert r.status_code == 503
    assert "Identifiants Traccar" in r.json()["detail"]


def test_other_client_vehicle_never_reaches_traccar(client, data, alice_h, traccar):
    r = client.get(f"/vehicles/{data['bob_vehicles'][0]}/position", headers=alice_h)
    assert r.status_code == 404
    assert traccar.requests == []   # refusé AVANT d'interroger Traccar


def test_device_id_is_cached(traccar):
    traccar.add_device(10, ALICE_IMEI)
    traccar.add_position(10, "2026-06-10T09:00:00Z", 33.5, -7.6)
    c = traccar.client()
    c.latest(ALICE_IMEI, TZ)
    c.latest(ALICE_IMEI, TZ)
    device_calls = [r for r in traccar.requests if r.url.path == "/api/devices"]
    assert len(device_calls) == 1


def test_basic_auth_when_no_token():
    seen = []

    def handler(request):
        seen.append(request.headers.get("Authorization"))
        return httpx.Response(200, json=[])

    c = TraccarClient("https://t.test", user="admin", password="secret", transport=httpx.MockTransport(handler))
    with pytest.raises(Exception):
        c.device_id("1")
    assert seen[0].startswith("Basic ")


def test_without_traccar_url_and_without_simulation_is_503(client, data, alice_h, monkeypatch):
    monkeypatch.setattr(settings, "simulation", False)
    monkeypatch.setattr(settings, "traccar_url", "")
    r = client.get(f"/vehicles/{data['alice_vehicles'][0]}/position", headers=alice_h)
    assert r.status_code == 503
    assert "TRACCAR_URL" in r.json()["detail"]


def test_points_between_in_simulation_crosses_midnight(data):
    from app.database import SessionLocal
    from app.models.vehicle import Vehicle
    with SessionLocal() as db:
        v = db.get(Vehicle, data["alice_vehicles"][0])
        start = datetime(2026, 11, 20, 23, 50, tzinfo=TZ)
        end = datetime(2026, 11, 21, 0, 10, tzinfo=TZ)
        pts = positions.get_points_between(v, start, end)
    assert [p.timestamp.strftime("%d %H:%M") for p in pts] == [
        "20 23:52", "20 23:54", "20 23:56", "20 23:58", "21 00:00", "21 00:02", "21 00:04",
        "21 00:06", "21 00:08", "21 00:10"]
    assert all(p.timestamp.tzinfo is not None for p in pts)
    assert datetime(2026, 11, 20, tzinfo=timezone.utc)  # import utilisé
