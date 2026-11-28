"""Partage de position : lien public et temporaire (1 à 24 h)."""

import html
import secrets
from datetime import datetime, timedelta, timezone
from pathlib import Path
from zoneinfo import ZoneInfo

from fastapi import APIRouter, Depends, HTTPException, Request, Response, status
from fastapi.responses import HTMLResponse
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.config import settings
from app.database import get_db
from app.dependencies import get_current_user
from app.models.share import ShareLink
from app.models.user import User, UserRole
from app.models.vehicle import Vehicle
from app.routers.vehicles import _get_vehicle_for_user
from app.schemas.share import PublicPositionOut, ShareCreate, ShareOut
from app.services.positions import get_latest_position

router = APIRouter(tags=["share"])

TEMPLATE = (Path(__file__).resolve().parent.parent / "templates" / "share.html").read_text(encoding="utf-8")
# Le jeton est dans l'URL : il ne doit fuiter ni vers d'autres sites ni dans Google
PRIVATE_HEADERS = {"Referrer-Policy": "no-referrer", "X-Robots-Tag": "noindex, nofollow", "Cache-Control": "no-store"}


def public_base_url(request: Request) -> str:
    """Adresse publique de l'API (PUBLIC_BASE_URL, sinon déduite de la requête).

    Derrière un proxy (Render...), le schéma réel est dans X-Forwarded-Proto.
    """
    if settings.public_base_url:
        return settings.public_base_url.rstrip("/")
    scheme = request.headers.get("x-forwarded-proto", request.url.scheme).split(",")[0].strip()
    host = request.headers.get("x-forwarded-host") or request.headers.get("host") or request.url.netloc
    return f"{scheme}://{host}"


def _now() -> datetime:
    return datetime.now(timezone.utc)


# ---------- Création / gestion (connecté) ----------

@router.post("/vehicles/{vehicle_id}/share", response_model=ShareOut, status_code=status.HTTP_201_CREATED)
def create_share(
    vehicle_id: int,
    data: ShareCreate,
    request: Request,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> ShareOut:
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    link = ShareLink(
        token=secrets.token_urlsafe(32),
        vehicle_id=vehicle.id,
        created_by=current_user.id,
        expires_at=_now() + timedelta(hours=data.hours),
    )
    db.add(link)
    db.commit()
    db.refresh(link)
    return ShareOut(id=link.id, url=f"{public_base_url(request)}/share/{link.token}", expires_at=link.expires_at)


@router.get("/vehicles/{vehicle_id}/shares", response_model=list[ShareOut])
def list_shares(
    vehicle_id: int,
    request: Request,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> list[ShareOut]:
    """Liens encore valides du véhicule."""
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    links = db.scalars(select(ShareLink).where(
        ShareLink.vehicle_id == vehicle.id, ShareLink.revoked.is_(False), ShareLink.expires_at > _now(),
    ).order_by(ShareLink.expires_at))
    base = public_base_url(request)
    return [ShareOut(id=lk.id, url=f"{base}/share/{lk.token}", expires_at=lk.expires_at) for lk in links]


@router.delete("/share-links/{link_id}", status_code=status.HTTP_204_NO_CONTENT)
def revoke_share(
    link_id: int,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> Response:
    """Désactive un lien avant son expiration."""
    link = db.get(ShareLink, link_id)
    if link is not None and current_user.role != UserRole.admin:
        vehicle = db.get(Vehicle, link.vehicle_id)
        if vehicle is None or vehicle.user_id != current_user.id:
            link = None
    if link is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Lien introuvable")
    link.revoked = True
    db.commit()
    return Response(status_code=status.HTTP_204_NO_CONTENT)


# ---------- Public (sans connexion) ----------

def _valid_link(token: str, db: Session) -> tuple[ShareLink, Vehicle]:
    link = db.scalar(select(ShareLink).where(ShareLink.token == token))
    vehicle = db.get(Vehicle, link.vehicle_id) if link else None
    if link is None or vehicle is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Lien inconnu", headers=PRIVATE_HEADERS)
    if link.revoked or link.expires_at <= _now():
        raise HTTPException(status_code=status.HTTP_410_GONE, detail="Lien expiré", headers=PRIVATE_HEADERS)
    return link, vehicle


@router.get("/share/{token}/position", response_model=PublicPositionOut)
def public_position(token: str, response: Response, db: Session = Depends(get_db)) -> PublicPositionOut:
    link, vehicle = _valid_link(token, db)
    point = get_latest_position(vehicle)
    response.headers.update(PRIVATE_HEADERS)
    return PublicPositionOut(
        vehicle_name=vehicle.name, latitude=point.latitude, longitude=point.longitude,
        speed_kmh=point.speed_kmh, moving=point.moving, timestamp=point.timestamp, expires_at=link.expires_at,
    )


EXPIRED_PAGE = """<!doctype html><html lang="fr"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1"><meta name="robots" content="noindex">
<title>Lien expiré</title></head><body style="font-family:system-ui;text-align:center;padding:48px 16px">
<h1>⏱️ Lien expiré ou invalide</h1><p>Demandez un nouveau lien de partage.</p></body></html>"""


@router.get("/share/{token}", response_class=HTMLResponse)
def public_page(token: str, db: Session = Depends(get_db)) -> HTMLResponse:
    try:
        link, vehicle = _valid_link(token, db)
    except HTTPException as exc:
        return HTMLResponse(EXPIRED_PAGE, status_code=exc.status_code, headers=PRIVATE_HEADERS)
    expires = link.expires_at.astimezone(ZoneInfo(settings.timezone)).strftime("%d/%m/%Y %H:%M")
    page = TEMPLATE.replace("{{NAME}}", html.escape(vehicle.name)).replace("{{EXPIRES}}", expires)
    return HTMLResponse(page, headers=PRIVATE_HEADERS)
