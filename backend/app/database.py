from collections.abc import Generator

from sqlalchemy import create_engine
from sqlalchemy.orm import DeclarativeBase, Session, sessionmaker

from app.config import settings

# pool_pre_ping : vérifie la connexion avant usage (Neon met la base en veille
# après quelques minutes d'inactivité ; la connexion est alors recréée)
engine = create_engine(settings.sqlalchemy_url, pool_pre_ping=True, pool_recycle=300)

SessionLocal = sessionmaker(bind=engine, autoflush=False, autocommit=False)


class Base(DeclarativeBase):
    """Classe de base de tous les modèles SQLAlchemy."""


def get_db() -> Generator[Session, None, None]:
    """Dépendance FastAPI : ouvre une session par requête puis la ferme."""
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()
