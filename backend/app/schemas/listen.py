from datetime import datetime
from pydantic import BaseModel, ConfigDict

from app.schemas.user import Phone

# Version du texte de consentement (à changer si le texte légal change)
CONSENT_VERSION = "2026-11"

CONSENT_TEXT = (
    "J'atteste être le propriétaire (ou l'utilisateur légitime) de ce véhicule. "
    "Je m'engage à n'utiliser l'écoute à distance que dans le respect de la loi, notamment "
    "de la loi marocaine n° 09-08 relative à la protection des données personnelles et des "
    "règles sur la vie privée : écouter une personne à son insu peut constituer une infraction. "
    "J'informerai les conducteurs et passagers de cette fonction. "
    "Chaque utilisation est enregistrée (date, compte, numéro appelé)."
)


class ListenRequest(BaseModel):
    # Obligatoire (true) à la 1re utilisation : case "J'accepte les conditions"
    consent: bool = False
    # Numéro à rappeler : facultatif si le compte a déjà un téléphone (sinon il est enregistré)
    phone: Phone | None = None


class ListenCommandOut(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: int
    vehicle_id: int
    user_email: str
    phone: str
    status: str            # simulated | sent | failed
    detail: str | None
    created_at: datetime


class ListenInfoOut(BaseModel):
    supported: bool            # le boîtier sait faire l'écoute (réglage admin)
    allowed: bool              # supported ET l'utilisateur est le propriétaire
    consent_given: bool        # conditions déjà acceptées par ce compte
    consent_text: str
    consent_version: str
    phone: str | None          # numéro que le boîtier appellera
    commands: list[ListenCommandOut]   # 20 dernières utilisations
