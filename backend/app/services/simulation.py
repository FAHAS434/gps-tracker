"""Positions GPS simulées autour de Casablanca.

Principe :
- Chaque véhicule a un "domicile" fixe (calculé à partir de son IMEI).
- Pour un jour donné, on génère une journée complète, un point toutes les
  2 minutes : garé la nuit au domicile, plusieurs trajets en journée,
  retour au domicile le soir.
- La génération est DÉTERMINISTE : même IMEI + même date = mêmes points.
  L'historique ne change donc pas entre deux appels, et la position
  actuelle est cohérente avec l'historique du jour.
"""

import math
import random
from dataclasses import dataclass
from datetime import date, datetime, time, timedelta, tzinfo

STEP_MINUTES = 2
POINTS_PER_DAY = 24 * 60 // STEP_MINUTES  # 720

# Zone terrestre de Casablanca (évite l'océan au nord-ouest)
LAT_MIN, LAT_MAX = 33.48, 33.585
LON_MIN, LON_MAX = -7.70, -7.48
CENTER = ((LAT_MIN + LAT_MAX) / 2, (LON_MIN + LON_MAX) / 2)

KM_PER_DEG_LAT = 111.32
ARRIVAL_KM = 0.15  # distance à partir de laquelle on considère être arrivé


@dataclass(frozen=True)
class SimPoint:
    """Point GPS (utilisé par la simulation ET par Traccar)."""

    timestamp: datetime
    latitude: float
    longitude: float
    speed_kmh: float
    course: float  # cap en degrés : 0 = nord, 90 = est
    moving: bool
    ignition: bool | None = None   # contact allumé (None = inconnu)
    power_cut: bool | None = None  # alimentation / batterie du véhicule débranchée (None = inconnu)


# Nom générique : un point GPS, quelle que soit sa source
GpsPoint = SimPoint


def _home(imei: str) -> tuple[float, float]:
    rng = random.Random(f"home:{imei}")
    return (
        rng.uniform(LAT_MIN + 0.01, LAT_MAX - 0.01),
        rng.uniform(LON_MIN + 0.01, LON_MAX - 0.01),
    )


def _move(lat: float, lon: float, heading: float, km: float) -> tuple[float, float]:
    rad = math.radians(heading)
    dlat = km * math.cos(rad) / KM_PER_DEG_LAT
    dlon = km * math.sin(rad) / (KM_PER_DEG_LAT * math.cos(math.radians(lat)))
    return lat + dlat, lon + dlon


def _heading_to(lat: float, lon: float, target: tuple[float, float]) -> float:
    dy = (target[0] - lat) * KM_PER_DEG_LAT
    dx = (target[1] - lon) * KM_PER_DEG_LAT * math.cos(math.radians(lat))
    return math.degrees(math.atan2(dx, dy)) % 360


def _distance_km(lat: float, lon: float, target: tuple[float, float]) -> float:
    dy = (target[0] - lat) * KM_PER_DEG_LAT
    dx = (target[1] - lon) * KM_PER_DEG_LAT * math.cos(math.radians(lat))
    return math.hypot(dx, dy)


def _inside(lat: float, lon: float) -> bool:
    return LAT_MIN <= lat <= LAT_MAX and LON_MIN <= lon <= LON_MAX


def generate_day(imei: str, day: date, tz: tzinfo) -> list[SimPoint]:
    """Génère les 720 points (un toutes les 2 min) d'une journée complète."""
    rng = random.Random(f"day:{imei}:{day.isoformat()}")
    home = _home(imei)

    # Horaires de la journée (en minutes depuis minuit)
    departure = rng.randint(6 * 60 + 30, 8 * 60)
    return_time = rng.randint(18 * 60 + 30, 20 * 60)

    lat, lon = home
    heading = rng.uniform(0, 360)
    state = "parked"          # parked | driving | stopped | returning | home
    remaining = 0              # minutes restantes dans l'état courant
    start = datetime.combine(day, time(0, 0), tzinfo=tz)

    points: list[SimPoint] = []
    for i in range(POINTS_PER_DAY):
        minute = i * STEP_MINUTES
        speed = 0.0

        if state == "parked" and minute >= departure:
            state, remaining = "driving", rng.randint(5, 25)
        elif state in ("driving", "stopped") and minute >= return_time:
            state = "returning"
        elif state in ("driving", "stopped") and remaining <= 0:
            if state == "driving":
                state, remaining = "stopped", rng.randint(20, 120)
            else:
                state, remaining = "driving", rng.randint(5, 25)

        if state == "driving":
            heading = (heading + rng.uniform(-30, 30)) % 360
            speed = rng.uniform(20, 60)
            new_lat, new_lon = _move(lat, lon, heading, speed * STEP_MINUTES / 60)
            if not _inside(new_lat, new_lon):
                # On fait demi-tour vers le centre de la ville
                heading = _heading_to(lat, lon, CENTER)
                new_lat, new_lon = _move(lat, lon, heading, speed * STEP_MINUTES / 60)
            lat, lon = new_lat, new_lon
        elif state == "returning":
            heading = _heading_to(lat, lon, home)
            speed = rng.uniform(30, 50)
            km = speed * STEP_MINUTES / 60
            if _distance_km(lat, lon, home) <= max(km, ARRIVAL_KM):
                lat, lon = home
                state = "home"
            else:
                lat, lon = _move(lat, lon, heading, km)

        remaining -= STEP_MINUTES
        points.append(
            SimPoint(
                timestamp=start + timedelta(minutes=minute),
                latitude=round(lat, 6),
                longitude=round(lon, 6),
                speed_kmh=round(speed, 1),
                course=round(heading, 1),
                moving=speed > 0,
                ignition=speed > 0,   # simulation : contact allumé pendant les trajets
                power_cut=False,
            )
        )
    return points


def get_history(imei: str, day: date, now: datetime) -> list[SimPoint]:
    """Points du jour demandé. Pour aujourd'hui : seulement jusqu'à maintenant."""
    return [p for p in generate_day(imei, day, now.tzinfo) if p.timestamp <= now]


def get_latest(imei: str, now: datetime) -> SimPoint:
    """Position à l'instant `now`, interpolée entre les deux points voisins."""
    points = generate_day(imei, now.date(), now.tzinfo)
    start = points[0].timestamp
    elapsed = (now - start).total_seconds() / 60
    index = min(int(elapsed // STEP_MINUTES), POINTS_PER_DAY - 1)
    current = points[index]
    if index == POINTS_PER_DAY - 1:
        return SimPoint(now, current.latitude, current.longitude, current.speed_kmh, current.course,
                        current.moving, current.ignition, current.power_cut)

    nxt = points[index + 1]
    ratio = (elapsed - index * STEP_MINUTES) / STEP_MINUTES
    return SimPoint(
        timestamp=now,
        latitude=round(current.latitude + (nxt.latitude - current.latitude) * ratio, 6),
        longitude=round(current.longitude + (nxt.longitude - current.longitude) * ratio, 6),
        speed_kmh=nxt.speed_kmh,
        course=nxt.course,
        moving=nxt.moving,
        ignition=nxt.ignition,
        power_cut=nxt.power_cut,
    )
