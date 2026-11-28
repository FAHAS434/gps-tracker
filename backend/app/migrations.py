"""Petites migrations au démarrage.

create_all() crée les NOUVELLES tables mais n'ajoute pas de colonne à une table
existante. Les colonnes ajoutées après coup sont listées ici (PostgreSQL,
"IF NOT EXISTS" : sans effet si la colonne existe déjà).
"""

from sqlalchemy import text
from sqlalchemy.engine import Engine

STATEMENTS = [
    # Tâche alertes : limite de vitesse par véhicule
    "ALTER TABLE vehicles ADD COLUMN IF NOT EXISTS speed_limit_kmh INTEGER",
]


def run_migrations(engine: Engine) -> None:
    with engine.begin() as conn:
        for statement in STATEMENTS:
            conn.execute(text(statement))
