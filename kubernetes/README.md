# Déploiement Kubernetes (Minikube)

Manifestes pour faire tourner le back-end UniFlow et sa base PostgreSQL dans un cluster Kubernetes local.

```
kubernetes/
├── namespace.yaml            Espace de noms "uniflow"
├── configmap.yaml            Configuration non sensible
├── secret.yaml.example       Modèle du Secret (aucune vraie valeur)
├── create-secret.sh / .ps1   Crée le Secret à partir du fichier .env
├── SECURITE.md               Secrets : base64 n'est pas du chiffrement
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

# 4. Créer le Secret à partir de .env (DB_USERNAME et DB_PASSWORD ; mot de passe différent de change_me)
cp .env.example .env                                         # une seule fois, puis éditer .env
sh kubernetes/create-secret.sh                               # PowerShell : .\kubernetes\create-secret.ps1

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

## Configuration de l'application

| Variable | Source | Valeur |
|---|---|---|
| `DB_URL` | ConfigMap `uniflow-config` | `jdbc:postgresql://postgres:5432/uniflow` |
| `SERVER_PORT` | ConfigMap `uniflow-config` | `8080` |
| `POSTGRES_DB` (PostgreSQL) | ConfigMap `uniflow-config` | `uniflow` |
| `DB_USERNAME` | Secret `uniflow-db-secret` | défini dans `.env` |
| `DB_PASSWORD` | Secret `uniflow-db-secret` | défini dans `.env` |

L'application lit ces variables dans `application.properties` (`spring.datasource.*`, `server.port`), exactement comme avec Docker Compose.
PostgreSQL reçoit les mêmes identifiants (`POSTGRES_USER` et `POSTGRES_PASSWORD` viennent des mêmes clés du Secret).

Vérifier que l'application les reçoit :

```bash
kubectl get configmap uniflow-config -n uniflow -o yaml
kubectl get secret uniflow-db-secret -n uniflow                 # les valeurs ne s'affichent pas
kubectl exec -n uniflow deploy/uniflow-backend -- printenv DB_URL DB_USERNAME SERVER_PORT
kubectl logs -n uniflow deploy/uniflow-backend | grep -i -E "flyway|started"
```

Après modification de la ConfigMap ou du Secret : `kubectl rollout restart deployment/uniflow-backend -n uniflow`.

> **Un Secret Kubernetes n'est pas chiffré.** Il est seulement encodé en base64 et, par défaut, stocké tel quel dans etcd.
> Ne jamais commiter de vraies valeurs. Détails et bonnes pratiques : [SECURITE.md](SECURITE.md).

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
