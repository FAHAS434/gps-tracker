"""Notifications push via Firebase Cloud Messaging (API HTTP v1).

Configuration : FCM_SERVICE_ACCOUNT_JSON = contenu du fichier JSON du compte de service
Firebase (Paramètres du projet > Comptes de service > Générer une nouvelle clé privée).

1. On signe un jeton JWT (RS256) avec la clé privée du compte de service,
2. on l'échange contre un jeton d'accès Google (valable 1 h, gardé en mémoire),
3. on envoie un message "data" (priorité haute) à chaque téléphone du client :
   l'app affiche la notification elle-même, même fermée, avec ses boutons.
Les jetons de téléphones désinstallés (UNREGISTERED) sont supprimés.
"""

import json
import logging
import threading
import time

import httpx
import jwt
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.config import settings
from app.models.guard import DeviceToken

logger = logging.getLogger("uvicorn.error")

TOKEN_URL = "https://oauth2.googleapis.com/token"
SCOPE = "https://www.googleapis.com/auth/firebase.messaging"

_transport: httpx.BaseTransport | None = None   # tests : faux serveur Google
_lock = threading.Lock()
_access: dict = {"token": None, "expires": 0.0}


def set_transport(transport: httpx.BaseTransport | None) -> None:
    global _transport
    _transport = transport
    _access.update(token=None, expires=0.0)


class PushConfigError(Exception):
    pass


def _account() -> dict:
    raw = settings.fcm_service_account_json.strip()
    if not raw:
        raise PushConfigError("FCM_SERVICE_ACCOUNT_JSON non configuré")
    try:
        data = json.loads(raw)
        _ = data["project_id"], data["client_email"], data["private_key"]
    except (ValueError, KeyError, TypeError) as exc:
        raise PushConfigError("FCM_SERVICE_ACCOUNT_JSON invalide (fichier JSON du compte de service)") from exc
    return data


def is_configured() -> bool:
    try:
        _account()
        return True
    except PushConfigError:
        return False


def _client() -> httpx.Client:
    return httpx.Client(timeout=10.0, transport=_transport)


def _access_token(account: dict) -> str:
    with _lock:
        if _access["token"] and time.time() < _access["expires"] - 60:
            return _access["token"]
        now = int(time.time())
        assertion = jwt.encode(
            {"iss": account["client_email"], "scope": SCOPE, "aud": TOKEN_URL, "iat": now, "exp": now + 3600},
            account["private_key"], algorithm="RS256",
        )
        with _client() as http:
            r = http.post(TOKEN_URL, data={
                "grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer", "assertion": assertion})
        r.raise_for_status()
        body = r.json()
        _access.update(token=body["access_token"], expires=time.time() + float(body.get("expires_in", 3600)))
        return _access["token"]


def send_to_user(db: Session, user_id: int, data: dict[str, str]) -> int:
    """Envoie un message "data" à tous les téléphones du client. Renvoie le nombre d'envois
    réussis (0 si FCM n'est pas configuré ou en cas d'erreur : jamais d'exception)."""
    tokens = list(db.scalars(select(DeviceToken).where(DeviceToken.user_id == user_id)))
    if not tokens:
        return 0
    try:
        account = _account()
        access = _access_token(account)
    except PushConfigError as exc:
        logger.info("Push non envoyé : %s", exc)
        return 0
    except (httpx.HTTPError, KeyError, ValueError) as exc:
        logger.warning("Push : jeton Google refusé (%s)", exc)
        return 0

    url = f"https://fcm.googleapis.com/v1/projects/{account['project_id']}/messages:send"
    sent = 0
    with _client() as http:
        for device in tokens:
            message = {"message": {"token": device.token, "data": {k: str(v) for k, v in data.items()},
                                   "android": {"priority": "high", "ttl": "600s"}}}
            try:
                r = http.post(url, json=message, headers={"Authorization": f"Bearer {access}"})
            except httpx.HTTPError as exc:
                logger.warning("Push : envoi impossible (%s)", exc)
                continue
            if r.status_code == 200:
                sent += 1
            elif r.status_code == 404 or (r.status_code == 400 and "UNREGISTERED" in r.text):
                db.delete(device)  # app désinstallée ou jeton périmé
            else:
                logger.warning("Push : réponse FCM %s", r.status_code)
    db.commit()
    return sent
