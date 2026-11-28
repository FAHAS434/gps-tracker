from typing import Annotated

from pydantic import BaseModel, ConfigDict, Field, StringConstraints

# strip_whitespace : " AB-123 " devient "AB-123"
Name = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=100)]
Plate = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=20)]
# IMEI / identifiant Traccar : lettres et chiffres uniquement
Imei = Annotated[
    str,
    StringConstraints(strip_whitespace=True, min_length=1, max_length=20, pattern=r"^[A-Za-z0-9]+$"),
]


Short = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=50)]

# Limite de vitesse (alerte de survitesse) : 10 à 250 km/h, ou null = pas d'alerte
SpeedLimit = Annotated[int, Field(ge=10, le=250)]


class VehicleCreate(BaseModel):
    name: Name
    plate: Plate
    imei: Imei
    user_id: int
    speed_limit_kmh: SpeedLimit | None = None
    brand: Short | None = None   # marque
    model: Short | None = None   # modèle


class VehicleUpdate(BaseModel):
    """Modification partielle : seuls les champs envoyés sont modifiés."""

    name: Name | None = None
    plate: Plate | None = None
    imei: Imei | None = None
    user_id: int | None = None
    speed_limit_kmh: SpeedLimit | None = None
    brand: Short | None = None
    model: Short | None = None


class VehicleOut(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: int
    name: str
    plate: str
    imei: str
    user_id: int
    speed_limit_kmh: int | None = None
    brand: str | None = None
    model: str | None = None
