# Déploiement Docker : construire, lancer et diagnostiquer (IP-63)

Ce guide décrit comment construire et lancer UniFlow avec Docker Compose, comment vérifier que tout fonctionne, et comment diagnostiquer les pannes les plus courantes.

## 1. Prérequis

- Docker Desktop **démarré** (l'icône de la baleine ne doit pas afficher « starting »).
- Un fichier `.env` à la racine du dépôt (il n'est jamais versionné) :

```bash
copy .env.example .env      # cmd (Linux / Git Bash : cp .env.example .env)
notepad .env                # remplacer les deux "change_me"
```

`POSTGRES_PASSWORD` et `DB_PASSWORD` doivent avoir **la même valeur**, de même que `POSTGRES_USER` et `DB_USERNAME`.
Dans `DB_URL`, l'hôte est `db` (nom du service Compose), pas `localhost`.

## 2. Construire l'image

```bash
docker compose config --quiet     # vérifie compose.yaml et les variables du .env (aucune sortie = OK)
docker compose build app          # build multi-étapes : Maven, puis JRE alpine
docker images uniflow             # l'image uniflow:latest doit apparaître
```

## 3. Lancer

```bash
docker compose up -d --build
docker compose ps
```

Trois services doivent être `running` : `db` (healthy), `app` et `frontend`. L'API met 30 à 60 secondes à démarrer (Flyway applique les migrations au premier lancement).

## 4. Vérifier

| Vérification | Commande ou URL | Résultat attendu |
|---|---|---|
| Santé de l'API | `curl http://localhost:8080/actuator/health` | `{"status":"UP"}` |
| Données | `curl http://localhost:8080/api/formations` | `200` et une liste JSON |
| Documentation | http://localhost:8080/swagger-ui.html | page Swagger UI |
| Front-end | http://localhost:4200 | l'application s'affiche |
| Migrations | `docker compose logs app` | lignes Flyway « Successfully applied » |
| Base | `docker compose exec db psql -U uniflow -d uniflow -c "\dt"` | tables `etudiant`, `formation`, `inscription` |

## 5. Arrêter

```bash
docker compose down        # arrête et supprime les conteneurs, GARDE les données (volume db-data)
docker compose down -v     # supprime aussi le volume : toutes les données sont perdues
```

## 6. Diagnostiquer une panne

Méthode en quatre commandes, dans cet ordre :

```bash
docker compose ps                  # quel service est arrêté, en redémarrage (Restarting) ou unhealthy ?
docker compose logs --tail 100 app # dernières lignes de l'API (idem avec db ou frontend)
docker compose config              # valeurs réellement lues dans le .env (attention : affiche les mots de passe)
docker inspect --format "{{json .State.Health}}" uniflow-db-1   # détail du healthcheck de la base
```

| Symptôme | Cause probable | Comment le confirmer | Correction |
|---|---|---|---|
| `required variable POSTGRES_PASSWORD is missing a value` (ou `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`) au `docker compose up` | Fichier `.env` absent ou variable vide | `dir .env` ; ouvrir le fichier | `copy .env.example .env` puis remplir les valeurs |
| `failed to connect to the docker API ... daemon is running` | Docker Desktop n'est pas lancé | `docker version` | Démarrer Docker Desktop et attendre qu'il soit prêt |
| `Bind for 0.0.0.0:8080 failed: port is already allocated` | Le port est déjà utilisé par un autre programme ou conteneur | `docker ps` et `netstat -ano \| findstr :8080` | Arrêter l'autre programme, ou mettre `APP_PORT=8081` dans `.env` |
| `app` en `Restarting` et `FATAL: password authentication failed for user "uniflow"` dans les logs | `DB_PASSWORD` différent du mot de passe avec lequel la base a été créée | `docker compose logs app` | Rétablir le même mot de passe dans `.env`, ou repartir d'une base vide : `docker compose down -v` puis `up` |
| `Connection to localhost:5432 refused` dans les logs de l'API | `DB_URL` pointe vers `localhost` au lieu de `db` | `docker compose logs app` | `DB_URL=jdbc:postgresql://db:5432/uniflow` |
| `db` reste `unhealthy` et `app` ne démarre pas | La base ne démarre pas (volume corrompu, mot de passe invalide) | `docker compose logs db` | Corriger la cause indiquée dans les logs ; en dernier recours `docker compose down -v` |
| `Migration checksum mismatch for migration version 2` dans les logs de l'API | Une migration Flyway a été modifiée **après** avoir été appliquée sur votre base locale | `docker compose logs app` | Ne jamais modifier une migration déjà fusionnée. En local : `docker compose down -v` puis `up` |
| L'API répond `Connection refused` juste après `up` | Elle démarre encore | `docker compose logs -f app` | Attendre le message `Started UniflowApplication` |

## 7. Preuves à joindre au ticket Jira

Captures d'écran à ajouter dans `docs/evidence/` (préfixe `ip-63-`) et au ticket :

1. `docker compose build app` terminé avec succès.
2. `docker compose ps` avec les trois services démarrés.
3. `curl http://localhost:8080/actuator/health` avec `UP`.
4. La page Swagger UI.
5. Une panne diagnostiquée : le message d'erreur, puis la correction (voir `docs/incidents-simules.md`).
