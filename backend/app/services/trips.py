"""Découpage d'une journée en trajets.

- Un trajet commence quand le véhicule se met à rouler.
- Il se termine quand le véhicule reste arrêté au moins MIN_STOP_MINUTES (3 min) :
  un feu rouge ou un bouchon ne coupe pas le trajet.
- Les "trajets" de moins de 200 m sont ignorés (bruit GPS, manœuvre sur un parking).
"""

from dataclasses import dataclass
from datetime import timedelta

from app.services.geo import distance_m
from app.services.simulation import GpsPoint

MIN_STOP = timedelta(minutes=3)
MIN_TRIP_KM = 0.2


@dataclass
class Trip:
    start: GpsPoint
    end: GpsPoint
    distance_km: float
    duration_minutes: int
    max_speed_kmh: float
    ongoing: bool          # le véhicule roule encore (trajet en cours)


def _make_trip(points: list[GpsPoint], ongoing: bool) -> Trip:
    meters = sum(distance_m(a.latitude, a.longitude, b.latitude, b.longitude) for a, b in zip(points, points[1:]))
    return Trip(
        start=points[0],
        end=points[-1],
        distance_km=round(meters / 1000, 1),
        duration_minutes=round((points[-1].timestamp - points[0].timestamp).total_seconds() / 60),
        max_speed_kmh=round(max(p.speed_kmh for p in points), 1),
        ongoing=ongoing,
    )


def detect_trips(points: list[GpsPoint]) -> list[Trip]:
    trips: list[Trip] = []
    start = None          # indice du départ (dernier point à l'arrêt avant de rouler)
    last_moving = None    # indice du dernier point en mouvement
    for i, p in enumerate(points):
        if p.moving:
            if start is None:
                start = max(i - 1, 0)
            last_moving = i
        elif start is not None and p.timestamp - points[last_moving].timestamp >= MIN_STOP:
            trips.append(_make_trip(points[start:last_moving + 2], ongoing=False))
            start = None
    if start is not None:
        end = min(last_moving + 1, len(points) - 1)
        still_moving = points[-1].moving or end == len(points) - 1 and points[end].moving
        trips.append(_make_trip(points[start:end + 1], ongoing=bool(still_moving)))
    return [t for t in trips if t.distance_km >= MIN_TRIP_KM]
