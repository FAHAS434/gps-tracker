"""Adresses à partir de coordonnées GPS (géocodage inverse) avec Nominatim (OpenStreetMap).

Règles de Nominatim respectées :
- au plus 1 requête par seconde (verrou + attente) ;
- User-Agent identifiable (GEOCODER_USER_AGENT) ;
- cache : chaque adresse trouvée est gardée en base (positions arrondies à ~110 m) ;
- de plus, un appel d'API ne fait qu'un nombre limité de requêtes (budget) : les
  adresses manquantes seront trouvées aux appels suivants.
"""

import logging
import threading
import time

import httpx
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.config import settings
from app.models.geocode import GeocodeCache

logger = logging.getLogger("uvicorn.error")

MIN_INTERVAL_SECONDS = 1.1
_lock = threading.Lock()
_last_call = 0.0
_transport: httpx.BaseTransport | None = None  # remplaçable dans les tests


def set_transport(transport: httpx.BaseTransport | None) -> None:
    """Pour les tests : faux serveur Nominatim."""
    global _transport, _last_call
    _transport = transport
    _last_call = 0.0


class Budget:
    """Nombre maximal de requêtes Nominatim pour un appel d'API."""

    def __init__(self, calls: int):
        self.calls = calls


def _keys(lat: float, lon: float) -> tuple[int, int]:
    return round(lat * 1000), round(lon * 1000)


def format_address(data: dict) -> str:
    """Réponse Nominatim (jsonv2) -> "Boulevard Zerktouni, Maârif, Casablanca"."""
    addr = data.get("address") or {}
    road = addr.get("road") or addr.get("pedestrian") or addr.get("highway")
    if road and addr.get("house_number"):
        road = f"{addr['house_number']} {road}"
    area = (addr.get("neighbourhood") or addr.get("suburb") or addr.get("quarter")
            or addr.get("city_district"))
    city = addr.get("city") or addr.get("town") or addr.get("village")
    parts = [p for p in (road, area, city) if p]
    unique = list(dict.fromkeys(parts))
    if unique:
        return ", ".join(unique)[:255]
    display = data.get("display_name") or ""
    return ", ".join(display.split(", ")[:3])[:255]


def _fetch(lat: float, lon: float) -> str | None:
    """Une requête Nominatim (en respectant 1 req/s). None si échec."""
    global _last_call
    with _lock:
        wait = MIN_INTERVAL_SECONDS - (time.monotonic() - _last_call)
        if wait > 0:
            time.sleep(wait)
        _last_call = time.monotonic()
        try:
            with httpx.Client(base_url=settings.geocoder_url, timeout=4.0, transport=_transport,
                              headers={"User-Agent": settings.geocoder_user_agent}) as http:
                response = http.get("/reverse", params={
                    "lat": f"{lat:.5f}", "lon": f"{lon:.5f}", "format": "jsonv2",
                    "zoom": 17, "addressdetails": 1, "accept-language": "fr"})
        except httpx.HTTPError as exc:
            logger.info("Géocodage indisponible : %s", exc.__class__.__name__)
            return None
    if response.status_code != 200:
        return None
    data = response.json()
    if "error" in data:
        return ""  # aucune adresse ici (en mer...) : on le mémorise aussi
    return format_address(data)


def reverse(db: Session, lat: float | None, lon: float | None, budget: Budget) -> str | None:
    """Adresse de la position (cache, puis Nominatim si le budget le permet)."""
    if lat is None or lon is None or not settings.geocoding_enabled:
        return None
    lat_key, lon_key = _keys(lat, lon)
    cached = db.scalar(select(GeocodeCache).where(GeocodeCache.lat_key == lat_key,
                                                  GeocodeCache.lon_key == lon_key))
    if cached is not None:
        return cached.address or None
    if budget.calls <= 0:
        return None
    budget.calls -= 1
    address = _fetch(lat, lon)
    if address is None:
        return None  # échec réseau : pas mis en cache, on réessaiera
    db.add(GeocodeCache(lat_key=lat_key, lon_key=lon_key, address=address))
    try:
        db.commit()
    except IntegrityError:  # trouvée en même temps par une autre requête
        db.rollback()
    return address or None
