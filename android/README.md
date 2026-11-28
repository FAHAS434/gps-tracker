# Android - App GPS Tracker (Java + XML)

- minSdk 26 (Android 8.0), targetSdk 35
- Langues : **français** (par défaut) et **arabe** (mise en page de droite à gauche)
- **Espace admin** (menu ⋮ → Espace admin, **visible uniquement pour un compte admin** ;
  chaque écran revérifie le rôle auprès du serveur, qui refuse de toute façon un client) :
  - **Clients** : liste, créer, modifier (nom, téléphone, email, mot de passe)
  - **Véhicules** : créer, modifier, lier à un client (marque, modèle, immatriculation, IMEI,
    limite de vitesse) ; **scanner l'IMEI** (code-barres / QR de l'étiquette, bibliothèque ZXing,
    sans Google Play Services) ou saisie manuelle ; chiffre de contrôle de l'IMEI vérifié
  - **Demandes d'ajout** : « Créer le véhicule » (formulaire pré-rempli, demande marquée traitée
    automatiquement) et « Marquer comme traitée »
  - **Carte de la flotte** : tous les véhicules, 🟢 en ligne / 🟠 silencieux / 🔴 jamais émis
- **Mise à jour** : au démarrage, l'app interroge `GET /app/version` et propose de
  télécharger une version plus récente (Télécharger / Plus tard / Ignorer cette version)
- **Identité visuelle Fahmi Accessoires** : noir / jaune `#F2C200` / rouge ; icône adaptative
  « FA » en vecteur (`res/drawable/ic_launcher_foreground.xml`, `mipmap-anydpi-v26/`) ;
  écran de démarrage `SplashActivity` (logo + « par Fahmi Accessoires ») ; couleurs dans
  `res/values/colors.xml`
- **Mode démo** (bouton « Essayer la démo » sur l'écran de connexion) : **sans serveur**,
  au choix **Client démo** ou **Admin démo** (espace admin complet : 2 clients, 4 véhicules dont un
  boîtier qui n'émet pas) ; véhicules simulés autour de Casablanca (carte, historique, alertes, zones, moteur).
  Les trajets de démo suivent un **réseau routier simplifié de Casablanca** (boulevards, autoroute,
  feux rouges) : domicile → travail, missions, retour ; tracé approximatif, pas un vrai GPS.
  Bandeau orange « MODE DÉMO ». Menu ⋮ › Se déconnecter pour quitter. Le fond de carte
  (OpenStreetMap) demande quand même Internet.
- **Connexion** → `POST /auth/login` → token JWT gardé **chiffré** sur le téléphone
- **Mes véhicules** → nom + rôle (`GET /auth/me`) et liste (`GET /vehicles`),
  tirer vers le bas pour recharger, menu ⋮ → Se déconnecter
- **Ajouter un véhicule** (bouton sur « Mes véhicules ») : marque, modèle, immatriculation →
  demande enregistrée sur le serveur **et** message WhatsApp pré-rempli à l'atelier. Le client
  ne crée pas le véhicule lui-même. En mode démo : demande enregistrée dans la démo, aucun
  message envoyé à l'atelier (le message est seulement affiché).
- **Mon compte** (menu ⋮) : nom, email, rôle, changement du mot de passe
- **Contacter l'atelier** (menu ⋮ ou Mon compte) : appel ou WhatsApp.
  Numéro : `ApiConfig.WORKSHOP_PHONE` = **+212 668 476 689**
- **Alertes** (icône 🔔) : contact allumé, survitesse, batterie débranchée, zones ;
  les nouvelles sont marquées comme lues à l'ouverture
- **Carte** (osmdroid / OpenStreetMap, **sans clé API**) :
  - trajet du jour en bleu (`GET /vehicles/{id}/history?date=aujourd'hui`)
  - **panneau du bas qui glisse vers le haut** :
    - **Maintenant** (`GET /vehicles/{id}/status`, toutes les **30 s**) : en mouvement / à l'arrêt
      depuis combien de temps, **adresse**, vitesse, **contact ON/OFF**, dernière position
    - **Relecture** : bouton ▶/⏸ + curseur de temps ; la flèche avance sur la carte avec l'heure et la vitesse
    - **Aujourd'hui** (`GET /vehicles/{id}/trips?date=`) : km, temps de conduite, vitesse max, nombre d'arrêts
    - **Trajets du jour** : départ → arrivée (adresses), heures, durée, km ;
      **toucher un trajet = il s'affiche seul** sur la carte (départ 🟢, arrivée 🔴), « Toute la journée » pour revenir
    - **Boîtier** : batterie du véhicule et du boîtier, satellites GPS, signal GSM, dernière communication
      (« Non fourni par le boîtier » si Traccar ne donne pas la valeur)
    - **Écouter le véhicule** : visible seulement pour le **propriétaire** si le boîtier le supporte ;
      1re fois : texte légal + case à cocher obligatoire ; le boîtier appelle votre numéro ; bouton « Journal »
  - **Mode Garde** (anti-vol) : bouton ON/OFF dans le panneau ; si le contact s'allume ou si le
    véhicule bouge de plus de 100 m → alerte « Votre véhicule a démarré ! » avec **Voir sur la carte**,
    **Couper le moteur** (double confirmation, refusée > 5 km/h) et **Appeler l'atelier** ;
    notification **push même app fermée** si Firebase est configuré
    ([guide pas à pas depuis le téléphone](../docs/notifications-firebase.md)) ; option alarme SMS du boîtier ;
    **Journal**. En démo : un démarrage est simulé 1 min après l'activation si le véhicule reste garé.
  - **vitesse** (menu ⋮ → Vitesse de la journée) : graphique 0 h → 24 h (toucher = valeur),
    vitesse max, **dépassements** de la limite en rouge, jours précédents ◀ ▶
  - **bilan** (en haut de l'écran Kilométrage) : jour / semaine / mois comparés à la période précédente ;
    **consommation** réglable (L/100 km + prix du litre) → litres et coût en DH par jour et par mois
  - **zones** : appui long sur la carte → nom + rayon ; toucher une zone (ou menu ⋮ → Zones)
    pour la supprimer ; alerte à l'entrée et à la sortie
  - **coupure moteur** : bouton avec **double confirmation** ; refusée par le serveur si le
    véhicule roule (> 5 km/h) ; « Rétablir le moteur » ensuite
  - **kilométrage** (menu ⋮ → Kilométrage) : km et temps de conduite par mois de l'année,
    toucher un mois pour le détail jour par jour
  - **partage** (icône de partage) : lien valable 1, 4, 8 ou 24 h envoyé sur WhatsApp
    (WhatsApp Business ou menu de partage Android si WhatsApp n'est pas installé)

## Changer l'URL de l'API

**Sans recompiler (dans l'app)** : écran de connexion → **appui long sur le titre
« GPS Tracker »** → saisir l'adresse → Enregistrer. Le bouton « Par défaut » revient
à la valeur d'`ApiConfig`. Changer de serveur déconnecte l'utilisateur.

**Valeur par défaut** : `app/src/main/java/com/gpstracker/app/config/ApiConfig.java`

| Cas                            | Adresse                                   |
|--------------------------------|-------------------------------------------|
| Render (défaut)                | `https://gps-tracker-api.onrender.com/`   |
| Émulateur Android Studio       | `http://10.0.2.2:8000/`                   |
| Téléphone réel + PC, même Wi-Fi| `http://192.168.1.XX:8000/`               |

> Délai réseau : 60 s. Sur le plan gratuit de Render, le serveur dort après 15 min
> sans visite : le premier appel peut prendre ~50 s.
>
> HTTP en clair (`http://`) est autorisé **uniquement en debug**. La version release exige HTTPS.

## Structure

```
app/src/main/java/com/gpstracker/app/
├── config/
│   ├── ApiConfig.java           # URL par défaut de l'API
│   └── ServerConfig.java        # URL choisie dans l'app (réglage caché)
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
│   ├── MapActivity.java         # écran véhicule : carte + panneau (maintenant, trajets, relecture, boîtier)
│   ├── TripAdapter.java         # liste des trajets du jour
│   ├── LanguageHelper.java      # choix de la langue (français / arabe)
│   └── ServerDialog.java        # fenêtre cachée : adresse du serveur
├── demo/                        # mode démo : faux serveur intégré (intercepteur OkHttp)
│   ├── DemoSimulation.java      # positions simulées (même logique que le backend)
│   ├── DemoBackend.java         # répond aux routes de l'API (testé avec JUnit)
│   ├── DemoInterceptor.java     # branche DemoBackend sur Retrofit
│   └── DemoMode.java, DemoBanner.java
└── util/
    ├── LoginValidator.java      # vérification du formulaire (testée avec JUnit)
    ├── PositionFormatter.java   # heure, vitesse, distance (testée avec JUnit)
    └── ServerUrl.java           # vérification de l'adresse du serveur (testée)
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
