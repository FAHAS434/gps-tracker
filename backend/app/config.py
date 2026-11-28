from pydantic_settings import BaseSettings, SettingsConfigDict
from sqlalchemy import URL


class Settings(BaseSettings):
    """Configuration lue depuis le fichier .env (ou les variables d'environnement)."""

    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    app_name: str = "GPS Tracker API"

    db_host: str = "localhost"
    db_port: int = 5432
    db_name: str = "gps_tracker"
    db_user: str = "postgres"
    db_password: str = ""

    # Liste séparée par des virgules, ex : "http://localhost:5173,http://localhost:3000"
    cors_origins: str = "http://localhost:5173"

    # JWT : la clé secrète est OBLIGATOIRE (pas de valeur par défaut)
    jwt_secret_key: str
    jwt_algorithm: str = "HS256"
    access_token_expire_minutes: int = 60

    # Positions GPS : true = positions simulées autour de Casablanca
    # (false tant que Traccar n'est pas branché -> les routes renvoient 503)
    simulation: bool = False
    # Fuseau horaire utilisé pour les dates de l'historique
    timezone: str = "Africa/Casablanca"

    @property
    def database_url(self) -> URL:
        # URL.create gère les caractères spéciaux du mot de passe (@, :, /, ...)
        return URL.create(
            drivername="postgresql+psycopg",
            username=self.db_user,
            password=self.db_password,
            host=self.db_host,
            port=self.db_port,
            database=self.db_name,
        )

    @property
    def cors_origins_list(self) -> list[str]:
        return [o.strip() for o in self.cors_origins.split(",") if o.strip()]


settings = Settings()
