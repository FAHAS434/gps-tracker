from datetime import datetime
from typing import Annotated

from pydantic import BaseModel, StringConstraints

Brand = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=50)]
Plate = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=20)]


class VehicleRequestCreate(BaseModel):
    brand: Brand        # marque, ex. Dacia
    model: Brand        # modèle, ex. Logan
    plate: Plate        # immatriculation, ex. 12345-A-1


class VehicleRequestOut(BaseModel):
    id: int
    user_id: int
    user_name: str
    user_email: str
    brand: str
    model: str
    plate: str
    status: str                    # pending | done
    created_at: datetime
    handled_at: datetime | None
