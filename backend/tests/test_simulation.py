"""Tests unitaires du simulateur (sans base de données ni API)."""

import math
from datetime import date, datetime, timedelta
from zoneinfo import ZoneInfo

from app.services import simulation as sim

TZ = ZoneInfo("Africa/Casablanca")
IMEI = "359710000000001"
DAY = date(2026, 11, 20)


def _km(a, b):
    dy = (b.latitude - a.latitude) * sim.KM_PER_DEG_LAT
    dx = (b.longitude - a.longitude) * sim.KM_PER_DEG_LAT * math.cos(math.radians(a.latitude))
    return math.hypot(dx, dy)


def test_full_day_has_720_sorted_points_on_that_day():
    pts = sim.generate_day(IMEI, DAY, TZ)
    assert len(pts) == 720
    assert all(p.timestamp.date() == DAY for p in pts)
    assert all(a.timestamp < b.timestamp for a, b in zip(pts, pts[1:]))


def test_deterministic_same_imei_same_day():
    assert sim.generate_day(IMEI, DAY, TZ) == sim.generate_day(IMEI, DAY, TZ)


def test_different_vehicles_and_days_differ():
    base = sim.generate_day(IMEI, DAY, TZ)
    assert base != sim.generate_day("359710000000002", DAY, TZ)
    assert base != sim.generate_day(IMEI, DAY + timedelta(days=1), TZ)


def test_all_points_stay_in_casablanca_land_area():
    for imei in ("1", "359710000000001", "359710000000002", "ABC123", "999999999999999"):
        for d in range(10):
            for p in sim.generate_day(imei, DAY + timedelta(days=d), TZ):
                assert sim.LAT_MIN <= p.latitude <= sim.LAT_MAX
                assert sim.LON_MIN <= p.longitude <= sim.LON_MAX


def test_no_teleportation_between_points():
    # 2 min à 60 km/h max = 2 km ; on tolère un peu pour les arrondis
    for d in range(10):
        pts = sim.generate_day(IMEI, DAY + timedelta(days=d), TZ)
        assert max(_km(a, b) for a, b in zip(pts, pts[1:])) <= 2.05


def test_parked_at_home_at_night_and_returns_home():
    for d in range(10):
        pts = sim.generate_day(IMEI, DAY + timedelta(days=d), TZ)
        first, last = pts[0], pts[-1]
        assert not first.moving and not last.moving
        # nuit : même endroit à 00:00 et 23:58 -> continuité d'un jour à l'autre
        assert (first.latitude, first.longitude) == (last.latitude, last.longitude)
        # le véhicule a bien roulé dans la journée
        assert any(p.moving for p in pts)


def test_history_of_today_stops_at_now():
    now = datetime(2026, 11, 20, 10, 31, tzinfo=TZ)
    pts = sim.get_history(IMEI, DAY, now)
    assert pts and all(p.timestamp <= now for p in pts)
    assert pts[-1].timestamp == datetime(2026, 11, 20, 10, 30, tzinfo=TZ)


def test_latest_is_consistent_with_history():
    now = datetime(2026, 11, 20, 10, 31, tzinfo=TZ)
    latest = sim.get_latest(IMEI, now)
    last = sim.get_history(IMEI, DAY, now)[-1]
    assert latest.timestamp == now
    # une minute plus tard : au plus ~1 km du dernier point de l'historique
    assert _km(last, latest) <= 1.05


def test_latest_on_exact_point_equals_history_point():
    now = datetime(2026, 11, 20, 14, 0, tzinfo=TZ)
    latest = sim.get_latest(IMEI, now)
    point = sim.get_history(IMEI, DAY, now)[-1]
    assert (latest.latitude, latest.longitude) == (point.latitude, point.longitude)


def test_latest_last_minutes_of_day():
    now = datetime(2026, 11, 20, 23, 59, 30, tzinfo=TZ)
    assert sim.get_latest(IMEI, now).timestamp == now
