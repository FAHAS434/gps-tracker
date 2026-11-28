"""Rapports de kilométrage (jour / mois) et export PDF."""

import io
from datetime import date, datetime, timedelta
from zoneinfo import ZoneInfo

import pytest
from pypdf import PdfReader

from app.config import settings
from app.services import positions
from app.services.reports import stats_from_points
from app.services.simulation import GpsPoint
from tests.fake_traccar import FakeTraccar

TZ = ZoneInfo("Africa/Casablanca")


@pytest.fixture
def clock(monkeypatch):
    state = {"now": datetime(2026, 11, 20, 21, 0, tzinfo=TZ)}
    monkeypatch.setattr(positions, "local_now", lambda: state["now"])
    return state


def pt(minute, lat, lon, speed):
    return GpsPoint(datetime(2026, 6, 1, 8, 0, tzinfo=TZ) + timedelta(minutes=minute), lat, lon, speed, 0.0, speed > 0)


# ---------- Calcul ----------

def test_stats_ignore_gps_noise_when_parked():
    points = [pt(0, 33.5000, -7.6, 0), pt(2, 33.5001, -7.6, 0), pt(4, 33.5000, -7.6, 0)]  # ~11 m de bruit
    s = stats_from_points(date(2026, 6, 1), points)
    assert (s.distance_km, s.driving_minutes, s.max_speed_kmh) == (0.0, 0, 0.0)


def test_stats_distance_time_and_max_speed():
    # 2 segments de 0,01° de latitude (~1,11 km chacun) en roulant, puis arrêt
    points = [pt(0, 33.50, -7.6, 40), pt(2, 33.51, -7.6, 55), pt(4, 33.52, -7.6, 0), pt(6, 33.52, -7.6, 0)]
    s = stats_from_points(date(2026, 6, 1), points)
    assert s.distance_km == 2.2
    assert s.driving_minutes == 4
    assert s.max_speed_kmh == 55


# ---------- Routes (simulation) ----------

def test_daily_report_current_month_stops_today(client, data, alice_h, clock):
    vid = data["alice_vehicles"][0]
    r = client.get(f"/vehicles/{vid}/reports/daily?month=2026-11", headers=alice_h)
    assert r.status_code == 200, r.text
    body = r.json()
    assert body["month"] == "2026-11" and body["simulated"] is True
    assert [d["date"] for d in body["days"]][0] == "2026-11-01"
    assert body["days"][-1]["date"] == "2026-11-20"          # pas de jours futurs
    assert len(body["days"]) == 20
    km = [d["distance_km"] for d in body["days"]]
    assert all(40 < k < 250 for k in km)                       # journées simulées réalistes
    assert body["total_km"] == pytest.approx(sum(km), abs=0.1)
    assert body["total_driving_minutes"] == sum(d["driving_minutes"] for d in body["days"])


def test_past_month_has_all_days_and_is_stable(client, data, alice_h, clock):
    vid = data["alice_vehicles"][0]
    a = client.get(f"/vehicles/{vid}/reports/daily?month=2026-02", headers=alice_h).json()
    b = client.get(f"/vehicles/{vid}/reports/daily?month=2026-02", headers=alice_h).json()
    assert len(a["days"]) == 28 and a == b


def test_monthly_report_sums_days(client, data, alice_h, clock):
    vid = data["alice_vehicles"][0]
    year = client.get(f"/vehicles/{vid}/reports/monthly?year=2026", headers=alice_h).json()
    assert [m["month"] for m in year["months"]] == [f"2026-{m:02d}" for m in range(1, 12)]  # jusqu'à novembre
    nov = client.get(f"/vehicles/{vid}/reports/daily?month=2026-11", headers=alice_h).json()
    assert year["months"][-1]["distance_km"] == pytest.approx(nov["total_km"], abs=0.1)
    assert year["total_km"] == pytest.approx(sum(m["distance_km"] for m in year["months"]), abs=0.1)
    assert client.get(f"/vehicles/{vid}/reports/monthly?year=2025", headers=alice_h).json()["months"][-1]["month"] == "2025-12"


@pytest.mark.parametrize("month", ["2026-13", "2026-1", "nov", "2026-12", "2027-01"])
def test_invalid_or_future_month_is_422(client, data, alice_h, clock, month):
    assert client.get(f"/vehicles/{data['alice_vehicles'][0]}/reports/daily?month={month}",
                      headers=alice_h).status_code == 422


def test_reports_access_rules(client, data, alice_h, admin_h, clock):
    bob_vid = data["bob_vehicles"][0]
    assert client.get(f"/vehicles/{bob_vid}/reports/daily?month=2026-11", headers=alice_h).status_code == 404
    assert client.get(f"/vehicles/{bob_vid}/reports/monthly?year=2026", headers=alice_h).status_code == 404
    assert client.get(f"/vehicles/{bob_vid}/reports/daily.pdf?month=2026-11", headers=alice_h).status_code == 404
    assert client.get(f"/vehicles/{bob_vid}/reports/daily?month=2026-11").status_code == 401
    assert client.get(f"/vehicles/{bob_vid}/reports/daily?month=2026-11", headers=admin_h).status_code == 200
    assert client.get(f"/vehicles/{bob_vid}/reports/monthly?year=2027", headers=admin_h).status_code == 422


# ---------- PDF ----------

def test_pdf_export(client, data, admin_h, clock):
    vid = data["alice_vehicles"][0]
    r = client.get(f"/vehicles/{vid}/reports/daily.pdf?month=2026-11", headers=admin_h)
    assert r.status_code == 200
    assert r.headers["content-type"] == "application/pdf"
    assert 'filename="kilometrage-A-1-2026-11.pdf"' in r.headers["content-disposition"]
    assert r.content.startswith(b"%PDF")
    text = "\n".join(page.extract_text() for page in PdfReader(io.BytesIO(r.content)).pages)
    report = client.get(f"/vehicles/{vid}/reports/daily?month=2026-11", headers=admin_h).json()
    assert "Rapport de kilométrage" in text
    assert "Alice 1 - A-1" in text and "Novembre 2026" in text
    assert "ven. 20/11/2026" in text and "21/11/2026" not in text
    assert f"{report['total_km']:.1f}".replace(".", ",") in text     # total identique au JSON
    assert "Données simulées" in text


def test_pdf_survives_non_latin_vehicle_name(client, data, admin_h, clock):
    vid = data["alice_vehicles"][0]
    client.patch(f"/vehicles/{vid}", headers=admin_h, json={"name": "شاحنة 1"})
    r = client.get(f"/vehicles/{vid}/reports/daily.pdf?month=2026-11", headers=admin_h)
    assert r.status_code == 200 and r.content.startswith(b"%PDF")


# ---------- Mode réel : rapport summary de Traccar ----------

def test_traccar_summary_report(client, data, alice_h, monkeypatch, clock):
    fake = FakeTraccar()
    monkeypatch.setattr(settings, "simulation", False)
    monkeypatch.setattr(settings, "traccar_url", "https://traccar.test")
    positions.set_traccar_client(fake.client())
    try:
        fake.add_device(10, "111111111111111")
        fake.summary_rows = [
            {"deviceId": 10, "startTime": "2026-11-02T23:00:00.000+00:00", "distance": 12345.0,
             "maxSpeed": 40.0, "engineHours": 5400000},    # 3 nov. à Casablanca (UTC+0 en novembre)
            {"deviceId": 10, "startTime": "2026-11-05T00:00:00Z", "distance": 80000.0,
             "maxSpeed": 54.0, "engineHours": 7200000},
        ]
        r = client.get(f"/vehicles/{data['alice_vehicles'][0]}/reports/daily?month=2026-11", headers=alice_h)
        assert r.status_code == 200, r.text
        days = {d["date"]: d for d in r.json()["days"]}
        assert len(days) == 20
        assert days["2026-11-02"]["distance_km"] == 12.3
        assert days["2026-11-02"]["driving_minutes"] == 90
        assert days["2026-11-05"]["distance_km"] == 80.0 and days["2026-11-05"]["max_speed_kmh"] == 100.0
        assert days["2026-11-04"]["distance_km"] == 0.0
        assert r.json()["total_km"] == 92.3 and r.json()["simulated"] is False
        req = fake.summary_requests[-1]
        assert req["daily"] == "true" and req["deviceId"] == "10"
        assert req["from"] == "2026-11-01T00:00:00Z" and req["to"] == "2026-11-20T21:00:00Z"
    finally:
        positions.set_traccar_client(None)
