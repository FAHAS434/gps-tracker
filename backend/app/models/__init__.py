# Importer ici tous les modèles pour que Base.metadata les connaisse
# (nécessaire pour la création automatique des tables).
from app.models.alert import Alert, VehicleState
from app.models.user import User, UserRole
from app.models.vehicle import Vehicle

__all__ = ["Alert", "User", "UserRole", "Vehicle", "VehicleState"]
