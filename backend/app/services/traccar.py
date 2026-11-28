"""Client de l'API REST de Traccar (https://www.traccar.org/api-reference/).

- Un véhicule est relié à un appareil Traccar par son IMEI (= uniqueId dans Traccar).
- Traccar donne la vitesse en NŒUDS : convertie ici en km/h.
"""

import time
from datetime import datetime, timezone
from typing import Any

import httpx

from app.services.simulation import GpsPoint

KNOTS_TO_KMH = 1.852
MOVING_MIN_KMH = 3.0          # sans attribut "motion" : en mouvement au-dessus de 3 km/h
POWER_CUT_MAX_VOLTS = 1.0     # tension externe sous 1 V = alimentation débranchée
DEVICE_CACHE_SECONDS = 300    # l'id Traccar d'un IMEI est gardé 5 min en mémoire


class TraccarError(Exception):
    """Erreur générique Traccar (serveur injoignable, identifiants refusés...)."""


class TraccarDeviceNotFound(TraccarError):
    pass


def to_utc_iso(value: datetime) -> str:
    """Format de date attendu par Traccar : 2026-11-28T10:00:00Z (UTC)."""
    return value.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def parse_position(data: dict[str, Any], tz) -> GpsPoint:
    """Convertit une position Traccar (JSON) en GpsPoint."""
    attrs = data.get("attributes") or {}
    raw_time = data.get("fixTime") or data.get("deviceTime") or data.get("serverTime")
    timestamp = datetime.fromisoformat(raw_time.replace("Z", "+00:00")).astimezone(tz)
    speed_kmh = round(float(data.get("speed") or 0.0) * KNOTS_TO_KMH, 1)

    moving = bool(attrs["motion"]) if "motion" in attrs else speed_kmh > MOVING_MIN_KMH
    ignition = bool(attrs["ignition"]) if "ignition" in attrs else None

    # Batterie / alimentation du véhicule débranchée :
    # alarme "powerCut" de Traccar, ou tension externe ("power") proche de 0 V.
    power_cut: bool | None = None
    if attrs.get("alarm") == "powerCut":
        power_cut = True
    elif attrs.get("power") is not None:
        power_cut = float(attrs["power"]) < POWER_CUT_MAX_VOLTS

    return GpsPoint(
        timestamp=timestamp,
        latitude=float(data["latitude"]),
        longitude=float(data["longitude"]),
        speed_kmh=speed_kmh,
        course=float(data.get("course") or 0.0),
        moving=moving,
        ignition=ignition,
        power_cut=power_cut,
    )


class TraccarClient:
    def __init__(
        self,
        base_url: str,
        *,
        token: str = "",
        user: str = "",
        password: str = "",
        timeout: float = 10.0,
        transport: httpx.BaseTransport | None = None,
    ) -> None:
        headers = {"Accept": "application/json"}
        auth = None
        if token:
            headers["Authorization"] = f"Bearer {token}"
        elif user:
            auth = httpx.BasicAuth(user, password)
        self._http = httpx.Client(
            base_url=base_url.rstrip("/") + "/api",
            headers=headers,
            auth=auth,
            timeout=timeout,
            transport=transport,
        )
        self._device_cache: dict[str, tuple[int, float]] = {}

    def _request(self, method: str, path: str, **kwargs) -> Any:
        try:
            response = self._http.request(method, path, **kwargs)
        except httpx.HTTPError as exc:
            raise TraccarError(f"Serveur Traccar injoignable ({exc.__class__.__name__})") from exc
        if response.status_code in (401, 403):
            raise TraccarError("Identifiants Traccar refusés (TRACCAR_TOKEN ou TRACCAR_USER/PASSWORD)")
        if response.status_code >= 400:
            raise TraccarError(f"Erreur Traccar (HTTP {response.status_code})")
        if response.status_code == 204 or not response.content:
            return None
        return response.json()

    def device_id(self, imei: str) -> int:
        """Id Traccar de l'appareil dont l'identifiant (uniqueId) est l'IMEI."""
        cached = self._device_cache.get(imei)
        if cached and cached[1] > time.monotonic():
            return cached[0]
        devices = self._request("GET", "/devices", params={"uniqueId": imei}) or []
        match = next((d for d in devices if str(d.get("uniqueId")) == imei), None)
        if match is None:
            raise TraccarDeviceNotFound(f"Aucun appareil Traccar avec l'identifiant (IMEI) {imei}")
        self._device_cache[imei] = (int(match["id"]), time.monotonic() + DEVICE_CACHE_SECONDS)
        return int(match["id"])

    def latest_raw(self, imei: str) -> dict | None:
        """Dernière position (JSON Traccar brut, avec tous ses attributs) ou None."""
        positions = self._request("GET", "/positions", params={"deviceId": self.device_id(imei)}) or []
        return positions[-1] if positions else None

    def latest(self, imei: str, tz) -> GpsPoint | None:
        """Dernière position connue, ou None si le traceur n'a encore rien envoyé."""
        raw = self.latest_raw(imei)
        return parse_position(raw, tz) if raw else None

    def device(self, imei: str) -> dict:
        """Fiche de l'appareil Traccar (status online/offline, lastUpdate...)."""
        devices = self._request("GET", "/devices", params={"uniqueId": imei}) or []
        match = next((d for d in devices if str(d.get("uniqueId")) == imei), None)
        if match is None:
            raise TraccarDeviceNotFound(f"Aucun appareil Traccar avec l'identifiant (IMEI) {imei}")
        return match

    def history(self, imei: str, start: datetime, end: datetime, tz) -> list[GpsPoint]:
        """Positions entre start et end, triées par date."""
        positions = self._request(
            "GET",
            "/positions",
            params={"deviceId": self.device_id(imei), "from": to_utc_iso(start), "to": to_utc_iso(end)},
        ) or []
        points = [parse_position(p, tz) for p in positions]
        return sorted(points, key=lambda p: p.timestamp)

    def summary(self, imei: str, start: datetime, end: datetime, daily: bool = True) -> list[dict]:
        """Rapport "summary" de Traccar (distance en mètres, vitesse max en nœuds,
        engineHours en millisecondes) ; daily=True : une ligne par jour."""
        return self._request(
            "GET",
            "/reports/summary",
            params={"deviceId": self.device_id(imei), "from": to_utc_iso(start), "to": to_utc_iso(end),
                    "daily": str(daily).lower()},
        ) or []

    def send_command(self, imei: str, command_type: str, attributes: dict | None = None) -> Any:
        """Envoie une commande au traceur (ex. engineStop / engineResume, ou "custom"
        avec attributes={"data": "MONITOR,+2126...#"})."""
        body: dict[str, Any] = {"deviceId": self.device_id(imei), "type": command_type}
        if attributes:
            body["attributes"] = attributes
        return self._request("POST", "/commands/send", json=body)
