"""Écoute à distance, vitesse de la journée, bilan kilométrage, consommation estimée."""

from datetime import date, datetime
from zoneinfo import ZoneInfo

import pytest
from sqlalchemy import select

from app.config import settings
from app.database import SessionLocal
from app.models.listen import ListenCommand
from app.models.user import User
from app.models.vehicle import Vehicle
from app.routers.stats import overspeeds, period_bounds, speed_points
from app.services import positions
from app.services.simulation import GpsPoint
from tests.fake_traccar import FakeTraccar

TZ = ZoneInfo("Africa/Casablanca")
ALICE_IMEI = "111111111111111"


@pytest.fixture
def clock(monkeypatch):
    state = {"now": datetime(2026, 11, 20, 18, 0, tzinfo=TZ)}  # vendredi 20/11, 18 h
    monkeypatch.setattr(positions, "local_now", lambda: state["now"])
    return state


def set_vehicle(vid, **fields):
    with SessionLocal() as db:
        v = db.get(Vehicle, vid)
        for k, val in fields.items():
            setattr(v, k, val)
        db.commit()


def set_phone(email, phone):
    with SessionLocal() as db:
        u = db.scalar(select(User).where(User.email == email))
        u.phone = phone
        db.commit()


# ---------------------------------------------------------------- écoute

def test_listen_hidden_when_device_does_not_support_it(client, data, alice_h):
    vid = data["alice_vehicles"][0]
    info = client.get(f"/vehicles/{vid}/listen", headers=alice_h).json()
    assert info["supported"] is False and info["allowed"] is False
    r = client.post(f"/vehicles/{vid}/listen", json={"consent": True}, headers=alice_h)
    assert r.status_code == 409


def test_listen_requires_consent_first_time_then_logs(client, data, alice_h):
    vid = data["alice_vehicles"][0]
    set_vehicle(vid, supports_listen=True)
    set_phone("alice@test.com", "+212 6 12 34 56 78")
    info = client.get(f"/vehicles/{vid}/listen", headers=alice_h).json()
    assert info["allowed"] is True and info["consent_given"] is False
    assert "09-08" in info["consent_text"] and info["phone"] == "+212 6 12 34 56 78"

    # Sans case cochée : refusé, rien n'est journalisé
    r = client.post(f"/vehicles/{vid}/listen", json={}, headers=alice_h)
    assert r.status_code == 428
    # Case cochée : accepté (simulation)
    r = client.post(f"/vehicles/{vid}/listen", json={"consent": True}, headers=alice_h)
    assert r.status_code == 200, r.text
    assert (r.json()["status"], r.json()["phone"]) == ("simulated", "+212 6 12 34 56 78")
    # 2e fois : le consentement est mémorisé
    r = client.post(f"/vehicles/{vid}/listen", json={}, headers=alice_h)
    assert r.status_code == 200
    info = client.get(f"/vehicles/{vid}/listen", headers=alice_h).json()
    assert info["consent_given"] is True and len(info["commands"]) == 2
    with SessionLocal() as db:
        assert len(list(db.scalars(select(ListenCommand)))) == 2


def test_listen_asks_phone_and_saves_it(client, data, alice_h):
    vid = data["alice_vehicles"][0]
    set_vehicle(vid, supports_listen=True)
    r = client.post(f"/vehicles/{vid}/listen", json={"consent": True}, headers=alice_h)
    assert r.status_code == 422 and "numéro" in r.json()["detail"]
    r = client.post(f"/vehicles/{vid}/listen", json={"phone": "0612345678"}, headers=alice_h)
    assert r.status_code == 200 and r.json()["phone"] == "0612345678"
    assert client.get("/auth/me", headers=alice_h).json()["phone"] == "0612345678"
    r = client.post(f"/vehicles/{vid}/listen", json={"phone": "abc"}, headers=alice_h)
    assert r.status_code == 422


def test_listen_only_for_owner(client, data, admin_h, bob_h):
    vid = data["alice_vehicles"][0]
    set_vehicle(vid, supports_listen=True)
    # L'admin voit le véhicule mais ne peut pas écouter
    info = client.get(f"/vehicles/{vid}/listen", headers=admin_h).json()
    assert info["supported"] is True and info["allowed"] is False and info["commands"] == []
    assert client.post(f"/vehicles/{vid}/listen", json={"consent": True}, headers=admin_h).status_code == 403
    # Un autre client ne voit même pas le véhicule
    assert client.post(f"/vehicles/{vid}/listen", json={"consent": True}, headers=bob_h).status_code == 404


def test_admin_sets_supports_listen(client, data, admin_h):
    vid = data["alice_vehicles"][0]
    r = client.patch(f"/vehicles/{vid}", json={"supports_listen": True}, headers=admin_h)
    assert r.status_code == 200 and r.json()["supports_listen"] is True
    r = client.post("/vehicles", json={"name": "N", "plate": "N-1", "imei": "999", "user_id": data["alice"]},
                    headers=admin_h)
    assert r.json()["supports_listen"] is False


@pytest.fixture
def traccar(monkeypatch):
    fake = FakeTraccar()
    monkeypatch.setattr(settings, "simulation", False)
    monkeypatch.setattr(settings, "traccar_url", "https://traccar.test")
    positions.set_traccar_client(fake.client())
    yield fake
    positions.set_traccar_client(None)


def test_listen_sends_monitor_command_to_traccar(client, data, alice_h, traccar):
    traccar.add_device(10, ALICE_IMEI)
    vid = data["alice_vehicles"][0]
    set_vehicle(vid, supports_listen=True)
    set_phone("alice@test.com", "+212 6 12 34 56 78")
    r = client.post(f"/vehicles/{vid}/listen", json={"consent": True}, headers=alice_h)
    assert r.status_code == 200 and r.json()["status"] == "sent"
    assert traccar.commands == [{"deviceId": 10, "type": "custom",
                                 "attributes": {"data": "MONITOR,+212612345678#"}}]
    traccar.command_status = 500
    r = client.post(f"/vehicles/{vid}/listen", json={}, headers=alice_h)
    assert r.status_code == 502
    statuses = [c["status"] for c in client.get(f"/vehicles/{vid}/listen", headers=alice_h).json()["commands"]]
    assert statuses == ["failed", "sent"]


# ---------------------------------------------------------------- vitesse

def pt(hh, mm, speed, ss=0):
    return GpsPoint(timestamp=datetime(2026, 11, 20, hh, mm, ss, tzinfo=TZ), latitude=33.5,
                    longitude=-7.6, speed_kmh=speed, course=0.0, moving=speed > 0)


def test_speed_points_keep_peaks_and_overspeeds():
    points = [pt(8, 0, 30), pt(8, 0, 95, 30), pt(8, 1, 40), pt(8, 2, 50), pt(8, 3, 85), pt(8, 5, 70), pt(8, 6, 90)]
    chart = speed_points(points)
    assert [(p.time.minute, p.speed_kmh) for p in chart] == [(0, 95), (3, 85), (5, 70), (6, 90)]
    eps = overspeeds(points, 80)
    assert [(e.start.minute, e.end.minute, e.max_speed_kmh) for e in eps] == [(0, 0, 95), (3, 3, 85), (6, 6, 90)]
    assert all(e.duration_minutes >= 1 for e in eps)
    assert overspeeds(points, None) == []


def test_speed_route(client, data, alice_h, clock):
    vid = data["alice_vehicles"][0]
    set_vehicle(vid, speed_limit_kmh=40)
    r = client.get(f"/vehicles/{vid}/speed?date=2026-11-20", headers=alice_h)
    assert r.status_code == 200, r.text
    body = r.json()
    assert body["speed_limit_kmh"] == 40 and 0 < len(body["points"]) <= 720
    assert body["max_speed_kmh"] == max(p["speed_kmh"] for p in body["points"])
    assert body["overspeeds"] and all(o["max_speed_kmh"] > 40 for o in body["overspeeds"])
    assert client.get(f"/vehicles/{vid}/speed?date=2026-11-21", headers=alice_h).status_code == 422


# ---------------------------------------------------------------- bilan + consommation

def test_period_bounds_same_length():
    b = {name: rest for name, *rest in period_bounds(date(2026, 3, 31))}  # mardi 31 mars
    assert b["day"] == [date(2026, 3, 31)] * 2 + [date(2026, 3, 30)] * 2
    assert b["week"] == [date(2026, 3, 30), date(2026, 3, 31), date(2026, 3, 23), date(2026, 3, 24)]
    # Mois dernier plus court (février) : jusqu'au 28
    assert b["month"] == [date(2026, 3, 1), date(2026, 3, 31), date(2026, 2, 1), date(2026, 2, 28)]


def test_mileage_and_fuel(client, data, alice_h, clock):
    vid = data["alice_vehicles"][0]
    r = client.get(f"/vehicles/{vid}/mileage", headers=alice_h)
    assert r.status_code == 200, r.text
    periods = {p["period"]: p for p in r.json()["periods"]}
    assert set(periods) == {"day", "week", "month"}
    assert periods["day"]["fuel_liters"] is None and periods["day"]["fuel_cost_dh"] is None
    assert periods["month"]["distance_km"] >= periods["week"]["distance_km"] >= periods["day"]["distance_km"] > 0
    day = periods["day"]
    assert day["change_km"] == round(day["distance_km"] - day["previous_km"], 1)

    # Réglage de la consommation par le propriétaire
    r = client.put(f"/vehicles/{vid}/fuel", json={"fuel_consumption_l100": 8, "fuel_price_dh": 13.5}, headers=alice_h)
    assert r.status_code == 200 and r.json()["fuel_price_dh"] == 13.5
    periods = {p["period"]: p for p in client.get(f"/vehicles/{vid}/mileage", headers=alice_h).json()["periods"]}
    km = periods["day"]["distance_km"]
    assert periods["day"]["fuel_liters"] == round(km * 0.08, 1)
    assert periods["day"]["fuel_cost_dh"] == round(km * 0.08 * 13.5, 2)

    report = client.get(f"/vehicles/{vid}/reports/daily?month=2026-11", headers=alice_h).json()
    assert report["days"][0]["fuel_liters"] == round(report["days"][0]["distance_km"] * 0.08, 1)
    assert report["total_fuel_cost_dh"] == round(report["total_km"] * 0.08 * 13.5, 2)
    monthly = client.get(f"/vehicles/{vid}/reports/monthly?year=2026", headers=alice_h).json()
    assert monthly["months"][-1]["fuel_cost_dh"] is not None

    # Valeurs invalides / effacement
    assert client.put(f"/vehicles/{vid}/fuel", json={"fuel_consumption_l100": 0}, headers=alice_h).status_code == 422
    r = client.put(f"/vehicles/{vid}/fuel", json={}, headers=alice_h)
    assert r.json()["fuel_consumption_l100"] is None


def test_fuel_other_client_404(client, data, bob_h):
    vid = data["alice_vehicles"][0]
    assert client.put(f"/vehicles/{vid}/fuel", json={"fuel_consumption_l100": 8}, headers=bob_h).status_code == 404
    assert client.get(f"/vehicles/{vid}/mileage", headers=bob_h).status_code == 404
