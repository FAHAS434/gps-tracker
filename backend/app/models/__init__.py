# Importer ici tous les modèles pour que Base.metadata les connaisse
# (nécessaire pour la création automatique des tables).
from app.models.user import User, UserRole
from app.models.vehicle import Vehicle

__all__ = ["User", "UserRole", "Vehicle"]
