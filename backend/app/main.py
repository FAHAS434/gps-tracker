from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app import models  # noqa: F401  (enregistre les modèles dans Base.metadata)
from app.bootstrap import ensure_admin
from app.config import settings
from app.database import Base, SessionLocal, engine
from app.routers import auth, health, users, vehicles


@asynccontextmanager
async def lifespan(app: FastAPI):
    # Création automatique des tables au démarrage (si elles n'existent pas)
    Base.metadata.create_all(bind=engine)
    # Premier admin (variables ADMIN_EMAIL / ADMIN_PASSWORD)
    with SessionLocal() as db:
        ensure_admin(db)
    yield


app = FastAPI(title=settings.app_name, lifespan=lifespan)

# CORS : origines autorisées (back-office React en local et/ou sur Render)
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
