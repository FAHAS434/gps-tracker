"""Écran véhicule : trajets du jour, état actuel, boîtier, adresses (Nominatim simulé)."""

from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

import httpx
import pytest
from sqlalchemy import func, select

from app.config import settings
from app.database import SessionLocal
from app.models.geocode import GeocodeCache
from app.routers import vehicle_day
from app.routers.vehicle_day import gsm_bars
from app.services import geocoding, positions, simulation
from app.services.geocoding import format_address
from app.services.simulation import GpsPoint
from app.services.trips import detect_trips
from tests.fake_traccar import FakeTraccar

TZ = ZoneInfo("Africa/Casablanca")
T0 = datetime(2026, 6, 10, 8, 0, tzinfo=TZ)
DAY = "2026-11-20"


@pytest.fixture(autouse=True)
def _reset():
    vehicle_day.clear_caches()
    yield
    geocoding.set_transport(None)


@pytest.fixture
def clock(monkeypatch):
    state = {"now": datetime(2026, 11, 20, 21, 0, tzinfo=TZ)}
    monkeypatch.setattr(positions, "local_now", lambda: state["now"])
    return state


def pt(minutes, lat, speed):
    return GpsPoint(T0 + timedelta(minutes=minutes), lat, -7.6, speed, 0.0, speed > 0, speed > 0)


# ---------- Découpage en trajets ----------

def test_red_light_does_not_split_but_long_stop_does():
    lat = 33.50
    points = [pt(0, lat, 0)]
    for m in range(1, 11):                       # roule 10 min
        lat += 0.003
        points.append(pt(m, lat, 40))
    points.append(pt(11, lat, 0))                # feu rouge 1 min
    for m in range(12, 16):
        lat += 0.003
        points.append(pt(m, lat, 40))
    for m in range(16, 26):                      # arrêt 10 min -> fin du 1er trajet
        points.append(pt(m, lat, 0))
    for m in range(26, 30):                      # 2e trajet, encore en cours
        lat += 0.003
        points.append(pt(m, lat, 35))
    trips = detect_trips(points)
    assert len(trips) == 2
    first, second = trips
    assert (first.start.timestamp, first.end.timestamp) == (T0, T0 + timedelta(minutes=16))
    assert first.duration_minutes == 16 and not first.ongoing
    assert 4.5 < first.distance_km < 4.8          # 14 x 0,003° ≈ 4,7 km
    assert second.ongoing and second.max_speed_kmh == 35


def test_gps_noise_is_not_a_trip():
    points = [pt(0, 33.5, 0), pt(1, 33.5001, 5), pt(2, 33.5001, 0), pt(10, 33.5001, 0)]
    assert detect_trips(points) == []


# ---------- Routes (simulation) ----------

def test_day_trips_simulation(client, data, alice_h, clock):
    vid = data["alice_vehicles"][0]
    r = client.get(f"/vehicles/{vid}/trips?date={DAY}", headers=alice_h)
    assert r.status_code == 200, r.text
    body = r.json()
    trips, summary = body["trips"], body["summary"]
    assert len(trips) >= 2 and summary["trips"] == len(trips) and summary["stops"] == len(trips) - 1
    for t in trips:
        assert t["start"]["time"] < t["end"]["time"] and t["distance_km"] > 0 and t["duration_minutes"] > 0
        assert t["start"]["address"] is None      # géocodage désactivé dans les tests
    assert [t["start"]["time"] for t in trips] == sorted(t["start"]["time"] for t in trips)
    report = client.get(f"/vehicles/{vid}/reports/daily?month=2026-11", headers=alice_h).json()
    assert summary["distance_km"] == report["days"][19]["distance_km"]   # même chiffre que les rapports
    assert abs(sum(t["distance_km"] for t in trips) - summary["distance_km"]) < 2


def test_status_parked_at_night_and_moving(client, data, alice_h, clock):
    vid = data["alice_vehicles"][0]
    clock["now"] = datetime(2026, 11, 20, 3, 0, tzinfo=TZ)
    s = client.get(f"/vehicles/{vid}/status", headers=alice_h).json()
    assert s["moving"] is False and s["ignition"] is False
    assert s["stopped_since"] is not None and s["stopped_since"] < "2026-11-20T03:00"
    dev = s["device"]
    assert (dev["online"], dev["external_voltage"], dev["satellites"], dev["gsm_signal"]) == (True, 12.6, 8, 4)

    imei = "111111111111111"
    moving_at = next(p.timestamp for p in simulation.generate_day(imei, clock["now"].date(), TZ) if p.speed_kmh > 20)
    clock["now"] = moving_at
    vehicle_day.clear_caches()
    s = client.get(f"/vehicles/{vid}/status", headers=alice_h).json()
    assert s["moving"] is True and s["ignition"] is True and s["stopped_since"] is None
    assert s["device"]["external_voltage"] == 13.9           # alternateur en charge


def test_access_rules(client, data, alice_h, clock):
    bob = data["bob_vehicles"][0]
    assert client.get(f"/vehicles/{bob}/status", headers=alice_h).status_code == 404
    assert client.get(f"/vehicles/{bob}/trips?date={DAY}", headers=alice_h).status_code == 404
    assert client.get(f"/vehicles/{bob}/status").status_code == 401


# ---------- Boîtier (faux Traccar) ----------

def test_device_panel_from_traccar(client, data, alice_h, monkeypatch, clock):
    fake = FakeTraccar()
    monkeypatch.setattr(settings, "simulation", False)
    monkeypatch.setattr(settings, "traccar_url", "https://traccar.test")
    positions.set_traccar_client(fake.client())
    try:
        fake.add_device(10, "111111111111111")
        fake.devices[0].update({"status": "online", "lastUpdate": "2026-11-20T20:59:30.000+00:00"})
        fake.add_position(10, "2026-11-20T20:59:00Z", 33.5, -7.6, speed_knots=0, ignition=False,
                          power=12.7, battery=4.05, batteryLevel=88, sat=11, rssi=-75)
        s = client.get(f"/vehicles/{data['alice_vehicles'][0]}/status", headers=alice_h).json()
        d = s["device"]
        assert (d["online"], d["external_voltage"], d["battery_voltage"], d["battery_level"]) == (True, 12.7, 4.05, 88)
        assert (d["satellites"], d["gsm_signal"]) == (11, 3)
        assert d["last_communication"].startswith("2026-11-20T20:59:30")
        # traceur qui ne fournit rien de tout ça : valeurs nulles, pas d'erreur
        fake.positions[10][-1]["attributes"] = {}
        d = client.get(f"/vehicles/{data['alice_vehicles'][0]}/status", headers=alice_h).json()["device"]
        assert d["external_voltage"] is None and d["satellites"] is None and d["gsm_signal"] is None
    finally:
        positions.set_traccar_client(None)


@pytest.mark.parametrize("value, bars", [(None, None), ("x", None), (4, 4), (31, 5), (15, 2), (-51, 5), (-113, 0), (-90, 2)])
def test_gsm_bars(value, bars):
    assert gsm_bars(value) == bars


# ---------- Adresses : faux Nominatim ----------

class FakeNominatim:
    def __init__(self):
        self.calls = []
        self.down = False

    def handler(self, request):
        self.calls.append(request)
        if self.down:
            raise httpx.ConnectError("hors ligne", request=request)
        lat = float(request.url.params["lat"])
        if lat > 33.7:   # "en mer"
            return httpx.Response(200, json={"error": "Unable to geocode"})
        return httpx.Response(200, json={"display_name": "x", "address": {
            "road": "Boulevard Zerktouni", "suburb": "Maârif", "city": "Casablanca"}})


@pytest.fixture
def nominatim(monkeypatch):
    fake = FakeNominatim()
    monkeypatch.setattr(settings, "geocoding_enabled", True)
    monkeypatch.setattr(geocoding, "MIN_INTERVAL_SECONDS", 0)
    geocoding.set_transport(httpx.MockTransport(fake.handler))
    return fake


def test_format_address():
    assert format_address({"address": {"house_number": "12", "road": "Rue X", "neighbourhood": "Gauthier",
                                       "city": "Casablanca"}}) == "12 Rue X, Gauthier, Casablanca"
    assert format_address({"address": {}, "display_name": "A, B, C, D"}) == "A, B, C"


def test_status_address_is_cached(client, data, alice_h, clock, nominatim):
    vid = data["alice_vehicles"][0]
    clock["now"] = datetime(2026, 11, 20, 3, 0, tzinfo=TZ)
    a = client.get(f"/vehicles/{vid}/status", headers=alice_h).json()["address"]
    b = client.get(f"/vehicles/{vid}/status", headers=alice_h).json()["address"]
    assert a == b == "Boulevard Zerktouni, Maârif, Casablanca"
    assert len(nominatim.calls) == 1                                   # 2e fois : cache
    assert nominatim.calls[0].headers["User-Agent"].startswith("GPS-Tracker")
    assert nominatim.calls[0].url.params["format"] == "jsonv2"


def test_trips_addresses_budget_then_filled_by_next_calls(client, data, alice_h, clock, nominatim):
    vid = data["alice_vehicles"][0]
    url = f"/vehicles/{vid}/trips?date={DAY}"
    first = client.get(url, headers=alice_h).json()["trips"]
    places = [p for t in first for p in (t["start"], t["end"])]
    assert len(nominatim.calls) <= vehicle_day.GEOCODE_PER_REQUEST
    assert any(p["address"] for p in places)
    for _ in range(10):                                               # appels suivants : complète
        client.get(url, headers=alice_h)
    final = client.get(url, headers=alice_h).json()["trips"]
    assert all(p["address"] for t in final for p in (t["start"], t["end"]))


def test_network_failure_not_cached_and_no_address_cached(client, data, alice_h, clock, nominatim):
    nominatim.down = True
    with SessionLocal() as db:
        assert geocoding.reverse(db, 33.5, -7.6, geocoding.Budget(1)) is None
        assert db.scalar(select(func.count()).select_from(GeocodeCache)) == 0       # on réessaiera
        nominatim.down = False
        assert geocoding.reverse(db, 33.8, -7.6, geocoding.Budget(1)) is None       # "en mer"
        assert geocoding.reverse(db, 33.8, -7.6, geocoding.Budget(1)) is None
    assert len(nominatim.calls) == 2                                               # mémorisé
