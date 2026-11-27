# Backend - API FastAPI

API Python (FastAPI + SQLAlchemy + PostgreSQL), base `gps_tracker`.

## Structure

```
backend/
├── app/
│   ├── main.py          # application FastAPI, CORS, création des tables
│   ├── config.py        # configuration lue depuis .env
│   ├── database.py      # moteur SQLAlchemy, session, Base
│   ├── models/          # tables : users, vehicles
│   └── routers/         # endpoints (GET /health)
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

Ouvrir `.env` et remplacer `DB_PASSWORD` par le mot de passe de l'utilisateur `postgres`.

## 3. Lancer l'API

```powershell
uvicorn app.main:app --reload
```

- Santé : http://localhost:8000/health → `{"status":"ok"}`
- Documentation interactive : http://localhost:8000/docs

Les tables `users` et `vehicles` sont créées automatiquement au démarrage.
