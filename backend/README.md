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
│   ├── services/        # positions GPS (simulation, plus tard Traccar)
│   └── routers/         # endpoints : /health, /auth, /vehicles
├── tests/               # tests automatiques (pytest)
├── seed.py              # crée des comptes et véhicules de test
├── requirements.txt
├── requirements-dev.txt # dépendances des tests
└── .env.example
```

## Déploiement cloud (Neon + Render)

Voir le README racine. En résumé : `render.yaml` (à la racine du dépôt) crée l'API
sur Render, démarrée par `uvicorn app.main:app --host 0.0.0.0 --port $PORT`.
La base est sur Neon via `DATABASE_URL` (`sslmode=require` ajouté s'il manque).
Le premier admin est créé au démarrage avec `ADMIN_EMAIL` / `ADMIN_PASSWORD`.

## Prérequis (installation locale, optionnelle)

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

| Email                 | Mot de passe | Rôle   | Véhicules                    |
|-----------------------|--------------|--------|------------------------------|
| `admin@example.com`   | `Admin123!`  | admin  | voit tous les véhicules      |
| `client@example.com`  | `Client123!` | client | Dacia Logan, Renault Kangoo  |
| `client2@example.com` | `Client123!` | client | Peugeot 208                  |

Le script peut être relancé : les comptes et véhicules existants ne sont pas recréés.
Ces comptes sont uniquement pour le développement.

## Authentification (JWT)

| Méthode | Route         | Description                                   |
|---------|---------------|-----------------------------------------------|
| POST    | `/auth/login` | `{"email", "password"}` → `{"access_token", "token_type", "expires_in"}` |

Durée du token (`expires_in`, en secondes) : **admin 60 minutes** (`ACCESS_TOKEN_EXPIRE_MINUTES`),
**client 30 jours** (`CLIENT_TOKEN_EXPIRE_DAYS`) pour ne pas redemander le mot de passe dans l'app mobile.
| GET     | `/auth/me`    | Utilisateur connecté (header `Authorization: Bearer <token>`) |
| POST    | `/auth/change-password` | `{"current_password", "new_password"}` → **204** ; mot de passe actuel faux → **400** |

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

## Véhicules

Toutes les routes demandent un token (`Authorization: Bearer <token>`).

| Méthode | Route             | Admin                         | Client                          |
|---------|-------------------|-------------------------------|---------------------------------|
| GET     | `/vehicles`       | tous (filtre `?user_id=2`)    | uniquement les siens            |
| GET     | `/vehicles/{id}`  | n'importe lequel              | le sien, sinon **404**          |
| POST    | `/vehicles`       | crée                          | **403**                         |
| PATCH   | `/vehicles/{id}`  | modifie (champs envoyés seulement) | **403**                    |
| DELETE  | `/vehicles/{id}`  | supprime                      | **403**                         |

Exemple de création (admin) :

```json
{"name": "Dacia Logan", "plate": "12345-A-1", "imei": "359710000000001", "user_id": 2}
```

Erreurs possibles : **409** plaque ou IMEI déjà utilisé, **422** propriétaire
inexistant ou IMEI invalide (lettres et chiffres uniquement).

## Positions GPS

| Méthode | Route                                   | Description                          |
|---------|-----------------------------------------|--------------------------------------|
| GET     | `/vehicles/{id}/position`               | Position actuelle du véhicule        |
| GET     | `/vehicles/{id}/history?date=2026-11-20`| Tous les points de la journée        |

Mêmes droits que `GET /vehicles/{id}` : un client ne voit que ses véhicules
(**404** sinon), l'admin voit tout.

Exemple de position :

```json
{"vehicle_id": 1, "simulated": true, "timestamp": "2026-11-28T10:45:25Z",
 "latitude": 33.494143, "longitude": -7.531836,
 "speed_kmh": 0.0, "course": 308.3, "moving": false}
```

- `course` : cap en degrés (0 = nord, 90 = est)
- `history` : un point toutes les 2 minutes (720 par jour). Pour aujourd'hui,
  seulement jusqu'à l'heure actuelle. Date future → **422**.

### Mode simulation (`SIMULATION=true` dans `.env`)

En attendant Traccar, les positions sont **simulées** autour de Casablanca :
garé la nuit à un « domicile » propre à chaque véhicule, départ entre 6h30 et 8h,
plusieurs trajets et arrêts dans la journée, retour au domicile le soir
(~90 à 120 km/jour). Même IMEI + même date = mêmes points à chaque appel.

### Mode réel : Traccar (`SIMULATION=false`)

Les positions sont lues dans un serveur [Traccar](https://www.traccar.org) via son API REST.

| Variable | Rôle |
|---|---|
| `TRACCAR_URL` | adresse du serveur, ex. `https://traccar.mon-domaine.com` |
| `TRACCAR_TOKEN` | jeton Traccar (recommandé) — ou `TRACCAR_USER` + `TRACCAR_PASSWORD` |

- Un véhicule est relié à l'appareil Traccar dont l'**identifiant** (`uniqueId`) est son **IMEI**.
- Vitesse Traccar en nœuds → convertie en km/h. Attributs lus : `ignition`, `motion`,
  `power` (tension externe) et `alarm=powerCut` (batterie débranchée).
- Erreurs : appareil inconnu ou aucune position → **404** ; Traccar injoignable ou
  identifiants refusés → **503**. Sans `SIMULATION` ni `TRACCAR_URL` → **503**.

## Utilisateurs (admin uniquement)

| Méthode | Route                 | Description                                   |
|---------|-----------------------|-----------------------------------------------|
| GET     | `/users`              | Liste (filtre `?role=client` ou `?role=admin`)|
| POST    | `/users`              | Crée un compte : `{"name", "email", "password", "role"}` (`role` = `client` par défaut) |
| PATCH   | `/users/{id}`         | Modifie `name`, `email` et/ou `password` (le rôle ne change pas) |
| DELETE  | `/users/{id}`         | Supprime le compte **et ses véhicules** (impossible sur son propre compte → **400**) |

Mot de passe : 8 caractères minimum. Email déjà utilisé → **409**. Client → **403**.

## Alertes

| Méthode | Route | Description |
|---|---|---|
| GET | `/alerts` | alertes des véhicules de l'utilisateur (admin : toutes). Filtres : `vehicle_id`, `unread_only`, `limit` |
| POST | `/alerts/mark-read` | `{"ids": [1, 2]}` ou `{}` (toutes) → `{"updated": n}` |

Types : `ignition_on` (contact allumé), `overspeed` (vitesse > `speed_limit_kmh` du véhicule,
réglée dans le back-office), `power_cut` (batterie débranchée, si le traceur le fournit),
`geofence_enter` / `geofence_exit` (zones).

- Une alerte n'est créée qu'au **changement d'état** (pas à chaque point).
- Tous les points depuis le dernier contrôle sont analysés (24 h max).
- Contrôle toutes les `ALERT_CHECK_INTERVAL` secondes (60, `0` = désactivé) **et** à chaque
  `GET /alerts` (rattrapage si le serveur était en veille).
- Nouvelles colonnes ajoutées au démarrage par `app/migrations.py` (`ADD COLUMN IF NOT EXISTS`).

## Zones (géofencing)

| Méthode | Route | Description |
|---|---|---|
| GET | `/vehicles/{id}/zones` | zones du véhicule (`inside` : véhicule dans la zone ?) |
| POST | `/vehicles/{id}/zones` | `{"name", "latitude", "longitude", "radius_m"}` (50 à 50 000 m), `alert_on_enter` / `alert_on_exit` (vrai par défaut) |
| DELETE | `/zones/{id}` | supprime la zone |

Le **client** gère les zones de ses véhicules (l'admin : toutes) ; 20 zones max par véhicule.
Alertes `geofence_enter` / `geofence_exit` au passage de la limite (pas à la création).

## Coupure moteur

| Méthode | Route | Description |
|---|---|---|
| POST | `/vehicles/{id}/engine-stop` | coupe le moteur — **refusé (409) si vitesse > 5 km/h** ou vitesse inconnue |
| POST | `/vehicles/{id}/engine-resume` | rétablit le moteur |
| GET | `/vehicles/{id}/engine-commands` | `engine_stopped` + journal (50 dernières commandes) |

- Accès : le client pour ses véhicules, l'admin pour tous.
- **Chaque demande est journalisée** (même refusée) : qui (id + email conservé), quand,
  vitesse, statut `simulated` / `sent` / `refused` / `failed`.
- Simulation : la commande est seulement enregistrée. Mode réel : envoyée via Traccar
  (`engineStop` / `engineResume`) ; échec → **502**.

## Partage de position

| Méthode | Route | Accès | Description |
|---|---|---|---|
| POST | `/vehicles/{id}/share` | connecté | `{"hours": 1..24}` → `{"url", "expires_at"}` |
| GET | `/vehicles/{id}/shares` | connecté | liens encore valides |
| DELETE | `/share-links/{id}` | connecté | désactive un lien |
| GET | `/share/{jeton}` | **public** | page web avec carte (rafraîchie toutes les 30 s) |
| GET | `/share/{jeton}/position` | **public** | nom du véhicule + position (**jamais** plaque ni IMEI) |

Lien expiré ou désactivé → **410**. Jeton aléatoire de 32 octets ; page non indexée
(`noindex`), `Referrer-Policy: no-referrer`. Adresse du lien : `PUBLIC_BASE_URL` si
définie, sinon déduite de la requête (`X-Forwarded-Proto` respecté derrière Render).

## Mise à jour de l'app Android

`GET /app/version` (public) → `{"version_code", "version_name", "download_url", "release_notes"}`.
Valeurs lues dans les variables `APP_VERSION_CODE`, `APP_VERSION_NAME`, `APP_DOWNLOAD_URL`
(HTTPS obligatoire, sinon rien n'est proposé), `APP_RELEASE_NOTES`. `APP_VERSION_CODE=0` :
aucune mise à jour proposée. L'app compare avec son `versionCode` au démarrage.

## Rapports de kilométrage

| Méthode | Route | Description |
|---|---|---|
| GET | `/vehicles/{id}/reports/daily?month=2026-11` | une ligne par jour : `distance_km`, `driving_minutes`, `max_speed_kmh` + totaux |
| GET | `/vehicles/{id}/reports/daily.pdf?month=2026-11` | le même rapport en **PDF** (téléchargement) |
| GET | `/vehicles/{id}/reports/monthly?year=2026` | une ligne par mois de l'année + totaux |

- Simulation : calcul sur les points (déplacements < 50 m à l'arrêt ignorés = bruit GPS).
- Traccar : rapport `summary` de Traccar (`daily=true`), une seule requête par période.
- Jours / mois futurs exclus ; mois ou année dans le futur → **422**.
- PDF : polices de base (français OK ; caractères arabes remplacés par « ? »).

## Demandes d'ajout de véhicule

Le **client ne peut pas créer de véhicule** (`POST /vehicles` → 403) : il envoie une demande,
l'atelier installe le traceur puis crée le véhicule depuis le back-office.

| Méthode | Route | Accès | Description |
|---|---|---|---|
| POST | `/vehicle-requests` | connecté | `{"brand", "model", "plate"}` → statut `pending` (5 demandes en attente max → **409**) |
| GET | `/vehicle-requests` | connecté | client : ses demandes ; admin : toutes. Filtre `?status=pending` / `done` |
| POST | `/vehicle-requests/{id}/done` | admin | marque la demande comme traitée |

## Carte de la flotte

`GET /fleet/positions` : dernière position de **tous** les véhicules (admin) ou des siens (client),
avec un `status` par véhicule : `online` (< 10 min), `stale` (silencieux), `no_position`
(boîtier installé, jamais émis), `unknown_device` (IMEI inconnu dans Traccar), `error`.
Sert à vérifier qu'un boîtier qui vient d'être installé émet bien.

Champs ajoutés : `phone` (clients, facultatif) ; `brand` / `model` (véhicules, facultatifs).

## Écran véhicule : trajets, état, boîtier

| Méthode | Route | Description |
|---|---|---|
| GET | `/vehicles/{id}/trips?date=2026-11-20` | trajets du jour (départ → arrivée avec adresses, heures, durée, km, vitesse max) + résumé (km, conduite, vitesse max, arrêts) |
| GET | `/vehicles/{id}/status` | maintenant : position, **adresse**, vitesse, contact, **à l'arrêt depuis** ; boîtier : tension véhicule / interne, %, satellites, signal GSM (0-5), dernière communication |

- **Trajets** : un arrêt de **3 min ou plus** termine un trajet (un feu rouge ne coupe pas) ;
  les déplacements de moins de 200 m sont ignorés.
- **Boîtier** : valeurs lues dans les attributs Traccar (`power`, `battery`, `batteryLevel`,
  `sat`, `rssi`) — `null` si le traceur ne les envoie pas.
- **Adresses** : géocodage inverse **Nominatim** (OpenStreetMap), conforme à ses règles :
  cache en base (`geocode_cache`, positions arrondies à ~110 m), 1 requête/s max,
  User-Agent identifiable, au plus 4 requêtes par appel (le reste est complété aux appels
  suivants). `GEOCODING_ENABLED=false` pour désactiver.

## Écoute à distance, vitesse, bilan, consommation

| Méthode | Route | Description |
|---|---|---|
| GET | `/vehicles/{id}/listen` | `allowed` = boîtier compatible **et** propriétaire ; texte légal, consentement déjà donné ?, numéro, journal (20 dernières) |
| POST | `/vehicles/{id}/listen` | `{"consent": true, "phone": "+212…"}` → le boîtier appelle le numéro du propriétaire |
| GET | `/vehicles/{id}/speed?date=` | courbe de vitesse (max par tranche de 2 min), vitesse max + heure, **dépassements** de la limite |
| GET | `/vehicles/{id}/mileage` | km **jour / semaine / mois** + comparaison avec la période précédente de même longueur, litres et DH estimés |
| PUT | `/vehicles/{id}/fuel` | `{"fuel_consumption_l100": 6.5, "fuel_price_dh": 13.2}` (propriétaire ou admin ; `null` = effacer) |

- **Écoute** : réservée au **propriétaire** (403 pour l'admin), seulement si l'admin a coché
  « supporte l'écoute » (`supports_listen`, sinon 409). **Consentement légal obligatoire** à la
  1re utilisation (428 sinon), mémorisé sur le compte (`listen_consent_at`). **Chaque utilisation
  est journalisée** (`listen_commands` : compte, numéro, statut). Mode réel : commande Traccar
  `custom` avec le texte `LISTEN_COMMAND_TEMPLATE` (défaut `MONITOR,{phone}#`, GT06 et compatibles) ;
  **vérifiez la notice SMS de votre boîtier** : certains modèles attendent un autre texte.
- **Bilan** : semaine = du lundi à aujourd'hui vs les mêmes jours de la semaine dernière ;
  mois = du 1er à aujourd'hui vs du 1er au même jour du mois dernier ; jour = aujourd'hui vs hier.
- **Consommation** : estimation (km × L/100 km), ajoutée aussi aux rapports journaliers et mensuels.

## Mode Garde (anti-vol) et notifications push

| Méthode | Route | Description |
|---|---|---|
| GET | `/vehicles/{id}/guard` | état (activé, point de garde, déclenché ?, alarme SMS, push configuré) + **journal** (50 derniers) |
| POST | `/vehicles/{id}/guard` | `{"enabled": true}` : point de garde = position actuelle (**409 si contact allumé ou > 5 km/h**) ; `false` : désactive |
| POST | `/vehicles/{id}/guard/sms-alarm` | `{"enabled": true}` : commande au boîtier pour qu'il envoie lui-même un SMS d'alarme au client |
| POST | `/devices` | `{"token": "..."}` : jeton Firebase du téléphone (appelé par l'app) |
| POST | `/devices/unregister` | même corps : à la déconnexion |

- **Déclenchement** (boucle d'alertes, toutes les `ALERT_CHECK_INTERVAL` s) : contact allumé **ou**
  déplacement > `GUARD_DISTANCE_M` (100 m) depuis le point de garde → alerte `guard`
  « Votre véhicule a démarré ! », **une seule par activation**, notification push, ligne au journal.
- **Push** : Firebase Cloud Messaging API HTTP v1, message « data » priorité haute (reçu app fermée).
  `FCM_SERVICE_ACCOUNT_JSON` = contenu du JSON du compte de service (**secret**, variable Render).
  Vide = pas de push (l'alerte reste visible dans l'app). Guide : [`docs/notifications-firebase.md`](../docs/notifications-firebase.md).
- **Alarme SMS du boîtier** : commandes Traccar `custom` `GUARD_SMS_ON_TEMPLATE`
  (défaut `SOS,A,{phone}#|ACCALM,ON,1#`, `|` = plusieurs commandes) et `GUARD_SMS_OFF_TEMPLATE`
  (`ACCALM,OFF#`). **Ces textes dépendent du modèle de boîtier : vérifiez sa notice SMS.**

## Tests automatiques

Les tests utilisent une base séparée `gps_tracker_test`, vidée à chaque test
(ta vraie base n'est jamais touchée). À créer une seule fois :

```powershell
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U postgres -h localhost -c "CREATE DATABASE gps_tracker_test;"
```

```powershell
pip install -r requirements-dev.txt
```

```powershell
python -m pytest -v
```

Résultat attendu : `187 passed`.

> Les tests utilisent TOUJOURS la base locale `gps_tracker_test` : une `DATABASE_URL`
> (ex. Neon) présente dans `.env` est ignorée, et ils refusent de tourner sur une base
> dont le nom ne finit pas par `_test`.
