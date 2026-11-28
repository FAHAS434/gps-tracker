# Android - App GPS Tracker (Java + XML)

- minSdk 26 (Android 8.0), targetSdk 35
- Écran de connexion → `POST /auth/login` → token JWT gardé **chiffré** sur le téléphone
- Écran principal → `GET /auth/me` avec le token (nom + rôle), bouton déconnexion

## Changer l'URL de l'API

Un seul fichier : `app/src/main/java/com/gpstracker/app/config/ApiConfig.java`

| Cas                            | `BASE_URL`                      |
|--------------------------------|---------------------------------|
| Émulateur Android Studio       | `http://10.0.2.2:8000/` (défaut)|
| Téléphone réel, même Wi-Fi     | `http://192.168.1.XX:8000/`     |
| Production                     | `https://api.mon-domaine.com/`  |

Pour un téléphone réel : trouver l'IP du PC avec `ipconfig`, puis lancer l'API avec
`uvicorn app.main:app --host 0.0.0.0` (et autoriser Python dans le pare-feu Windows).

> HTTP en clair est autorisé **uniquement en debug** (`src/debug/res/xml/network_security_config.xml`).
> La version release exige HTTPS.

## Structure

```
app/src/main/java/com/gpstracker/app/
├── config/ApiConfig.java        # URL de l'API (seul fichier à modifier)
├── api/
│   ├── ApiClient.java           # Retrofit + ajout automatique du token
│   ├── AuthApi.java             # /auth/login, /auth/me
│   └── model/                   # LoginRequest, TokenResponse, UserResponse
├── auth/TokenManager.java       # token chiffré (Android Keystore, AES-GCM) + expiration
├── ui/
│   ├── LoginActivity.java       # écran de connexion (écran de démarrage)
│   └── MainActivity.java        # écran après connexion
└── util/LoginValidator.java     # vérification du formulaire (testée avec JUnit)
```

## Récupérer l'APK sans rien installer

À chaque push sur `main` qui touche `android/`, GitHub Actions construit l'APK :
onglet **Actions** du dépôt → workflow **Android - APK debug** → dernier run →
section **Artifacts** → `gps-tracker-debug-apk` (fichier zip contenant `app-debug.apk`).

## Construire en local (optionnel)

Ouvrir le dossier `android/` dans Android Studio, ou en PowerShell :

```powershell
.\gradlew.bat assembleDebug
```

APK : `app\build\outputs\apk\debug\app-debug.apk`

Tests unitaires : `.\gradlew.bat testDebugUnitTest`

## Comptes de test (après `python seed.py` côté backend)

`admin@example.com` / `Admin123!` — `client@example.com` / `Client123!`
