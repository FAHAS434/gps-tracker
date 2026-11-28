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

## 4. APK release signé (sans PC)

L'APK **debug** (workflow « Android - APK debug ») sert aux tests. Pour distribuer l'app,
on utilise l'APK **release**, signé avec **votre** clé. Tout se fait depuis le navigateur
du téléphone sur github.com (mode « Version pour ordinateur » conseillé).

### a. Créer la clé (une seule fois)

1. **Jeton temporaire** : photo de profil → **Settings** → **Developer settings** →
   **Personal access tokens** → **Fine-grained tokens** → **Generate new token**
   - Nom : `cle-apk`, expiration : **7 jours**
   - Repository access : **Only select repositories** → `gps-tracker`
   - Permissions → Repository permissions → **Secrets : Read and write**
   - **Generate token** → copier le jeton (`github_pat_...`)
2. Dépôt `gps-tracker` → **Settings** → **Secrets and variables** → **Actions** →
   **New repository secret**, deux fois :
   - `GH_SECRETS_TOKEN` = le jeton copié
   - `KEYSTORE_BACKUP_PASSPHRASE` = une phrase de passe longue que vous retiendrez
     (12 caractères min., ex. `MonGarage-Casa-2026-Traceur!`)
3. Onglet **Actions** → **Android - créer la clé de signature (une seule fois)** →
   **Run workflow** → **Run workflow**. Attendre le ✅ (~1 min).
4. Dans ce run, section **Artifacts** : télécharger **cle-signature-sauvegarde-chiffree**
   et le ranger en lieu sûr (Google Drive...). Il s'ouvre avec la phrase de passe
   (ZArchiver sur Android, 7-Zip sur PC). **Sans cette clé, plus aucune mise à jour possible.**
5. Nettoyage : supprimer le jeton `cle-apk` (Developer settings) et le secret `GH_SECRETS_TOKEN`.

Les secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` et
`ANDROID_KEY_PASSWORD` sont alors créés. Personne n'a vu les mots de passe (ils sont aussi
dans la sauvegarde chiffrée). Le workflow refuse de remplacer une clé existante.

### b. Publier une version

**Actions** → **Android - APK release** → **Run workflow** → version (ex. `1.0.0`) → ✅.
L'APK signé est publié dans **Releases**, toujours au même lien :
`https://github.com/FAHAS434/gps-tracker/releases/latest/download/gps-tracker.apk`

Le résumé du run donne les 3 valeurs à mettre sur Render (`APP_VERSION_CODE`,
`APP_VERSION_NAME`, `APP_DOWNLOAD_URL`) : l'app proposera alors la mise à jour au démarrage.

> Un APK **debug** déjà installé ne peut pas être mis à jour par un APK **release**
> (signatures différentes) : le désinstaller une fois avant d'installer le release.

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
| Android   | `android/**`       | tests JUnit + APK debug + vérification de la signature release (clé jetable) |
| Android - APK release | manuel     | APK release signé avec votre clé + Release GitHub |
| Android - créer la clé | manuel (1 fois) | génère la clé de signature dans les secrets |

## Développement local (optionnel)

Possible sans Docker : voir les README de [`backend/`](backend/README.md)
(PostgreSQL installé sur le PC) et [`admin/`](admin/README.md) (Node.js 22.12+).
