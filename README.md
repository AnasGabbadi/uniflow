# UniFlow

[![CI](https://github.com/AnasGabbadi/uniflow/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/AnasGabbadi/uniflow/actions/workflows/ci.yml)
[![Image Security](https://github.com/AnasGabbadi/uniflow/actions/workflows/image-security.yml/badge.svg?branch=develop)](https://github.com/AnasGabbadi/uniflow/actions/workflows/image-security.yml)
[![Quality Gate](https://sonarcloud.io/api/project_badges/measure?project=AnasGabbadi_uniflow&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=AnasGabbadi_uniflow)

Application de gestion des **étudiants**, des **formations** et des **inscriptions**, réalisée dans le cadre du projet final DevOps (ISGA, 5ISI).
L'objectif est de livrer une application fonctionnelle **et** une chaîne DevOps complète et reproductible : Git, CI/CD, qualité, sécurité des images, Docker et Kubernetes.

| | |
|---|---|
| Équipe | Anas Gabbadi (Scrum Master), Rida Akchach, Nouhayla Hajjaji, Youssef El Azami El Hassani |
| Gestion de projet | Jira, espace **IP**, 4 sprints d'une semaine |
| Versions | v0.1.0 → v0.4.0, une release par sprint ([Releases](https://github.com/AnasGabbadi/uniflow/releases)) |

---

## Sommaire
1. [Architecture](#architecture)
2. [Stack technique](#stack-technique)
3. [Structure du dépôt](#structure-du-dépôt)
4. [Prérequis](#prérequis)
5. [Lancer l'application avec Docker Compose](#lancer-lapplication-avec-docker-compose)
6. [Déployer sur Kubernetes (Minikube)](#déployer-sur-kubernetes-minikube)
7. [Tests et qualité](#tests-et-qualité)
8. [Chaîne CI/CD](#chaîne-cicd)
9. [Aide-mémoire pour la démonstration](#aide-mémoire-pour-la-démonstration)
10. [Problèmes fréquents](#problèmes-fréquents)
11. [Règles de travail](#règles-de-travail)
12. [Documentation](#documentation)

---

## Architecture

```
Navigateur
   │  http://localhost:4200 (Compose)  ·  port-forward / NodePort (Kubernetes)
   ▼
┌───────────────────────────┐
│ Front-end Angular          │  Nginx 1.30 non root (port 8080)
│ /healthz · en-têtes sécu   │  relaie /api vers l'API (pas de CORS)
└────────────┬──────────────┘
             │ /api/**
             ▼
┌───────────────────────────┐
│ API Spring Boot (Java 21)  │  port 8080 · /actuator/health
│ JPA · Flyway · Problem     │  2 réplicas sur Kubernetes
│ Details (RFC 9457)         │
└────────────┬──────────────┘
             ▼
┌───────────────────────────┐
│ PostgreSQL 16              │  volume Docker / StatefulSet + PVC
└───────────────────────────┘
```

Le front appelle toujours `/api` en relatif : le proxy Angular (développement) puis Nginx (Docker et Kubernetes) relaient vers l'API. Aucun réglage CORS n'est nécessaire.

## Stack technique

| Besoin | Technologie |
|---|---|
| Back-end | Java 21, Spring Boot (Web, Data JPA, Validation, Actuator), Maven Wrapper |
| Base de données | PostgreSQL 16, migrations Flyway |
| Front-end | Angular (standalone, signals), SCSS, Nginx |
| Tests | JUnit 5, Mockito, MockMvc, Testcontainers, JaCoCo, Vitest, Postman / Newman |
| Documentation de l'API | OpenAPI, Swagger UI |
| Qualité | SonarQube Cloud (Quality Gate : 80 % de couverture sur le nouveau code) |
| Sécurité des images | Trivy (la CI bloque toute faille CRITICAL) |
| Conteneurisation | Docker multi-stage, Docker Compose |
| Registre | Docker Hub (images publiées après le scan) |
| Orchestration | Kubernetes local avec Minikube |
| CI/CD | GitHub Actions |
| Gestion de projet | Jira (Scrum) |

## Structure du dépôt

```
uniflow/
├── backend/                 # API Spring Boot (Dockerfile multi-stage, pom.xml, src/)
├── frontend/                # Application Angular (Dockerfile Nginx, nginx/)
├── kubernetes/              # Manifestes Minikube (voir kubernetes/README.md)
│   ├── namespace.yaml
│   ├── configmap.yaml
│   ├── postgres/            # StatefulSet + Service
│   ├── app/                 # Deployment + Service de l'API
│   └── frontend/            # Deployment + Service du front
├── scripts/
│   ├── verify-persistence.sh    # Preuve de persistance des données (Compose)
│   └── k8s-scaling-demo.sh      # Démo de scaling et de résilience (Kubernetes)
├── docs/
│   ├── requirements.md      # Exigences fonctionnelles et règles métier
│   ├── api-contract.md      # Contrat d'API REST
│   ├── api-tests/           # Collection Postman, rapport Newman, registre des écarts
│   ├── tests.md             # Stratégie de test
│   ├── persistence.md       # Persistance des données
│   ├── git-workflow.md      # Workflow Git, revues, releases
│   ├── definition-of-done.md
│   ├── uml/ · data-model/   # Diagrammes
│   └── evidence/            # Preuves par ticket (captures, sorties de commandes)
├── .github/                 # Workflows CI (ci.yml, image-security.yml) et modèle de PR
├── compose.yaml             # PostgreSQL + API + front
├── .env.example             # Modèle des variables d'environnement
└── README.md
```

## Prérequis

| Outil | Version | Vérification | Utile pour |
|---|---|---|---|
| Git | récent | `git --version` | tout |
| Docker Desktop | récent, **lancé**, 8 Go de mémoire conseillés | `docker --version` | Compose, tests, Minikube |
| Minikube | 1.39 ou plus récent | `minikube version` | Kubernetes |
| kubectl | récent | `kubectl version --client` | Kubernetes |
| JDK | 21 ou plus récent | `java -version` | développer le back-end hors Docker |
| Node.js | 20.19 ou plus récent | `node -v` | développer le front-end |

Maven n'a pas besoin d'être installé : le projet utilise le Maven Wrapper (`./mvnw`).
Sous Windows, utilisez **Git Bash** pour toutes les commandes.

> **Installer Minikube sous Windows** : `winget install Kubernetes.minikube` dans PowerShell, puis **rouvrez le terminal**.
> Si la commande reste introuvable, ajoutez `C:\Program Files\Kubernetes\Minikube` au PATH de votre utilisateur.

---

## Lancer l'application avec Docker Compose

### 1. Récupérer le projet

```bash
git clone https://github.com/AnasGabbadi/uniflow.git
cd uniflow
```

### 2. Configurer l'environnement

```bash
cp .env.example .env
```

Dans `.env`, remplacez les deux `change_me` par **le même** mot de passe (`POSTGRES_PASSWORD` et `DB_PASSWORD`).
Le fichier `.env` est ignoré par Git : il ne doit jamais être commité.

| Variable | Obligatoire | Rôle |
|---|---|---|
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | oui | Création de la base PostgreSQL |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | oui | Connexion de l'API à la base (hôte `db` dans Docker, jamais `localhost`) |
| `SERVER_PORT` | non (`8080`) | Port de l'API dans le conteneur |
| `APP_PORT` | non (`8080`) | Port de l'API sur votre PC |
| `APP_IMAGE` | non (`uniflow:latest`) | Nom de l'image Docker de l'API |
| `FRONTEND_PORT` | non (`4200`) | Port du front-end sur votre PC |

### 3. Lancer toute l'application

```bash
docker compose up --build -d
docker compose ps            # db : healthy, app : Up, frontend : Up
```

| Service | Adresse | Vérification |
|---|---|---|
| Front-end | http://localhost:4200 | La page UniFlow s'affiche |
| API | http://localhost:8080 | http://localhost:8080/actuator/health → `{"status":"UP"}` |
| Swagger UI | http://localhost:8080/swagger-ui/index.html | La documentation de l'API s'affiche |
| Base PostgreSQL | non exposée | `docker compose ps` affiche `db` en `healthy` |

| Action | Commande |
|---|---|
| Voir les logs d'un service | `docker compose logs -f app` (ou `frontend`, `db`) |
| Arrêter (données conservées) | `docker compose down` |
| Prouver la persistance des données | `./scripts/verify-persistence.sh` |
| Tout réinitialiser (**supprime la base**) | `docker compose down -v` |

### Développer le front-end avec rechargement automatique

```bash
docker compose up -d db app       # base + API seulement
cd frontend
npm install
npm start                         # http://localhost:4200, /api relayé par proxy.conf.json
```

Arrêtez d'abord le conteneur `frontend` s'il tourne (`docker compose stop frontend`), car il utilise le même port.

### Développer le back-end hors Docker

```bash
docker compose up -d db
cd backend
DB_URL=jdbc:postgresql://localhost:5432/uniflow DB_PASSWORD=<votre mot de passe> ./mvnw spring-boot:run
```

> La base n'est pas exposée par défaut. Pour y accéder depuis votre PC, ajoutez temporairement `ports: ["5432:5432"]` au service `db`, sans le commiter.

---

## Déployer sur Kubernetes (Minikube)

Le guide détaillé (configuration, dépannage) se trouve dans [kubernetes/README.md](kubernetes/README.md). Résumé :

### 1. Démarrer le cluster

```bash
minikube start --driver=docker --cpus=2 --memory=4096
kubectl wait --for=condition=Ready node/minikube --timeout=180s
```

> Le **premier** démarrage télécharge environ 1,3 Go : comptez plus de 10 minutes.
> Les options `--cpus` et `--memory` ne s'appliquent qu'à la création du profil. Un `minikube start` ultérieur réutilise le profil existant.

### 2. Construire les images et les charger dans Minikube

```bash
docker build -t uniflow:latest ./backend
docker build -t uniflow-frontend:latest ./frontend
minikube image load uniflow:latest
minikube image load uniflow-frontend:latest
```

### 3. Appliquer les manifestes, dans cet ordre

```bash
kubectl apply -f kubernetes/namespace.yaml
./kubernetes/create-secret.sh             # crée le Secret depuis .env, sans afficher les valeurs
kubectl apply -f kubernetes/configmap.yaml
kubectl apply -f kubernetes/postgres/
kubectl apply -f kubernetes/app/
kubectl apply -f kubernetes/frontend/     # toujours en dernier : Nginx doit trouver le Service uniflow-backend

kubectl rollout status deployment/uniflow-backend -n uniflow
kubectl rollout status deployment/uniflow-frontend -n uniflow
kubectl get pods,svc -n uniflow
```

Résultat attendu : `postgres-0` 1/1, **2 Pods** `uniflow-backend` Ready, 1 Pod `uniflow-frontend` Ready.

### 4. Ouvrir l'application

```bash
kubectl port-forward -n uniflow svc/uniflow-frontend 8081:80
```

Ouvrez http://localhost:8081. On évite le port 8080, déjà utilisé par l'API Compose si elle tourne.

### Exploitation

| Action | Commande |
|---|---|
| État des ressources | `kubectl get all -n uniflow` |
| Logs de l'API | `kubectl logs -n uniflow deployment/uniflow-backend -c <conteneur>` |
| Détail d'un Pod (probes, événements) | `kubectl describe pod <nom> -n uniflow` |
| Scaler l'API | `kubectl scale deployment/uniflow-backend -n uniflow --replicas=3` |
| Démo de scaling et de résilience | `./scripts/k8s-scaling-demo.sh` |
| Mettre à jour l'image (rolling update) | `kubectl set image deployment/uniflow-backend -n uniflow <conteneur>=uniflow:<version>` |
| Suivre la mise à jour | `kubectl rollout status deployment/uniflow-backend -n uniflow` |
| Revenir à la version précédente | `kubectl rollout undo deployment/uniflow-backend -n uniflow` |
| Historique des versions | `kubectl rollout history deployment/uniflow-backend -n uniflow` |

**Points forts du déploiement**
- API en **2 réplicas** : la suppression d'un Pod sous trafic n'a causé aucune erreur (120 requêtes sur 120 réussies).
- Probes de démarrage, de disponibilité et de vivacité sur les endpoints Actuator de l'API.
- Front sans root, système de fichiers en lecture seule, route `/healthz`, en-têtes de sécurité.
- Rolling update sans interruption, et rollback en une commande.
- Configuration par ConfigMap et Secret : aucun secret dans les manifestes.

---

## Tests et qualité

| Action | Commande |
|---|---|
| Tests back-end + couverture JaCoCo (Docker Desktop lancé, pour Testcontainers) | `cd backend && ./mvnw clean verify` |
| Tests d'API de bout en bout seulement | `cd backend && ./mvnw test -Dtest='*ApiTest'` |
| Lint front-end | `cd frontend && npm run lint` |
| Format front-end | `cd frontend && npm run format:check` |
| Tests front-end + couverture | `cd frontend && npm run test:coverage` |
| Build front-end | `cd frontend && npm run build` |
| Collection Postman (API lancée) | `npx --yes newman run docs/api-tests/uniflow.postman_collection.json -e docs/api-tests/uniflow-local.postman_environment.json` |

| Indicateur | Valeur |
|---|---|
| Tests back-end | **327**, 0 échec, 0 ignoré (unitaires, MockMvc, intégration Testcontainers, tests d'API) |
| Tests front-end | **232**, couverture d'environ 93 % |
| Collection Postman | 74 requêtes, 123 assertions, 0 échec |
| Contrat d'API | tous les écarts relevés par les tests d'API sont corrigés ([registre](docs/api-tests/ecarts-contrat.md)) |

---

## Chaîne CI/CD

| Workflow | Déclencheur | Étapes |
|---|---|---|
| `ci.yml` | push et PR sur `main` et `develop` | **Back-end** : build, tests, JaCoCo, analyse SonarCloud · **Front-end** : `npm ci`, lint, format, tests, build |
| `image-security.yml` | PR et push sur `develop` et `main` | Construction des images de l'API et du front → **scan Trivy** (bloque toute faille CRITICAL) → publication sur Docker Hub (uniquement si les deux scans passent) |

Une PR ne peut être fusionnée que si :
- la CI back-end, la CI front-end et la Quality Gate SonarCloud sont vertes ;
- le scan Trivy passe ;
- au moins **un membre** a approuvé la PR (ruleset `main-develop` : PR obligatoire, pas de suppression ni de force push).

Les secrets (mot de passe de base pour la CI, token SonarCloud, identifiants Docker Hub) sont stockés dans **Settings → Secrets and variables → Actions**, jamais dans le code.

---

## Aide-mémoire pour la démonstration

```bash
# 0. Pré-requis : Docker Desktop lancé
cd ~/Desktop/5ISI/uniflow
git switch develop && git pull

# 1. Application avec Docker Compose
docker compose up --build -d
docker compose ps
curl -s http://localhost:8080/actuator/health      # {"status":"UP"}
# Front : http://localhost:4200   Swagger : http://localhost:8080/swagger-ui/index.html

# 2. Persistance des données
./scripts/verify-persistence.sh

# 3. Tests
(cd backend && ./mvnw clean verify)
(cd frontend && npm run test:coverage)

# 4. Kubernetes
minikube start
kubectl wait --for=condition=Ready node/minikube --timeout=180s
kubectl get all -n uniflow
kubectl port-forward -n uniflow svc/uniflow-frontend 8081:80     # http://localhost:8081 (Ctrl+C pour arrêter)

# 5. Scaling et résilience
./scripts/k8s-scaling-demo.sh

# 6. Rolling update et rollback
kubectl rollout history deployment/uniflow-backend -n uniflow
kubectl rollout undo deployment/uniflow-backend -n uniflow
kubectl rollout status deployment/uniflow-backend -n uniflow
```

---

## Problèmes fréquents

| Symptôme | Cause | Solution |
|---|---|---|
| `password authentication failed for user "uniflow"` | La base a été créée avec un ancien mot de passe (le volume le conserve) | Remettre le même mot de passe dans `POSTGRES_PASSWORD` et `DB_PASSWORD`, ou `docker compose down -v` (supprime les données) |
| `POSTGRES_PASSWORD manquant dans le fichier .env` | Fichier `.env` absent ou incomplet | `cp .env.example .env`, puis compléter |
| `Connection to localhost:5432 refused` dans les logs de l'API | `DB_URL` pointe vers `localhost` | `DB_URL=jdbc:postgresql://db:5432/uniflow` |
| `port is already allocated` sur 8080 ou 4200 | Un autre programme utilise le port | Changer `APP_PORT` ou `FRONTEND_PORT` dans `.env` |
| `502 Bad Gateway` sur `/api` | L'API n'est pas encore démarrée ou a planté | `docker compose logs app` |
| Tests back-end : erreur Testcontainers | Docker Desktop n'est pas lancé | Lancer Docker Desktop, puis relancer |
| `minikube` introuvable | Terminal ouvert avant l'installation | Rouvrir le terminal, vérifier le PATH |
| Nœud `NotReady` juste après `minikube start` | Le nœud démarre encore | `kubectl wait --for=condition=Ready node/minikube --timeout=180s` |
| Front en `CrashLoopBackOff` (« host not found in upstream ») | Le front a été appliqué avant le Service de l'API | Appliquer `kubernetes/app/`, puis `kubectl rollout restart deployment/uniflow-frontend -n uniflow` |
| Ancienne version après `minikube image load` | Même tag `latest` | `kubectl rollout restart deployment/<nom> -n uniflow` |
| `port-forward 8080` refusé | L'API Compose occupe le port 8080 | Utiliser un autre port local, par exemple `8081:80` |
| `./mvnw: Permission denied` | Droit d'exécution perdu sous Windows | `chmod +x backend/mvnw` |

---

## Règles de travail

- Workflow Git complet (cycle d'une fonctionnalité, revues, releases, hotfix) : [docs/git-workflow.md](docs/git-workflow.md)
- Définition de « terminé » : [docs/definition-of-done.md](docs/definition-of-done.md)

| Élément | Règle |
|---|---|
| Branches | `main` (versions livrées), `develop` (intégration), `feature/IP-<n>-<description>` depuis `develop`, `hotfix/IP-<n>-<description>` depuis `main` |
| Commits | `IP-<n> <type>: <message>`, avec les types `feat`, `fix`, `docs`, `test`, `build`, `ci`, `refactor`, `chore` |
| Pull Requests | Vers `develop` (sauf release et hotfix vers `main`), titre avec la clé Jira, une approbation, CI et Quality Gate vertes |
| Releases | Une par sprint : PR `develop` → `main` avec merge commit, tag annoté `vX.Y.Z` sur `main`, puis release GitHub |
| Sécurité | Aucun mot de passe, token ou fichier `.env` versionné |

## Documentation

| Document | Contenu |
|---|---|
| [docs/requirements.md](docs/requirements.md) | Périmètre, exigences fonctionnelles, règles métier |
| [docs/api-contract.md](docs/api-contract.md) | Contrat d'API REST et format des erreurs |
| [docs/tests.md](docs/tests.md) | Stratégie de test (back-end et front-end) |
| [docs/api-tests/](docs/api-tests/) | Collection Postman, rapport Newman, registre des écarts au contrat |
| [docs/persistence.md](docs/persistence.md) | Persistance des données et sa vérification |
| [kubernetes/README.md](kubernetes/README.md) | Déploiement Kubernetes détaillé, scaling, rolling update, monitoring, dépannage |
| [docs/evidence/](docs/evidence/) | Preuves par ticket (tests, CI, Trivy, Kubernetes) |