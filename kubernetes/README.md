# Déploiement Kubernetes (Minikube)

Manifestes pour faire tourner UniFlow (front-end Angular/Nginx, back-end Spring Boot et base PostgreSQL) dans un cluster Kubernetes local.

```
kubernetes/
├── namespace.yaml            Espace de noms "uniflow"
├── configmap.yaml            Configuration non sensible
├── secret.yaml.example       Modèle du Secret (aucune vraie valeur)
├── create-secret.sh / .ps1   Crée le Secret à partir du fichier .env
├── SECURITE.md               Secrets : base64 n'est pas du chiffrement
├── DEPANNAGE.md              Inspecter le cluster et diagnostiquer un pod en échec
├── depannage/                Pannes simulées (image introuvable, mauvais mot de passe)
├── app/
│   ├── deployment.yaml       Back-end Spring Boot
│   └── service.yaml          Service interne (ClusterIP) du back-end
├── frontend/
│   ├── deployment.yaml       Front-end Angular servi par Nginx sans root (port 8080)
│   └── service.yaml          Service NodePort du front (port 80 -> 8080)
└── postgres/
    ├── statefulset.yaml      PostgreSQL avec disque persistant
    ├── service.yaml          Service headless "postgres"
    └── verifier-persistance.sh / .ps1   Test : les données survivent à la recréation du pod
```

## Prérequis

| Outil | Remarque |
|---|---|
| Docker Desktop (ou Docker Engine) | Doit être lancé. Sert de pilote à Minikube et à la construction de l'image |
| Minikube | https://minikube.sigs.k8s.io/docs/start/ |
| kubectl | https://kubernetes.io/docs/tasks/tools/ |
| 4 Go de RAM et 2 CPU libres | Pour le cluster local |

Installation sous Windows (PowerShell), puis rouvrir le terminal :

```powershell
winget install Kubernetes.minikube
winget install Kubernetes.kubectl
```

Vérifier : `minikube version`, `kubectl version --client` et `docker version`.

## Commandes

Depuis la racine du dépôt.

```bash
# 1. Démarrer le cluster local (Docker Desktop doit être lancé)
minikube start --driver=docker --cpus=2 --memory=4096
kubectl config current-context        # doit afficher : minikube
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

# 8. Front-end, toujours en dernier : il a besoin du Service uniflow-backend (voir « Front-end » ci-dessous)
docker build -t uniflow-frontend:latest ./frontend
minikube image load uniflow-frontend:latest
kubectl apply -f kubernetes/frontend/
kubectl rollout status deployment/uniflow-frontend -n uniflow --timeout=120s
```

## Configuration de l'application

| Variable | Source | Valeur |
|---|---|---|
| `DB_URL` | ConfigMap `uniflow-config` | `jdbc:postgresql://postgres:5432/uniflow` |
| `SERVER_PORT` | ConfigMap `uniflow-config` | `8080` |
| `POSTGRES_DB` (PostgreSQL) | ConfigMap `uniflow-config` | `uniflow` |
| `DB_USERNAME` | Secret `uniflow-db-secret` | défini dans `.env` |
| `DB_PASSWORD` | Secret `uniflow-db-secret` | défini dans `.env` |
| `API_UPSTREAM` (front-end) | ConfigMap `uniflow-config` | `http://uniflow-backend:8080` |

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

## Front-end

Le front Angular est servi par Nginx dans l'image `uniflow-frontend:latest`, basée sur `nginxinc/nginx-unprivileged`
(utilisateur `nginx`, uid 101, port 8080). Le navigateur appelle `/api/...` en relatif ; Nginx relaie ces appels
vers `API_UPSTREAM`, c'est-à-dire le Service `uniflow-backend` à l'intérieur du cluster.

**Ordre d'application :** le Service `uniflow-backend` doit exister avant le front. Nginx résout le nom
`uniflow-backend` au démarrage : s'il est inconnu, il s'arrête (`host not found in upstream`) et le pod redémarre en boucle.

```bash
# Construire l'image et la charger dans Minikube
docker build -t uniflow-frontend:latest ./frontend
minikube image load uniflow-frontend:latest

# Appliquer (après la ConfigMap et kubernetes/app/)
kubectl apply -f kubernetes/frontend/
kubectl rollout status deployment/uniflow-frontend -n uniflow --timeout=120s
kubectl get pods -n uniflow -l app=uniflow-frontend      # READY 1/1

# Après une reconstruction de l'image (même tag latest) : recharger, puis redémarrer le pod
minikube image load uniflow-frontend:latest
kubectl rollout restart deployment/uniflow-frontend -n uniflow
```

**Accès depuis le poste.** Le Service est de type `NodePort` (port 80 vers le port 8080 du conteneur).

```bash
minikube service uniflow-frontend -n uniflow --url      # affiche une URL http://127.0.0.1:<port>
```

Avec le pilote Docker sous Windows, cette commande ouvre un tunnel et garde le terminal occupé : laisser ce terminal
ouvert, ou utiliser plutôt :

```bash
kubectl port-forward -n uniflow svc/uniflow-frontend 8081:80      # puis http://localhost:8081
```

**Vérifier.**

```bash
curl -i  http://localhost:8081/healthz          # 200, "ok" (route de santé utilisée par les probes)
curl -sI http://localhost:8081/                 # 200, en-têtes de sécurité, Cache-Control: no-cache
curl -i  http://localhost:8081/api/formations   # 200 : le front joint l'API dans le cluster
kubectl exec -n uniflow deploy/uniflow-frontend -- id      # uid=101(nginx), jamais 0
```

Sécurité du pod : `runAsNonRoot`, profil seccomp `RuntimeDefault`, aucune capacité Linux, pas d'élévation de privilèges
et système de fichiers en lecture seule. Seuls `/tmp` et `/etc/nginx/conf.d` (où le `default.conf` est généré au démarrage)
sont des volumes `emptyDir` modifiables.

## Base de données et stockage persistant

PostgreSQL tourne dans un **StatefulSet** (`postgres`, 1 réplique) exposé par le Service headless `postgres`.
Le StatefulSet demande un disque de 1 Gi via `volumeClaimTemplates` : Kubernetes crée le **PersistentVolumeClaim**
`donnees-postgres-0`, Minikube le lie à un volume (classe `standard`), et il est monté dans `/var/lib/postgresql/data`.

```bash
kubectl get statefulset,svc,pvc,pv -n uniflow        # PVC : STATUS = Bound
kubectl describe pod postgres-0 -n uniflow           # section Volumes : donnees -> donnees-postgres-0
```

### Vérifier que les données survivent à la recréation du pod

Automatique :

```bash
sh kubernetes/postgres/verifier-persistance.sh                      # Linux / macOS / Git Bash
```
```powershell
.\kubernetes\postgres\verifier-persistance.ps1                      # PowerShell
```

Ou à la main :

```bash
# 1. Écrire une donnée
kubectl exec -n uniflow postgres-0 -- sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "CREATE TABLE test_persistance (valeur text); INSERT INTO test_persistance VALUES ('"'"'bonjour'"'"');"'

# 2. Supprimer le pod : le StatefulSet en recrée un, rattaché au même PVC
kubectl delete pod postgres-0 -n uniflow
kubectl wait --for=condition=ready pod/postgres-0 -n uniflow --timeout=180s

# 3. La donnée est toujours là
kubectl exec -n uniflow postgres-0 -- sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "SELECT * FROM test_persistance;"'
kubectl exec -n uniflow postgres-0 -- sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "DROP TABLE test_persistance;"'
```

### Quand les données sont-elles perdues ?

| Action | Données |
|---|---|
| `kubectl delete pod postgres-0`, redémarrage, mise à jour de l'image | Conservées |
| `kubectl delete statefulset postgres` ou réduction à 0 réplique | Conservées (le PVC est gardé) |
| `minikube stop` puis `minikube start` | Conservées |
| `kubectl delete pvc donnees-postgres-0 -n uniflow` | **Perdues** |
| `kubectl delete namespace uniflow` ou `minikube delete` | **Perdues** |

> Changer le Secret ne modifie rien sur le disque : si vous modifiez `DB_PASSWORD` après le premier démarrage,
> PostgreSQL garde l'ancien mot de passe (il n'est lu qu'à l'initialisation d'une base vide).
> Pour repartir de zéro : supprimer le PVC, puis le pod.

## Scaling de l'API

L'API (`uniflow-backend`) tourne **en permanence avec 2 réplicas** (`spec.replicas: 2` dans `app/deployment.yaml`).
Le Service `uniflow-backend` répartit le trafic entre les Pods **Ready** uniquement : un Pod qui démarre ou qui s'arrête
n'en reçoit pas.

```bash
# Augmenter (ou réduire) le nombre de réplicas
kubectl scale deployment/uniflow-backend -n uniflow --replicas=3
kubectl rollout status deployment/uniflow-backend -n uniflow --timeout=180s
kubectl get pods -n uniflow -l app=uniflow-backend -o wide            # 3 Pods, READY 1/1

# Vérifier que le Service voit les 3 Pods (une adresse IP par Pod Ready)
kubectl get endpointslices -n uniflow -l kubernetes.io/service-name=uniflow-backend
kubectl describe service uniflow-backend -n uniflow | grep Endpoints

# Le nouveau Pod ne doit montrer ni erreur Flyway ni erreur de connexion
kubectl logs -n uniflow <pod> | grep -E "Flyway|HikariPool|Started|ERROR"
```

**Test de résilience.** Envoyer du trafic par le front (parcours réel), puis supprimer un seul Pod de l'API :

```bash
kubectl port-forward -n uniflow svc/uniflow-frontend 8081:80          # terminal 1
while true; do curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8081/api/formations; sleep 0.5; done   # terminal 2
kubectl delete pod <un pod uniflow-backend> -n uniflow               # terminal 3
kubectl get pods -n uniflow -l app=uniflow-backend -w                 # un nouveau Pod est recréé automatiquement
```

Le Pod supprimé disparaît des endpoints immédiatement ; son remplaçant y apparaît en `ready=false`,
puis en `ready=true` seulement une fois prêt (environ 35 s ici). Les requêtes continuent d'aboutir sur les autres Pods.

**Retour à l'état nominal.** L'état du cluster doit correspondre au manifeste :

```bash
kubectl apply -f kubernetes/app/deployment.yaml      # ou : kubectl scale ... --replicas=2
kubectl get deployment uniflow-backend -n uniflow    # READY 2/2
```

> `kubectl scale` ne modifie que le cluster : au prochain `kubectl apply`, le nombre de réplicas du manifeste s'applique de nouveau.

**Démonstration automatisée** (3 réplicas, suppression d'un Pod sous trafic, retour à 2) :

```bash
sh scripts/k8s-scaling-demo.sh                 # pauses entre les étapes (Entrée pour continuer)
PAUSE=0 PORT=8082 DUREE=60 sh scripts/k8s-scaling-demo.sh
```

Le script ne supprime qu'un seul Pod portant le label `app=uniflow-backend`. Preuves d'exécution : `docs/evidence/IP-65/`.

**Points d'attention avec plusieurs réplicas**

| Point | Constat |
|---|---|
| Flyway | Chaque réplica lance Flyway au démarrage. Flyway pose un verrou PostgreSQL (advisory lock) : un seul applique les migrations, les autres attendent puis constatent `Schema "public" is up to date` |
| Pool de connexions | Hikari ouvre jusqu'à 10 connexions par réplica (valeur par défaut) : 3 réplicas = 30 connexions, pour `max_connections` = 100 (défaut PostgreSQL). Au-delà d'environ 9 réplicas, ajuster `spring.datasource.hikari.maximum-pool-size` ou `max_connections` |
| Ressources | Chaque réplica demande 100m de CPU et 384Mi de mémoire (limite 768Mi). Avec `--memory=4096`, 3 réplicas plus PostgreSQL et le front tiennent ; vérifier avec `kubectl describe node minikube` (section *Allocated resources*). Un Pod qui ne trouve pas de place reste `Pending` |
| Disponibilité | Backend : sondes HTTP (`/actuator/health/liveness` et `/actuator/health/readiness`). Frontend : sonde HTTP (`/healthz`). PostgreSQL : sondes exec basées sur `pg_isready`. |

## Arrêt et nettoyage

```bash
kubectl delete namespace uniflow      # supprime tout, y compris les données de la base
minikube stop                         # met le cluster en pause (les données du cluster sont conservées)
minikube delete                       # supprime le cluster
```

## Problèmes fréquents

Guide complet avec pannes simulées : [DEPANNAGE.md](DEPANNAGE.md).


Guide de monitoring : [MONITORING.md](MONITORING.md).


| Symptôme | Cause | Solution |
|---|---|---|
| `minikube` ou `kubectl` : `not recognized` | Outil non installé, ou terminal ouvert avant l'installation | Installer l'outil (voir Prérequis) puis rouvrir le terminal |
| `ErrImagePull` / `ImagePullBackOff` sur le back-end | L'image n'est pas dans Minikube | Refaire l'étape 2 (`minikube image load`) |
| `CreateContainerConfigError` | Le Secret ou la ConfigMap n'existe pas encore | Appliquer les étapes 4 et 5 |
| Back-end en `CrashLoopBackOff` | Base pas prête ou mauvais identifiants | `kubectl logs -n uniflow deploy/uniflow-backend` |
| `kubectl` : `dial tcp [::1]:8080 ... refused` | Aucun cluster actif (Minikube arrêté) | `minikube start`, puis `kubectl config current-context` doit afficher `minikube` |
| `sh : The term 'sh' is not recognized` | PowerShell n'a pas `sh` | Utiliser les scripts `.ps1`, ou Git Bash |
| Front en `CrashLoopBackOff`, logs : `host not found in upstream` | Le Service `uniflow-backend` n'existe pas encore, ou `API_UPSTREAM` est absente de la ConfigMap | Appliquer `kubernetes/configmap.yaml` et `kubernetes/app/`, puis `kubectl rollout restart deployment/uniflow-frontend -n uniflow` |
| Front `Running` mais `0/1` (readiness en échec) | Pas de configuration Nginx générée | `kubectl logs -n uniflow deploy/uniflow-frontend` : chercher `envsubst` ou `not writable` |
| Le front sert une ancienne version | Image `latest` reconstruite mais pas rechargée | `minikube image load uniflow-frontend:latest` puis `kubectl rollout restart deployment/uniflow-frontend -n uniflow` |
| `postgres-0` en `Pending` | Volume non créé | `kubectl get pvc -n uniflow` ; vérifier que Minikube a sa classe de stockage `standard` |
