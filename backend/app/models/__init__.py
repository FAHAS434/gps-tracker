# Importer ici tous les modèles pour que Base.metadata les connaisse
# (nécessaire pour la création automatique des tables).
from app.models.alert import Alert, VehicleState
from app.models.engine import EngineCommand
from app.models.geocode import GeocodeCache
from app.models.guard import DeviceToken, GuardEvent
from app.models.listen import ListenCommand
from app.models.share import ShareLink
from app.models.user import User, UserRole
from app.models.vehicle import Vehicle
from app.models.vehicle_request import VehicleRequest
from app.models.zone import Zone

__all__ = ["Alert", "EngineCommand", "DeviceToken", "GeocodeCache", "GuardEvent", "ListenCommand", "ShareLink", "User", "UserRole", "Vehicle", "VehicleRequest", "VehicleState", "Zone"]
