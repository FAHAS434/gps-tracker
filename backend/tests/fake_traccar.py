"""Faux serveur Traccar (API REST) pour les tests, via httpx.MockTransport."""

from datetime import datetime

import httpx

from app.services.traccar import TraccarClient


class FakeTraccar:
    TOKEN = "jeton-traccar-test"

    def __init__(self):
        self.devices = []         # [{"id": 10, "uniqueId": "...", "name": "..."}]
        self.positions = {}       # deviceId -> [position JSON, ...] triées par date
        self.requests = []        # requêtes reçues (pour les vérifications)
        self.commands = []        # commandes reçues (POST /api/commands/send)
        self.down = False         # simule un serveur injoignable
        self.command_status = 200
        self.summary_rows = []    # réponse de /api/reports/summary
        self.summary_requests = []

    # ---------- données ----------
    def add_device(self, device_id, imei, name="Traceur"):
        self.devices.append({"id": device_id, "uniqueId": imei, "name": name, "status": "online"})
        self.positions.setdefault(device_id, [])

    def add_position(self, device_id, fix_time, lat, lon, speed_knots=0.0, course=0.0, **attributes):
        self.positions[device_id].append({
            "id": len(self.requests) + sum(len(v) for v in self.positions.values()) + 1,
            "deviceId": device_id,
            "fixTime": fix_time,
            "deviceTime": fix_time,
            "serverTime": fix_time,
            "latitude": lat,
            "longitude": lon,
            "speed": speed_knots,
            "course": course,
            "valid": True,
            "attributes": attributes,
        })

    # ---------- serveur ----------
    def handler(self, request: httpx.Request) -> httpx.Response:
        self.requests.append(request)
        if self.down:
            raise httpx.ConnectError("connexion refusée", request=request)
        if request.headers.get("Authorization") != f"Bearer {self.TOKEN}":
            return httpx.Response(401, text="Unauthorized")

        path, params = request.url.path, request.url.params
        if request.method == "GET" and path == "/api/devices":
            unique_id = params.get("uniqueId")
            return httpx.Response(200, json=[d for d in self.devices if d["uniqueId"] == unique_id])

        if request.method == "GET" and path == "/api/positions":
            device_id = int(params["deviceId"])
            items = self.positions.get(device_id, [])
            if "from" in params:
                start = _parse(params["from"])
                end = _parse(params["to"])
                return httpx.Response(200, json=[p for p in items if start <= _parse(p["fixTime"]) <= end])
            return httpx.Response(200, json=items[-1:])  # sans from/to : dernière position

        if request.method == "GET" and path == "/api/reports/summary":
            self.summary_requests.append(dict(params))
            return httpx.Response(200, json=self.summary_rows)

        if request.method == "POST" and path == "/api/commands/send":
            import json
            self.commands.append(json.loads(request.content))
            if self.command_status >= 400:
                return httpx.Response(self.command_status, text="erreur")
            return httpx.Response(200, json={"id": 1})

        return httpx.Response(404)

    def client(self, token=TOKEN):
        return TraccarClient("https://traccar.test", token=token, transport=httpx.MockTransport(self.handler))


def _parse(value: str) -> datetime:
    return datetime.fromisoformat(value.replace("Z", "+00:00"))
