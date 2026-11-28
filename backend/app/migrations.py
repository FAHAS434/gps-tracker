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
    # Espace admin Android : téléphone du client, marque / modèle du véhicule
    "ALTER TABLE users ADD COLUMN IF NOT EXISTS phone VARCHAR(20)",
    "ALTER TABLE vehicles ADD COLUMN IF NOT EXISTS brand VARCHAR(50)",
    "ALTER TABLE vehicles ADD COLUMN IF NOT EXISTS model VARCHAR(50)",
    # Écoute à distance + consommation estimée
    "ALTER TABLE vehicles ADD COLUMN IF NOT EXISTS supports_listen BOOLEAN NOT NULL DEFAULT false",
    "ALTER TABLE vehicles ADD COLUMN IF NOT EXISTS fuel_consumption_l100 DOUBLE PRECISION",
    "ALTER TABLE vehicles ADD COLUMN IF NOT EXISTS fuel_price_dh DOUBLE PRECISION",
    "ALTER TABLE users ADD COLUMN IF NOT EXISTS listen_consent_at TIMESTAMP WITH TIME ZONE",
    # Mode Garde
    "ALTER TABLE vehicles ADD COLUMN IF NOT EXISTS guard_enabled BOOLEAN NOT NULL DEFAULT false",
    "ALTER TABLE vehicles ADD COLUMN IF NOT EXISTS guard_since TIMESTAMP WITH TIME ZONE",
    "ALTER TABLE vehicles ADD COLUMN IF NOT EXISTS guard_latitude DOUBLE PRECISION",
    "ALTER TABLE vehicles ADD COLUMN IF NOT EXISTS guard_longitude DOUBLE PRECISION",
    "ALTER TABLE vehicles ADD COLUMN IF NOT EXISTS guard_triggered_at TIMESTAMP WITH TIME ZONE",
    "ALTER TABLE vehicles ADD COLUMN IF NOT EXISTS guard_sms_alarm BOOLEAN NOT NULL DEFAULT false",
]


def run_migrations(engine: Engine) -> None:
    with engine.begin() as conn:
        for statement in STATEMENTS:
            conn.execute(text(statement))
