# GPS Tracker (monorepo)

| Dossier    | Contenu                                   |
|------------|-------------------------------------------|
| `backend/` | API FastAPI (voir `backend/README.md`)    |
| `admin/`   | Back-office React (voir `admin/README.md`) |
| `android/` | App Android Java/XML (voir `android/README.md`) |
| `infra/`   | Docker Compose : PostgreSQL 16 + Traccar  |

## Démarrer l'infrastructure

```bash
cd infra
cp .env.example .env      # puis modifier le mot de passe dans .env
docker compose up -d
```

Vérifier : `docker compose ps` puis ouvrir http://localhost:8082
(au premier accès, Traccar demande de créer le compte administrateur).

Voir les logs Traccar : `docker compose logs -f traccar`

## Arrêter

```bash
docker compose down        # arrête (les données sont conservées)
docker compose down -v     # arrête ET supprime les données (attention !)
```

## Ports

| Port | Usage                                   |
|------|-----------------------------------------|
| 8082 | Interface web Traccar                   |
| 5055 | Protocole OsmAnd (app Traccar Client)   |
| 5023 | Protocole GT06 (traceurs GPS matériels) |

Test rapide OsmAnd (remplacer `123456` par l'identifiant d'un appareil créé dans Traccar) :

```bash
curl "http://localhost:5055/?id=123456&lat=33.5731&lon=-7.5898&timestamp=$(date +%s)"
```
