# Android - App GPS Tracker (Java + XML)

- minSdk 26 (Android 8.0), targetSdk 35
- Langues : **français** (par défaut) et **arabe** (mise en page de droite à gauche)
- **Connexion** → `POST /auth/login` → token JWT gardé **chiffré** sur le téléphone
- **Mes véhicules** → nom + rôle (`GET /auth/me`) et liste (`GET /vehicles`),
  tirer vers le bas pour recharger, menu ⋮ → Se déconnecter
- **Carte** (osmdroid / OpenStreetMap, **sans clé API**) :
  - trajet du jour en bleu (`GET /vehicles/{id}/history?date=aujourd'hui`)
  - position actuelle (`GET /vehicles/{id}/position`), rafraîchie toutes les **30 s**
  - état (en mouvement / à l'arrêt), heure de la dernière position, distance du jour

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
│   ├── VehicleApi.java          # /vehicles, /position, /history
│   └── model/                   # LoginRequest, TokenResponse, UserResponse, Vehicle, Position...
├── auth/TokenManager.java       # token chiffré (Android Keystore, AES-GCM) + expiration
├── ui/
│   ├── LoginActivity.java       # écran de connexion (écran de démarrage)
│   ├── MainActivity.java        # liste des véhicules
│   ├── VehicleAdapter.java      # une carte par véhicule dans la liste
│   ├── MapActivity.java         # carte : position + trajet du jour
│   └── LanguageHelper.java      # choix de la langue (français / arabe)
└── util/
    ├── LoginValidator.java      # vérification du formulaire (testée avec JUnit)
    └── PositionFormatter.java   # heure, vitesse, distance (testée avec JUnit)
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

## Langues (français / العربية)

- Choix de la langue : bouton **Langue** sur l'écran de connexion, ou icône 🌐 en haut
  de « Mes véhicules ». Options : langue du téléphone, Français, العربية.
- Le choix est gardé au redémarrage. Sur Android 13+, il apparaît aussi dans
  Paramètres → Applications → GPS Tracker → Langue.
- En arabe, Android inverse la mise en page (RTL). L'email, le mot de passe et les
  plaques restent écrits de gauche à droite. Les chiffres restent latins (usage marocain).

Fichiers :

| Fichier                              | Contenu                     |
|--------------------------------------|-----------------------------|
| `res/values/strings.xml`             | textes en français          |
| `res/values-ar/strings.xml`          | textes en arabe             |
| `ui/LanguageHelper.java`             | fenêtre de choix de langue  |

**Ajouter un texte** : l'ajouter dans les DEUX fichiers `strings.xml`.
Le test `TranslationsTest` fait échouer le build si une traduction manque
ou si les paramètres (`%1$s`, `%d`...) diffèrent.

## Carte : à savoir

- Les tuiles viennent des serveurs OpenStreetMap (usage raisonnable, OK pour le
  développement). Pour une app publiée avec beaucoup d'utilisateurs, prévoir un
  fournisseur de tuiles dédié (MapTiler, Stadia...) : une ligne à changer dans `MapActivity`.
- La « date du jour » est celle du téléphone. Le backend utilise `Africa/Casablanca` :
  même jour tant que le téléphone est réglé à l'heure du Maroc.

## Comptes de test (après `python seed.py` côté backend)

`admin@example.com` / `Admin123!` — `client@example.com` / `Client123!`
