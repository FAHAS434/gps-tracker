"""Zones (géofencing) : routes et alertes d'entrée / sortie."""

from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

import pytest

from app.config import settings
from app.models.vehicle import Vehicle
from app.models.zone import Zone
from app.services import positions
from app.services.geo import distance_m
from app.services.simulation import GpsPoint
from app.services.zones import evaluate_zone
from tests.fake_traccar import FakeTraccar

TZ = ZoneInfo("Africa/Casablanca")
T0 = datetime(2026, 6, 10, 8, 0, tzinfo=TZ)
CENTER = (33.5731, -7.5898)  # Casablanca
ZONE = {"name": "Dépôt", "latitude": CENTER[0], "longitude": CENTER[1], "radius_m": 500}


def at(lat, lon, minutes=0):
    return GpsPoint(T0 + timedelta(minutes=minutes), lat, lon, 30.0, 0.0, True)


def test_distance_m():
    # 0,01° de latitude ≈ 1 112 m
    assert 1100 < distance_m(33.0, -7.0, 33.01, -7.0) < 1125
    assert distance_m(*CENTER, *CENTER) == 0


# ---------- Règles (sans base) ----------

def test_enter_and_exit_alerts_only_on_change():
    v = Vehicle(id=1, name="Dacia")
    z = Zone(name="Dépôt", latitude=CENTER[0], longitude=CENTER[1], radius_m=500,
             alert_on_enter=True, alert_on_exit=True, last_inside=None)
    assert evaluate_zone(v, z, at(33.60, -7.59)) is None           # 1re évaluation : pas d'alerte
    assert z.last_inside is False
    assert evaluate_zone(v, z, at(33.59, -7.59)) is None           # toujours dehors
    enter = evaluate_zone(v, z, at(33.5735, -7.5898))              # ~45 m du centre
    assert enter.type == "geofence_enter" and enter.zone_name == "Dépôt"
    assert evaluate_zone(v, z, at(33.574, -7.590)) is None         # toujours dedans
    assert evaluate_zone(v, z, at(33.58, -7.59)).type == "geofence_exit"  # ~770 m


def test_enter_or_exit_can_be_disabled():
    v = Vehicle(id=1, name="Dacia")
    z = Zone(name="Z", latitude=CENTER[0], longitude=CENTER[1], radius_m=500,
             alert_on_enter=False, alert_on_exit=True, last_inside=False)
    assert evaluate_zone(v, z, at(*CENTER)) is None                # entrée : désactivée
    assert z.last_inside is True                                   # l'état est quand même suivi
    assert evaluate_zone(v, z, at(33.60, -7.59)).type == "geofence_exit"


# ---------- Routes ----------

def test_client_creates_lists_and_deletes_own_zone(client, data, alice_h):
    vid = data["alice_vehicles"][0]
    r = client.post(f"/vehicles/{vid}/zones", headers=alice_h, json=ZONE)
    assert r.status_code == 201, r.text
    zone = r.json()
    assert (zone["name"], zone["radius_m"], zone["alert_on_enter"], zone["inside"]) == ("Dépôt", 500, True, None)
    assert [z["id"] for z in client.get(f"/vehicles/{vid}/zones", headers=alice_h).json()] == [zone["id"]]
    assert client.delete(f"/zones/{zone['id']}", headers=alice_h).status_code == 204
    assert client.get(f"/vehicles/{vid}/zones", headers=alice_h).json() == []


def test_client_cannot_touch_other_client_zones(client, data, alice_h, bob_h):
    bob_vid = data["bob_vehicles"][0]
    assert client.post(f"/vehicles/{bob_vid}/zones", headers=alice_h, json=ZONE).status_code == 404
    assert client.get(f"/vehicles/{bob_vid}/zones", headers=alice_h).status_code == 404
    zid = client.post(f"/vehicles/{bob_vid}/zones", headers=bob_h, json=ZONE).json()["id"]
    assert client.delete(f"/zones/{zid}", headers=alice_h).status_code == 404
    assert len(client.get(f"/vehicles/{bob_vid}/zones", headers=bob_h).json()) == 1


def test_admin_can_manage_any_zone(client, data, admin_h, bob_h):
    bob_vid = data["bob_vehicles"][0]
    zid = client.post(f"/vehicles/{bob_vid}/zones", headers=admin_h, json=ZONE).json()["id"]
    assert len(client.get(f"/vehicles/{bob_vid}/zones", headers=bob_h).json()) == 1
    assert client.delete(f"/zones/{zid}", headers=admin_h).status_code == 204


@pytest.mark.parametrize("bad", [
    {"radius_m": 10}, {"radius_m": 60000}, {"name": "  "}, {"latitude": 95}, {"longitude": -200},
])
def test_invalid_zone_is_422(client, data, alice_h, bad):
    r = client.post(f"/vehicles/{data['alice_vehicles'][0]}/zones", headers=alice_h, json={**ZONE, **bad})
    assert r.status_code == 422


def test_max_zones_per_vehicle(client, data, alice_h):
    vid = data["alice_vehicles"][0]
    for i in range(20):
        assert client.post(f"/vehicles/{vid}/zones", headers=alice_h, json={**ZONE, "name": f"Z{i}"}).status_code == 201
    assert client.post(f"/vehicles/{vid}/zones", headers=alice_h, json=ZONE).status_code == 409


def test_unknown_zone_is_404(client, data, alice_h):
    assert client.delete("/zones/99999", headers=alice_h).status_code == 404


# ---------- De bout en bout : faux Traccar + /alerts ----------

@pytest.fixture
def traccar(monkeypatch):
    fake = FakeTraccar()
    monkeypatch.setattr(settings, "simulation", False)
    monkeypatch.setattr(settings, "traccar_url", "https://traccar.test")
    positions.set_traccar_client(fake.client())
    yield fake
    positions.set_traccar_client(None)


def _utc(minutes):
    return (T0 + timedelta(minutes=minutes)).astimezone(ZoneInfo("UTC")).strftime("%Y-%m-%dT%H:%M:%SZ")


def test_geofence_alerts_end_to_end(client, data, alice_h, traccar, monkeypatch):
    clock = {"now": T0}
    monkeypatch.setattr(positions, "local_now", lambda: clock["now"])
    vid = data["alice_vehicles"][0]
    traccar.add_device(10, "111111111111111")
    traccar.add_position(10, _utc(-5), 33.60, -7.59)               # loin de la zone
    client.post(f"/vehicles/{vid}/zones", headers=alice_h, json=ZONE)
    assert client.get("/alerts", headers=alice_h).json() == []      # initialisation

    traccar.add_position(10, _utc(1), 33.58, -7.59, speed_knots=20)   # dehors
    traccar.add_position(10, _utc(2), 33.574, -7.5898, speed_knots=10)  # dedans
    traccar.add_position(10, _utc(3), 33.5731, -7.5898)                 # dedans
    traccar.add_position(10, _utc(4), 33.59, -7.59, speed_knots=25)     # dehors
    clock["now"] = T0 + timedelta(minutes=5)

    alerts = client.get("/alerts", headers=alice_h).json()
    assert [(a["type"], a["zone_name"]) for a in alerts] == [("geofence_exit", "Dépôt"), ("geofence_enter", "Dépôt")]
    assert client.get(f"/vehicles/{vid}/zones", headers=alice_h).json()[0]["inside"] is False


def test_zone_deleted_with_vehicle(client, data, alice_h, admin_h):
    vid = data["alice_vehicles"][0]
    client.post(f"/vehicles/{vid}/zones", headers=alice_h, json=ZONE)
    assert client.delete(f"/vehicles/{vid}", headers=admin_h).status_code == 204
    from app.database import SessionLocal
    from sqlalchemy import select
    with SessionLocal() as db:
        assert db.scalars(select(Zone)).all() == []
