# Notifications push (Firebase) — à faire depuis le téléphone

Sans cette configuration, tout fonctionne quand même : l'alerte du **Mode Garde** s'affiche
dès que l'app est ouverte. Avec Firebase, elle arrive **même app fermée** (notification avec
les boutons « Voir sur la carte », « Couper le moteur », « Appeler l'atelier »).

Durée : 15 à 20 minutes. Navigateur conseillé : **Chrome**, menu ⋮ → cocher
**« Version pour ordinateur »** (la console Firebase est plus simple ainsi).

Il y a **2 sortes de clés** :

| Où | Quoi | Secret ? |
|---|---|---|
| GitHub (pour construire l'APK) | 4 identifiants de l'app Android Firebase | peu sensibles, mais on les met en secrets |
| Render (pour le serveur) | le fichier JSON du **compte de service** | **TRÈS secret** (permet d'envoyer des notifications) |

---

## Étape 1 — Créer le projet Firebase

1. Ouvrez **https://console.firebase.google.com** et connectez-vous avec votre compte Google.
2. **Créer un projet** (ou « Ajouter un projet ») → nom : `gps-tracker` → Continuer.
3. Google Analytics : **désactivez-le** (pas nécessaire) → **Créer le projet** → Continuer.

## Étape 2 — Ajouter l'app Android

1. Sur la page du projet, touchez l'icône **Android** (« Ajouter une application »).
2. **Nom du package Android** : `com.gpstracker.app` (exactement).
3. Surnom : `GPS Tracker` → **Enregistrer l'application**.
4. L'écran propose de télécharger `google-services.json` : vous pouvez le **passer**
   (bouton Suivant jusqu'à la fin). L'app n'en a pas besoin : on recopie 4 valeurs.

## Étape 3 — Noter les 4 identifiants de l'app

Roue dentée ⚙ (en haut à gauche) → **Paramètres du projet** → onglet **Général** :

| Valeur affichée dans Firebase | Exemple | Nom du secret GitHub |
|---|---|---|
| **ID du projet** | `gps-tracker-1a2b3` | `FIREBASE_PROJECT_ID` |
| **Numéro du projet** | `123456789012` | `FIREBASE_SENDER_ID` |
| **Clé API Web** | `AIzaSy...` | `FIREBASE_API_KEY` |
| Section « Vos applications » → **ID de l'application** | `1:123456789012:android:abc123...` | `FIREBASE_APP_ID` |

> Si « Clé API Web » est vide : ouvrez le fichier `google-services.json` (étape 2) avec
> l'app Fichiers, la clé est dans `"current_key": "AIzaSy..."`.

## Étape 4 — Mettre les 4 identifiants dans GitHub

1. Ouvrez **https://github.com/FAHAS434/gps-tracker** (version ordinateur).
2. **Settings** → **Secrets and variables** → **Actions** → **New repository secret**.
3. Créez les 4 secrets (nom exact, valeur copiée depuis Firebase) :
   `FIREBASE_APP_ID`, `FIREBASE_API_KEY`, `FIREBASE_PROJECT_ID`, `FIREBASE_SENDER_ID`.

## Étape 5 — Clé du serveur (compte de service) dans Render

1. Firebase → ⚙ **Paramètres du projet** → onglet **Comptes de service**.
2. **Générer une nouvelle clé privée** → **Générer la clé** : un fichier `.json` est téléchargé.
3. Ouvrez ce fichier avec l'app **Fichiers** (ou un éditeur de texte), **Tout sélectionner** → **Copier**.
4. Ouvrez **https://dashboard.render.com** → votre service API → **Environment** →
   **Add Environment Variable** :
   - Key : `FCM_SERVICE_ACCOUNT_JSON`
   - Value : **collez tout le contenu** du fichier (de `{` jusqu'à `}`)
   - **Save Changes** (Render redémarre le serveur).
5. **Supprimez ensuite le fichier `.json` du téléphone** (Téléchargements). Ne l'envoyez
   jamais par WhatsApp / email et ne le mettez jamais dans GitHub.

Vérification : Firebase → ⚙ → onglet **Cloud Messaging** → « API Firebase Cloud Messaging
(V1) » doit être **Activée** (c'est le cas par défaut pour un nouveau projet).

## Étape 6 — Reconstruire et installer l'APK

1. GitHub → onglet **Actions** → **Android - APK release** → **Run workflow**.
2. Quand c'est vert : onglet **Releases** → téléchargez le nouvel APK → installez-le.
3. Ouvrez l'app, connectez-vous, **acceptez les notifications** quand Android le demande.

## Étape 7 — Tester

1. Garez le véhicule, contact coupé → écran véhicule → **Mode Garde : OFF** → **Activer**.
2. Fermez l'app. Allumez le contact (ou faites bouger le véhicule de plus de 100 m).
3. En moins d'une minute environ : notification **« Votre véhicule a démarré ! »**.
4. Dans l'app, **Mode Garde → Journal** : la ligne « Déclenchement » indique
   « Notification envoyée à 1 téléphone(s) ».

Si rien n'arrive :
- Journal « Aucune notification push » → la clé Render (étape 5) manque ou est mal collée.
- Réglages Android → Applis → GPS Tracker → **Notifications autorisées** et
  **Batterie : sans restriction** (Xiaomi, Huawei, Oppo… bloquent parfois les applis fermées).
- Une app **arrêtée de force** (« Forcer l'arrêt ») ne reçoit rien tant qu'on ne l'a pas rouverte :
  c'est une règle d'Android.
