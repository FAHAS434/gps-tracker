# Admin - Back-office React (Vite)

Interface web réservée aux **administrateurs** :

- Connexion (`POST /auth/login` puis `GET /auth/me`) : un compte **client est refusé**
- **Clients** : liste (avec nombre de véhicules), création, modification (nom, email,
  nouveau mot de passe) et suppression (`/users`)
- **Véhicules** : liste avec nom du client, filtre par client, création, modification
  (dont changement de client et **limite de vitesse** pour les alertes) et suppression (`/vehicles`)
- **Demandes** : demandes d'ajout de véhicule des clients (en attente / traitées / toutes),
  « Créer le véhicule » (formulaire pré-rempli) et « Marquer comme traitée »
- **Rapports** : kilométrage jour par jour d'un véhicule pour un mois, **export PDF**
- **Mon compte** : changer son mot de passe (mot de passe actuel exigé)
- Toute suppression demande une **confirmation**. Supprimer un client supprime aussi ses véhicules.

La session (token JWT) est gardée dans le navigateur jusqu'à son expiration (60 min par défaut).

## Prérequis

- **Node.js 22.12 ou plus récent** (https://nodejs.org, version LTS) — vérifier avec `node -v`
- Le backend lancé sur http://localhost:8000 (voir `backend/README.md`)

## Installation (PowerShell, depuis le dossier `admin`)

```powershell
npm install
```

```powershell
Copy-Item .env.example .env
```

`.env` contient l'adresse de l'API : `VITE_API_URL=http://localhost:8000`

## Lancer en développement

```powershell
npm run dev
```

Ouvrir http://localhost:5173 et se connecter avec `admin@example.com` / `Admin123!`
(comptes créés par `python seed.py` dans `backend`).

> Le port 5173 est celui autorisé par le CORS du backend (`CORS_ORIGINS` dans `backend\.env`).

## Tests et build

```powershell
npm test
```

```powershell
npm run build
```

Résultat attendu : `44 passed`, puis le site prêt à déployer dans `dist/`.

## Structure

```
src/
├── main.jsx               # point d'entrée (Router + AuthProvider)
├── App.jsx                # routes : /login, /clients, /vehicles
├── config.js              # URL de l'API (VITE_API_URL)
├── api.js                 # appels HTTP + messages d'erreur lisibles
├── auth.jsx               # connexion admin, session, déconnexion auto sur 401
├── components/            # Layout (barre du haut), Alert, RowActions (modifier/supprimer)
├── pages/                 # LoginPage, ClientsPage, VehiclesPage
├── styles.css
└── test/                  # tests Vitest + Testing Library (fausse API)
```
