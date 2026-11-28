import asyncio
import contextlib
import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app import models  # noqa: F401  (enregistre les modèles dans Base.metadata)
from app.bootstrap import ensure_admin
from app.config import settings
from app.database import Base, SessionLocal, engine
from app.migrations import run_migrations
from app.routers import (
    alerts,
    app_version,
    auth,
    fleet,
    guard,
    health,
    listen,
    reports,
    share,
    stats,
    users,
    vehicle_day,
    vehicle_requests,
    vehicles,
    zones,
)
from app.routers import engine as engine_router  # « engine » = déjà la connexion à la base
from app.services import zones as _zones_detection  # noqa: F401  (active les alertes de zones)
from app.services import guard as _guard_detection  # noqa: F401  (active le Mode Garde)
from app.services.alerts import check_all

logger = logging.getLogger("uvicorn.error")


async def alert_loop(interval: int) -> None:
    """Contrôle périodique des alertes, en tâche de fond."""
    while True:
        await asyncio.sleep(interval)
        try:
            await asyncio.to_thread(_check_all_vehicles)
        except Exception:  # noqa: BLE001 - la boucle ne doit jamais s'arrêter
            logger.exception("Erreur pendant le contrôle des alertes")


def _check_all_vehicles() -> None:
    with SessionLocal() as db:
        check_all(db)


@asynccontextmanager
async def lifespan(app: FastAPI):
    # Création automatique des tables au démarrage (si elles n'existent pas)
    Base.metadata.create_all(bind=engine)
    run_migrations(engine)
    # Premier admin (variables ADMIN_EMAIL / ADMIN_PASSWORD)
    with SessionLocal() as db:
        ensure_admin(db)
    task = None
    if settings.alert_check_interval > 0:
        task = asyncio.create_task(alert_loop(settings.alert_check_interval))
    yield
    if task:
        task.cancel()
        with contextlib.suppress(asyncio.CancelledError):
            await task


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
app.include_router(app_version.router)
app.include_router(auth.router)
app.include_router(vehicles.router)
app.include_router(users.router)
app.include_router(alerts.router)
app.include_router(zones.router)
app.include_router(engine_router.router)
app.include_router(share.router)
app.include_router(reports.router)
app.include_router(vehicle_requests.router)
app.include_router(fleet.router)
app.include_router(vehicle_day.router)
app.include_router(listen.router)
app.include_router(stats.router)
app.include_router(guard.router)
