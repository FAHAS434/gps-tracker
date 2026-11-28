from typing import Annotated

from pydantic import BaseModel, ConfigDict, StringConstraints

# strip_whitespace : " AB-123 " devient "AB-123"
Name = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=100)]
Plate = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=20)]
# IMEI / identifiant Traccar : lettres et chiffres uniquement
Imei = Annotated[
    str,
    StringConstraints(strip_whitespace=True, min_length=1, max_length=20, pattern=r"^[A-Za-z0-9]+$"),
]


class VehicleCreate(BaseModel):
    name: Name
    plate: Plate
    imei: Imei
    user_id: int


class VehicleUpdate(BaseModel):
    """Modification partielle : seuls les champs envoyés sont modifiés."""

    name: Name | None = None
    plate: Plate | None = None
    imei: Imei | None = None
    user_id: int | None = None


class VehicleOut(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: int
    name: str
    plate: str
    imei: str
    user_id: int
