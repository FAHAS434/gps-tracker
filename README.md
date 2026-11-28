# GPS Tracker

[![Backend](https://github.com/FAHAS434/gps-tracker/actions/workflows/backend.yml/badge.svg)](https://github.com/FAHAS434/gps-tracker/actions/workflows/backend.yml)
[![Admin](https://github.com/FAHAS434/gps-tracker/actions/workflows/admin.yml/badge.svg)](https://github.com/FAHAS434/gps-tracker/actions/workflows/admin.yml)
[![Android](https://github.com/FAHAS434/gps-tracker/actions/workflows/android.yml/badge.svg)](https://github.com/FAHAS434/gps-tracker/actions/workflows/android.yml)

Suivi GPS de véhicules : une API, un back-office web pour l'administrateur et une
app Android (français / arabe) pour les clients. **Tout tourne dans le cloud** :
aucun Docker ni PC nécessaire.

| Dossier    | Contenu                                         | Hébergement            |
|------------|-------------------------------------------------|------------------------|
| `backend/` | API FastAPI + PostgreSQL ([README](backend/README.md)) | Render (gratuit)  |
| `admin/`   | Back-office React ([README](admin/README.md))   | Render, site statique  |
| `android/` | App Android Java/XML ([README](android/README.md)) | APK construit par GitHub Actions |
| —          | Base de données PostgreSQL                      | Neon (gratuit)         |
| `infra/`   | Ancienne config Docker + Traccar (**non utilisée**) | —                  |

> Les positions GPS sont **simulées** autour de Casablanca (`SIMULATION=true`) en
> attendant le branchement de vrais traceurs (Traccar).

## 1. Base de données : Neon

1. Créer un compte sur https://neon.tech (connexion avec GitHub possible).
2. **New project** → nom `gps-tracker`, PostgreSQL 16 ou plus, région
   **AWS Europe Central 1 (Frankfurt)**.
3. **Connect** → copier la *connection string*. Elle ressemble à :
   `postgresql://neondb_owner:xxxx@ep-xxxx-pooler.eu-central-1.aws.neon.tech/neondb?sslmode=require&channel_binding=require`

Les tables sont créées automatiquement par l'API au premier démarrage.

## 2. API + back-office : Render

Le fichier [`render.yaml`](render.yaml) décrit les 2 services.

1. Créer un compte sur https://render.com avec GitHub, autoriser l'accès au dépôt `gps-tracker`.
2. **New → Blueprint** → choisir le dépôt `FAHAS434/gps-tracker` (branche `main`).
3. Render demande les variables suivantes :

| Service             | Variable         | Valeur                                                  |
|---------------------|------------------|---------------------------------------------------------|
| `gps-tracker-api`   | `DATABASE_URL`   | la connection string Neon (étape 1)                     |
| `gps-tracker-api`   | `ADMIN_EMAIL`    | votre email admin                                       |
| `gps-tracker-api`   | `ADMIN_PASSWORD` | un mot de passe solide (8 caractères min.)              |
| `gps-tracker-api`   | `CORS_ORIGINS`   | `https://gps-tracker-admin.onrender.com`                |
| `gps-tracker-admin` | `VITE_API_URL`   | `https://gps-tracker-api.onrender.com`                  |

`JWT_SECRET_KEY` est générée automatiquement. `SIMULATION=true` est déjà réglé.

4. **Apply**. Après le déploiement (3 à 5 min) :
   - API : `https://gps-tracker-api.onrender.com/health` → `{"status":"ok"}`
   - Back-office : `https://gps-tracker-admin.onrender.com` → se connecter avec `ADMIN_EMAIL`.

> Si Render donne une autre adresse (nom déjà pris, ex. `gps-tracker-api-x1y2.onrender.com`),
> corriger `CORS_ORIGINS` et `VITE_API_URL` dans **Environment**, puis
> **Manual Deploy** du back-office (la variable est lue au moment du build).

À chaque `git push` sur `main`, Render redéploie automatiquement le service modifié.

### Limites du plan gratuit

- **Render** : l'API s'endort après 15 min sans visite ; le premier appel prend ~50 s.
- **Neon** : la base se met en pause après quelques minutes d'inactivité (réveil en ~1 s).
- Tuiles de carte OpenStreetMap : OK pour tester, prévoir un fournisseur dédié en production.

## 3. App Android : installer l'APK

1. Onglet **Actions** du dépôt → workflow **Android - APK debug** → dernier run vert ✅.
2. Section **Artifacts** → télécharger `gps-tracker-debug-apk` (zip, conservé 14 jours ;
   relancer le workflow avec **Run workflow** si expiré).
3. Dézipper → `app-debug.apk` → l'envoyer sur le téléphone (câble, Drive, WhatsApp…).
4. Ouvrir le fichier sur le téléphone → autoriser **« Installer des applis inconnues »**
   pour l'appli utilisée (Fichiers, Chrome…) → **Installer**.
5. Se connecter avec un compte **client** créé dans le back-office.

L'app utilise par défaut `https://gps-tracker-api.onrender.com/`. Pour une autre adresse :
écran de connexion → **appui long sur le titre « GPS Tracker »** → saisir l'adresse.

> Le premier lancement peut afficher une erreur réseau si l'API dort : patienter ~1 min et réessayer.

## Utilisation

1. **Back-office** (admin) : créer un client, puis ses véhicules (nom, plaque, IMEI du traceur).
2. **App Android** (client) : se connecter → liste des véhicules → carte avec position
   et trajet du jour. Langue : bouton 🌐 (Français / العربية).

| Rôle   | Où              | Durée de session |
|--------|-----------------|------------------|
| admin  | back-office web | 60 minutes       |
| client | app Android     | 30 jours         |

## Tests automatiques (GitHub Actions)

| Workflow  | Déclenché par      | Contenu                                   |
|-----------|--------------------|-------------------------------------------|
| Backend   | `backend/**`       | pytest sur une base PostgreSQL jetable    |
| Admin     | `admin/**`         | Vitest + build                            |
| Android   | `android/**`       | tests JUnit + construction de l'APK debug |

## Développement local (optionnel)

Possible sans Docker : voir les README de [`backend/`](backend/README.md)
(PostgreSQL installé sur le PC) et [`admin/`](admin/README.md) (Node.js 22.12+).
