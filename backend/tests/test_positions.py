"""Tests des routes /vehicles/{id}/position et /vehicles/{id}/history."""

from datetime import date, timedelta

from app.config import settings
from app.services.positions import local_now

PAST = "2026-11-20"


# ---------- Sans token ----------

def test_position_and_history_require_token(client, data):
    vid = data["alice_vehicles"][0]
    assert client.get(f"/vehicles/{vid}/position").status_code == 401
    assert client.get(f"/vehicles/{vid}/history?date={PAST}").status_code == 401


# ---------- Isolation entre clients ----------

def test_client_cannot_see_position_of_other_client_vehicle(client, data, alice_h):
    bob_vid = data["bob_vehicles"][0]
    assert client.get(f"/vehicles/{bob_vid}/position", headers=alice_h).status_code == 404
    assert client.get(f"/vehicles/{bob_vid}/history?date={PAST}", headers=alice_h).status_code == 404


def test_client_sees_own_position(client, data, alice_h):
    vid = data["alice_vehicles"][0]
    r = client.get(f"/vehicles/{vid}/position", headers=alice_h)
    assert r.status_code == 200
    body = r.json()
    assert body["vehicle_id"] == vid
    assert body["simulated"] is True
    assert 33.48 <= body["latitude"] <= 33.585
    assert -7.70 <= body["longitude"] <= -7.48
    assert set(body) >= {"timestamp", "speed_kmh", "course", "moving"}


def test_admin_sees_any_position(client, data, admin_h):
    for vid in data["alice_vehicles"] + data["bob_vehicles"]:
        assert client.get(f"/vehicles/{vid}/position", headers=admin_h).status_code == 200


# ---------- Historique ----------

def test_history_past_day_is_full_and_stable(client, data, alice_h):
    vid = data["alice_vehicles"][0]
    r1 = client.get(f"/vehicles/{vid}/history?date={PAST}", headers=alice_h)
    r2 = client.get(f"/vehicles/{vid}/history?date={PAST}", headers=alice_h)
    assert r1.status_code == 200
    body = r1.json()
    assert body["date"] == PAST
    assert body["count"] == len(body["positions"]) == 720
    assert all(p["timestamp"].startswith(PAST) for p in body["positions"])
    assert r1.json() == r2.json()  # même résultat à chaque appel


def test_history_today_stops_at_now(client, data, alice_h):
    vid = data["alice_vehicles"][0]
    today = local_now().date().isoformat()
    body = client.get(f"/vehicles/{vid}/history?date={today}", headers=alice_h).json()
    assert 1 <= body["count"] <= 720
    assert body["positions"][-1]["timestamp"] <= local_now().isoformat()


def test_history_future_date_is_422(client, data, alice_h):
    vid = data["alice_vehicles"][0]
    tomorrow = (local_now().date() + timedelta(days=1)).isoformat()
    assert client.get(f"/vehicles/{vid}/history?date={tomorrow}", headers=alice_h).status_code == 422


def test_history_bad_or_missing_date_is_422(client, data, alice_h):
    vid = data["alice_vehicles"][0]
    for q in ("?date=20-11-2026", "?date=2026-13-01", "?date=abc", ""):
        assert client.get(f"/vehicles/{vid}/history{q}", headers=alice_h).status_code == 422


def test_unknown_vehicle_is_404(client, data, admin_h):
    assert client.get("/vehicles/99999/position", headers=admin_h).status_code == 404
    assert client.get(f"/vehicles/99999/history?date={PAST}", headers=admin_h).status_code == 404


# ---------- SIMULATION=false ----------

def test_simulation_disabled_returns_503(client, data, alice_h, monkeypatch):
    monkeypatch.setattr(settings, "simulation", False)
    vid = data["alice_vehicles"][0]
    r = client.get(f"/vehicles/{vid}/position", headers=alice_h)
    assert r.status_code == 503
    assert client.get(f"/vehicles/{vid}/history?date={PAST}", headers=alice_h).status_code == 503
    # un client ne doit pas apprendre l'existence d'un véhicule d'un autre, même en 503
    assert client.get(f"/vehicles/{data['bob_vehicles'][0]}/position", headers=alice_h).status_code == 404
