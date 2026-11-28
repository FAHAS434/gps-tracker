from fastapi import APIRouter
from pydantic import BaseModel

from app.config import settings

router = APIRouter(tags=["app"])


class AppVersionOut(BaseModel):
    version_code: int      # comparé au versionCode de l'APK installé
    version_name: str      # affiché à l'utilisateur, ex. "1.2.0"
    download_url: str      # lien HTTPS direct vers l'APK ("" = pas de mise à jour)
    release_notes: str


@router.get("/app/version", response_model=AppVersionOut)
def app_version() -> AppVersionOut:
    """Dernière version de l'app Android (public : appelé avant la connexion)."""
    url = settings.app_download_url.strip()
    if not url.startswith("https://"):
        url = ""  # on ne propose jamais de télécharger un APK sans HTTPS
    return AppVersionOut(
        version_code=settings.app_version_code if url else 0,
        version_name=settings.app_version_name,
        download_url=url,
        release_notes=settings.app_release_notes,
    )
