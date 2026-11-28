# Backend - API FastAPI

API Python (FastAPI + SQLAlchemy + PostgreSQL), base `gps_tracker`.

## Structure

```
backend/
├── app/
│   ├── main.py          # application FastAPI, CORS, création des tables
│   ├── config.py        # configuration lue depuis .env
│   ├── database.py      # moteur SQLAlchemy, session, Base
│   ├── security.py      # bcrypt (mots de passe) + création/lecture des JWT
│   ├── dependencies.py  # get_current_user (protège les routes)
│   ├── models/          # tables : users, vehicles
│   ├── schemas/         # modèles Pydantic (entrées / sorties de l'API)
│   └── routers/         # endpoints : /health, /auth
├── seed.py              # crée un admin et un client de test
├── requirements.txt
└── .env.example
```

## Prérequis

- Python 3.11 ou plus récent
- PostgreSQL 18 installé sur Windows (`localhost:5432`, utilisateur `postgres`)

## 1. Créer la base `gps_tracker` (une seule fois)

```powershell
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U postgres -h localhost -c "CREATE DATABASE gps_tracker;"
```

psql demande le mot de passe de `postgres`. Résultat attendu : `CREATE DATABASE`
(ou `already exists` si elle existe déjà).

> Alternative : pgAdmin → clic droit sur *Databases* → *Create* → *Database...* → nom `gps_tracker`.

## 2. Installation (PowerShell, depuis le dossier `backend`)

```powershell
python -m venv .venv
```

```powershell
.\.venv\Scripts\Activate.ps1
```

> Si PowerShell bloque le script : `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned` puis relancer l'activation.

```powershell
pip install -r requirements.txt
```

```powershell
Copy-Item .env.example .env
```

Ouvrir `.env` et :
- remplacer `DB_PASSWORD` par le mot de passe de l'utilisateur `postgres` ;
- remplacer `JWT_SECRET_KEY` par une clé générée avec :

```powershell
python -c "import secrets; print(secrets.token_urlsafe(32))"
```

> Sans `JWT_SECRET_KEY`, l'API refuse de démarrer (erreur `jwt_secret_key Field required`).

## 3. Lancer l'API

```powershell
uvicorn app.main:app --reload
```

- Santé : http://localhost:8000/health → `{"status":"ok"}`
- Documentation interactive : http://localhost:8000/docs

Les tables `users` et `vehicles` sont créées automatiquement au démarrage.

## 4. Comptes de test

```powershell
python seed.py
```

| Email                | Mot de passe | Rôle   |
|----------------------|--------------|--------|
| `admin@example.com`  | `Admin123!`  | admin  |
| `client@example.com` | `Client123!` | client |

Le script peut être relancé : les comptes existants ne sont pas recréés.
Ces comptes sont uniquement pour le développement.

## Authentification (JWT)

| Méthode | Route         | Description                                   |
|---------|---------------|-----------------------------------------------|
| POST    | `/auth/login` | `{"email", "password"}` → `{"access_token", "token_type", "expires_in"}` |
| GET     | `/auth/me`    | Utilisateur connecté (header `Authorization: Bearer <token>`) |

Tester dans Swagger (http://localhost:8000/docs) :
1. `POST /auth/login` → *Try it out* → copier `access_token`
2. Bouton **Authorize** en haut → coller le token
3. `GET /auth/me` → renvoie l'utilisateur

Test en PowerShell :

```powershell
$r = Invoke-RestMethod -Method Post http://localhost:8000/auth/login -ContentType "application/json" -Body '{"email":"admin@example.com","password":"Admin123!"}'
```

```powershell
Invoke-RestMethod http://localhost:8000/auth/me -Headers @{ Authorization = "Bearer $($r.access_token)" }
```
