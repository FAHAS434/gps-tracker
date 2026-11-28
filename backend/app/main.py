from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app import models  # noqa: F401  (enregistre les modèles dans Base.metadata)
from app.config import settings
from app.database import Base, engine
from app.routers import auth, health, users, vehicles


@asynccontextmanager
async def lifespan(app: FastAPI):
    # Création automatique des tables au démarrage (si elles n'existent pas)
    Base.metadata.create_all(bind=engine)
    yield


app = FastAPI(title=settings.app_name, lifespan=lifespan)

# CORS pour le développement (frontend React en local)
app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.cors_origins_list,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

app.include_router(health.router)
app.include_router(auth.router)
app.include_router(vehicles.router)
app.include_router(users.router)
