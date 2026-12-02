# IP-60 - Kubernetes Deployment

## 1. Objectif

Déployer une nouvelle version du backend UniFlow dans Kubernetes,
vérifier son fonctionnement et documenter la procédure de rollback.

## 2. Environnement

- Kubernetes : Docker Desktop
- Namespace : uniflow
- Deployment : uniflow-api
- Service : uniflow-api
- Port : 8080
- Base de données : PostgreSQL

## 3. Image déployée

Image Docker Hub :

```text
youssefcontainer/uniflow-backend:sha-1308eb69286f6a2f9d099d314ca17f44d01b4ca4
```

Ancienne image :

```text
uniflow:latest
```

Le tag SHA permet d'identifier précisément la version déployée.

## 4. Procédure de déploiement

Mettre à jour l'image :

```powershell
kubectl set image deployment/uniflow-api uniflow-api=youssefcontainer/uniflow-backend:sha-1308eb69286f6a2f9d099d314ca17f44d01b4ca4 -n uniflow
```

Vérifier le rollout :

```powershell
kubectl rollout status deployment/uniflow-api -n uniflow --timeout=120s
```

Vérifier l'image :

```powershell
kubectl get deployment uniflow-api -n uniflow -o jsonpath="{.spec.template.spec.containers[0].image}"
```

Vérifier les Pods :

```powershell
kubectl get pods -n uniflow
```

## 5. Tests effectués

### Documentation OpenAPI

```text
GET /v3/api-docs
HTTP 200 OK
```

### Liste des étudiants

```text
GET /api/etudiants
HTTP 200 OK
```

La réponse contient une liste d'étudiants au format JSON.

### Liste des formations

```text
GET /api/formations
HTTP 404 Not Found
```

La documentation OpenAPI de l'image déployée ne présentait que les routes Étudiants. Les routes Formations et Inscriptions étaient absentes.

Le code source local contient pourtant un contrôleur Formation. Cette différence doit faire l'objet d'une investigation distincte.

## 6. Procédure de rollback

L'ancienne image était :

```text
uniflow:latest
```

Pour revenir à la révision précédente :

```powershell
kubectl rollout undo deployment/uniflow-api -n uniflow
```

Vérifier le rollback :

```powershell
kubectl rollout status deployment/uniflow-api -n uniflow
```

Vérifier l'image restaurée :

```powershell
kubectl get deployment uniflow-api -n uniflow -o jsonpath="{.spec.template.spec.containers[0].image}"
```

Pour revenir à la nouvelle version SHA après un rollback :

```powershell
kubectl set image deployment/uniflow-api uniflow-api=youssefcontainer/uniflow-backend:sha-1308eb69286f6a2f9d099d314ca17f44d01b4ca4 -n uniflow
```

Puis :

```powershell
kubectl rollout status deployment/uniflow-api -n uniflow
```

## 7. Attention à la base de données

Pendant le démarrage de la nouvelle version, Flyway a appliqué la migration :

```text
V3 - ajouter description et dates formation
```

Le rollback Kubernetes ne restaure pas automatiquement le schéma PostgreSQL précédent.

Toute opération de rollback doit donc tenir compte de la compatibilité entre l'ancienne version de l'application et le schéma actuel de la base.

Aucune suppression de données PostgreSQL n'a été effectuée.

## 8. Résultat

- Image versionnée publiée sur Docker Hub.
- Nouvelle image déployée dans Kubernetes.
- Rollout vérifié avec succès.
- API Étudiants testée avec HTTP 200.
- Documentation OpenAPI testée avec HTTP 200.
- Procédure de rollback testée.
- Nouvelle image SHA réinstallée après le test de rollback.

Ticket Jira : IP-60.
