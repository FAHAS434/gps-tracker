"""Tests de la configuration base de données (Neon / local) - sans base."""

from app.config import Settings, normalize_database_url


def make(**kwargs) -> Settings:
    # _env_file=None : ignore le .env local pour des tests reproductibles
    return Settings(_env_file=None, jwt_secret_key="x", **kwargs)


def test_neon_url_gets_psycopg_driver_and_keeps_sslmode():
    url = make(
        database_url="postgresql://alice:s3cr%40t@ep-cool-1234.eu-central-1.aws.neon.tech/neondb"
        "?sslmode=require&channel_binding=require"
    ).sqlalchemy_url
    assert url.drivername == "postgresql+psycopg"
    assert url.host == "ep-cool-1234.eu-central-1.aws.neon.tech"
    assert url.database == "neondb"
    assert url.password == "s3cr@t"  # caractère spécial encodé correctement
    assert url.query["sslmode"] == "require"
    assert url.query["channel_binding"] == "require"


def test_sslmode_require_added_for_remote_host():
    url = normalize_database_url("postgres://u:p@db.example.com:5432/app")
    assert url.drivername == "postgresql+psycopg"  # ancien schéma "postgres://" accepté
    assert url.query["sslmode"] == "require"


def test_explicit_sslmode_is_kept():
    url = normalize_database_url("postgresql://u:p@db.example.com/app?sslmode=verify-full")
    assert url.query["sslmode"] == "verify-full"


def test_local_url_has_no_forced_ssl():
    url = normalize_database_url("postgresql://u:p@localhost:5432/app")
    assert "sslmode" not in url.query


def test_without_database_url_uses_db_variables():
    url = make(database_url="", db_host="localhost", db_name="gps_tracker", db_user="postgres",
               db_password="p@ss").sqlalchemy_url
    assert url.drivername == "postgresql+psycopg"
    assert (url.host, url.database, url.username, url.password) == ("localhost", "gps_tracker", "postgres", "p@ss")


def test_database_url_with_spaces_only_is_ignored():
    assert make(database_url="   ", db_name="local_db").sqlalchemy_url.database == "local_db"
