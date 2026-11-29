# Déploiement Kubernetes — UniFlow

Déploiement local de l'API Spring Boot et de PostgreSQL avec Docker Desktop Kubernetes.

## 1. Prérequis

- Docker Desktop démarré.
- Kubernetes activé dans Docker Desktop.
- kubectl installé.
- Fichier `.env` à la racine contenant `DB_USERNAME` et `DB_PASSWORD`.

## 2. Vérifier Kubernetes

```powershell
kubectl config use-context docker-desktop
kubectl get nodes
```

Le nœud `docker-desktop` doit être `Ready`.

## 3. Construire l'image API

```powershell
docker build -t uniflow:latest ./backend
```

## 4. Créer le namespace et la configuration

```powershell
kubectl apply -f kubernetes/namespace.yaml
kubectl apply -f kubernetes/configmap.yaml
```

## 5. Créer le Secret

```powershell
.\kubernetes\create-secret.ps1
```

Le script utilise les variables `DB_USERNAME` et `DB_PASSWORD` du fichier `.env`. Ne jamais publier les mots de passe.

## 6. Déployer PostgreSQL et l'API

```powershell
kubectl apply -f kubernetes/postgres/
kubectl apply -f kubernetes/app/
```

## 7. Vérifier le déploiement

```powershell
kubectl get pods -n uniflow
kubectl get services -n uniflow
kubectl get pvc -n uniflow
kubectl logs -n uniflow deployment/uniflow-backend --tail=50
```

## 8. Accéder à l'API depuis le poste local

Dans un premier terminal :

```powershell
kubectl port-forward -n uniflow service/uniflow-backend 8081:8080
```

Dans un deuxième terminal :

```powershell
Invoke-WebRequest http://localhost:8081/actuator/health -UseBasicParsing
```

Résultat attendu : HTTP 200 et état `UP`.

## 9. Configuration

| Variable | Source |
|---|---|
| DB_URL | ConfigMap `uniflow-config` |
| SERVER_PORT | ConfigMap `uniflow-config` |
| POSTGRES_DB | ConfigMap `uniflow-config` |
| DB_USERNAME | Secret `uniflow-db-secret` |
| DB_PASSWORD | Secret `uniflow-db-secret` |

L'API se connecte à PostgreSQL via `jdbc:postgresql://postgres:5432/uniflow`.

## 10. Stockage persistant

PostgreSQL utilise un StatefulSet et un PersistentVolumeClaim nommé `donnees-postgres-0`.

```powershell
kubectl get statefulset,services,pvc -n uniflow
```

Attention : la suppression du PVC ou du namespace peut entraîner la perte des données.

## 11. Nettoyage

```powershell
kubectl delete namespace uniflow
```

Cette commande supprime toutes les ressources du projet dans ce namespace, y compris les données persistantes.