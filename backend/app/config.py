from pydantic_settings import BaseSettings, SettingsConfigDict
from sqlalchemy import URL, make_url

# Hôtes locaux : pas de SSL imposé
LOCAL_HOSTS = {"localhost", "127.0.0.1", "::1"}


class Settings(BaseSettings):
    """Configuration lue depuis le fichier .env (ou les variables d'environnement)."""

    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    app_name: str = "GPS Tracker API"

    # Option 1 (cloud, ex. Neon) : une seule variable DATABASE_URL
    #   postgresql://user:motdepasse@ep-xxx.eu-central-1.aws.neon.tech/neondb?sslmode=require
    # Si elle est vide, on utilise les variables DB_* ci-dessous (option 2, PC local).
    database_url: str = ""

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
    # Durée des tokens : admin = minutes (back-office), client = jours (app mobile)
    access_token_expire_minutes: int = 60
    client_token_expire_days: int = 30

    # Positions GPS : true = positions simulées autour de Casablanca
    # (false tant que Traccar n'est pas branché -> les routes renvoient 503)
    simulation: bool = False
    # Traccar (mode réel, SIMULATION=false) : serveur qui reçoit les traceurs GPS.
    # Authentification : TRACCAR_TOKEN (recommandé) OU TRACCAR_USER + TRACCAR_PASSWORD
    traccar_url: str = ""          # ex. https://traccar.mon-domaine.com
    traccar_user: str = ""
    traccar_password: str = ""
    traccar_token: str = ""
    traccar_timeout: float = 10.0  # secondes

    # Alertes : contrôle de tous les véhicules toutes les N secondes (0 = désactivé)
    alert_check_interval: int = 60

    # Adresse publique de l'API pour les liens de partage (sinon déduite de la requête),
    # ex. https://gps-tracker-api.onrender.com
    public_base_url: str = ""

    # Mise à jour de l'app Android (GET /app/version) : dernière version publiée.
    # APP_VERSION_CODE = versionCode de l'APK (0 = rien à proposer)
    app_version_code: int = 0
    app_version_name: str = ""
    app_download_url: str = ""   # lien HTTPS direct vers l'APK
    app_release_notes: str = ""

    # Écoute à distance : texte de la commande envoyée au boîtier (commande Traccar "custom").
    # {phone} = numéro du client. GT06 et compatibles : "MONITOR,{phone}#" ; à adapter si
    # votre modèle de boîtier attend un autre texte (voir sa notice SMS).
    listen_command_template: str = "MONITOR,{phone}#"

    # Notifications push (Firebase Cloud Messaging, API HTTP v1) : contenu COMPLET du fichier
    # JSON du "compte de service" Firebase (secret : à mettre dans les variables secrètes de
    # Render, jamais dans le dépôt). Vide = pas de push (l'alerte reste visible dans l'app).
    fcm_service_account_json: str = ""

    # Mode Garde : déplacement qui déclenche l'alerte (mètres depuis le point de garde)
    guard_distance_m: float = 100.0
    # Alarme SMS du boîtier (commandes Traccar "custom", "|" = plusieurs commandes à la suite).
    # {phone} = numéro du client. Valeurs pour GT06 et compatibles : À VÉRIFIER dans la notice
    # SMS de votre modèle de boîtier.
    guard_sms_on_template: str = "SOS,A,{phone}#|ACCALM,ON,1#"
    guard_sms_off_template: str = "ACCALM,OFF#"

    # Adresses (géocodage inverse) : Nominatim / OpenStreetMap.
    # Règles d'usage : 1 requête/s max, User-Agent identifiable, cache obligatoire.
    geocoding_enabled: bool = True
    geocoder_url: str = "https://nominatim.openstreetmap.org"
    geocoder_user_agent: str = "GPS-Tracker/1.0 (suivi de vehicules)"

    # Fuseau horaire utilisé pour les dates de l'historique
    timezone: str = "Africa/Casablanca"

    # Premier compte admin, créé automatiquement au démarrage s'il n'existe pas
    # (indispensable sur Render : pas de terminal pour lancer seed.py)
    admin_email: str = ""
    admin_password: str = ""
    admin_name: str = "Administrateur"

    @property
    def sqlalchemy_url(self) -> URL:
        """URL de connexion SQLAlchemy (driver psycopg 3)."""
        if self.database_url.strip():
            return normalize_database_url(self.database_url.strip())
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


def normalize_database_url(raw: str) -> URL:
    """Adapte une URL PostgreSQL (Neon, Render...) pour SQLAlchemy + psycopg 3.

    - "postgres://" ou "postgresql://" -> "postgresql+psycopg://"
    - ajoute sslmode=require si l'hôte n'est pas local et qu'aucun sslmode n'est donné
    - garde les autres paramètres (ex. channel_binding=require de Neon)
    """
    url = make_url(raw)
    if url.drivername in ("postgres", "postgresql"):
        url = url.set(drivername="postgresql+psycopg")
    if url.host and url.host not in LOCAL_HOSTS and "sslmode" not in url.query:
        url = url.update_query_dict({"sslmode": "require"})
    return url


settings = Settings()
