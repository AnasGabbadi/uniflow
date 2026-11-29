# Déploiement Kubernetes (Minikube)

Manifestes pour faire tourner le back-end UniFlow et sa base PostgreSQL dans un cluster Kubernetes local.

```
kubernetes/
├── namespace.yaml            Espace de noms "uniflow"
├── configmap.yaml            Configuration non sensible
├── secret.yaml.example       Modèle du Secret (identifiants de la base) - à copier en secret.yaml
├── app/
│   ├── deployment.yaml       Back-end Spring Boot
│   └── service.yaml          Service interne (ClusterIP) du back-end
└── postgres/
    ├── statefulset.yaml      PostgreSQL avec disque persistant
    └── service.yaml          Service headless "postgres"
```

## Prérequis

| Outil | Remarque |
|---|---|
| Docker Desktop (ou Docker Engine) | Doit être lancé. Sert de pilote à Minikube et à la construction de l'image |
| Minikube | https://minikube.sigs.k8s.io/docs/start/ |
| kubectl | https://kubernetes.io/docs/tasks/tools/ |
| 4 Go de RAM et 2 CPU libres | Pour le cluster local |

Vérifier : `minikube version` et `kubectl version --client`.

## Commandes

Depuis la racine du dépôt.

```bash
# 1. Démarrer le cluster local
minikube start --driver=docker --cpus=2 --memory=4096
kubectl get nodes                     # le nœud "minikube" doit être Ready

# 2. Construire l'image du back-end et la charger dans Minikube
docker build -t uniflow:latest ./backend
minikube image load uniflow:latest

# 3. Créer l'espace de noms
kubectl apply -f kubernetes/namespace.yaml

# 4. Créer le Secret à partir du modèle (changer le mot de passe dans secret.yaml)
cp kubernetes/secret.yaml.example kubernetes/secret.yaml     # PowerShell : Copy-Item
kubectl apply -f kubernetes/secret.yaml

# 5. ConfigMap, base de données puis application
kubectl apply -f kubernetes/configmap.yaml
kubectl apply -f kubernetes/postgres/
kubectl apply -f kubernetes/app/

# 6. Vérifier
kubectl get pods -n uniflow           # postgres-0 puis uniflow-backend : Running / 1/1
kubectl logs -n uniflow deploy/uniflow-backend --tail=30

# 7. Tester l'API depuis le poste
kubectl port-forward -n uniflow svc/uniflow-backend 8080:8080
curl http://localhost:8080/api/formations      # dans un autre terminal
```

## Arrêt et nettoyage

```bash
kubectl delete namespace uniflow      # supprime tout, y compris les données de la base
minikube stop                         # met le cluster en pause (les données du cluster sont conservées)
minikube delete                       # supprime le cluster
```

## Problèmes fréquents

| Symptôme | Cause | Solution |
|---|---|---|
| `ErrImagePull` / `ImagePullBackOff` sur le back-end | L'image n'est pas dans Minikube | Refaire l'étape 2 (`minikube image load`) |
| `CreateContainerConfigError` | Le Secret ou la ConfigMap n'existe pas encore | Appliquer les étapes 4 et 5 |
| Back-end en `CrashLoopBackOff` | Base pas prête ou mauvais identifiants | `kubectl logs -n uniflow deploy/uniflow-backend` |
| `postgres-0` en `Pending` | Volume non créé | `kubectl get pvc -n uniflow` ; vérifier que Minikube a sa classe de stockage `standard` |
