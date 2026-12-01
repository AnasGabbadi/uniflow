# Inspecter le cluster et diagnostiquer un Pod en échec

Ce guide montre comment lire l'état du cluster avec `kubectl`, puis comment trouver la cause d'une panne avec
`describe` et `logs`. Deux pannes sont simulées dans `kubernetes/depannage/` (déploiements séparés : le vrai
back-end n'est pas touché). Prérequis : le cluster tourne et UniFlow est déployé (voir le [README](README.md)).

> Les extraits de sortie ci-dessous sont **typiques** : le texte exact varie selon les versions de Kubernetes
> et de Docker. Dans la pull request, collez vos propres sorties.

## 1. Lister les ressources

```bash
kubectl get pods -n uniflow                 # Pods : STATUS, READY, RESTARTS
kubectl get deployments -n uniflow          # Deployments : READY, UP-TO-DATE, AVAILABLE
kubectl get services -n uniflow             # Services : type, CLUSTER-IP, ports
kubectl get all -n uniflow                  # tout d'un coup (pods, services, deployments, replicasets, statefulsets)
kubectl get pods -n uniflow -o wide         # ajoute l'adresse IP du pod et le nœud
kubectl get events -n uniflow --sort-by=.metadata.creationTimestamp   # derniers événements du namespace
```

Sain : `postgres-0` et `uniflow-backend-...` en `Running`, `READY 1/1`, `RESTARTS 0` ; les Deployments en `1/1`.

## 2. Les trois commandes de diagnostic

| Commande | Répond à la question |
|---|---|
| `kubectl get pods -n uniflow` | **Quel** pod est en échec, et avec quel statut ? |
| `kubectl describe pod <pod> -n uniflow` | **Pourquoi** Kubernetes n'a pas pu le lancer ? (section `Events`, `State`, `Last State`) |
| `kubectl logs <pod> -n uniflow` | **Qu'a dit l'application** avant de s'arrêter ? (ajouter `--previous` après un redémarrage) |

Règle simple : si le conteneur **n'a jamais démarré** (image, configuration, volume), la réponse est dans `describe`.
S'il **a démarré puis s'est arrêté**, la réponse est dans `logs`.

## 3. Panne simulée n°1 : image introuvable (`ImagePullBackOff`)

Cause simulée : le Deployment demande l'image `uniflow:v999`, qui n'existe pas.

```bash
kubectl apply -f kubernetes/depannage/panne-image.yaml
kubectl get pods -n uniflow
```
Extrait typique :
```
NAME                          READY   STATUS             RESTARTS   AGE
panne-image-6d9c7b8f5-x2k4q   0/1     ErrImagePull       0          10s
...
panne-image-6d9c7b8f5-x2k4q   0/1     ImagePullBackOff   0          40s
```

**Diagnostic : `describe`** (les logs sont vides : le conteneur n'a jamais démarré).
```bash
kubectl describe pod -n uniflow -l app=panne-image
```
Dans la section `Events` :
```
Warning  Failed   Failed to pull image "uniflow:v999": ... pull access denied for uniflow, repository does not exist ...
Warning  Failed   Error: ErrImagePull
Normal   BackOff  Back-off pulling image "uniflow:v999"
Warning  Failed   Error: ImagePullBackOff
```
Explication : Kubernetes ne trouve pas l'image `uniflow:v999` (absente de Minikube, introuvable sur un registre), il réessaie
avec des délais de plus en plus longs (`BackOff`), d'où `ImagePullBackOff`. `kubectl logs` ne donne rien (« container ... is waiting to start »).

**Résolution**
```bash
docker images uniflow                        # vérifier quels tags existent localement
minikube image ls | grep uniflow             # et lesquels sont dans Minikube
kubectl set image deployment/panne-image uniflow-backend=uniflow:latest -n uniflow
kubectl get pods -n uniflow -w               # le pod passe à Running (Ctrl+C pour quitter)
```
Si le tag voulu n'est pas dans Minikube : `docker build -t uniflow:<tag> ./backend` puis `minikube image load uniflow:<tag>`.
Dans un vrai projet, on corrige le tag dans le manifeste, puis `kubectl apply -f`.

## 4. Panne simulée n°2 : mauvais mot de passe (`CrashLoopBackOff`)

Cause simulée : le conteneur démarre, mais le mot de passe de la base est faux.

```bash
kubectl apply -f kubernetes/depannage/panne-mot-de-passe.yaml
kubectl get pods -n uniflow -w
```
Extrait typique (le nombre de `RESTARTS` augmente) :
```
NAME                                  READY   STATUS             RESTARTS      AGE
panne-mot-de-passe-5b7f9c6d8-m4n2p    0/1     Error              1 (20s ago)   45s
panne-mot-de-passe-5b7f9c6d8-m4n2p    0/1     CrashLoopBackOff   2 (15s ago)   60s
```

**Diagnostic : `describe`**
```bash
kubectl describe pod -n uniflow -l app=panne-mot-de-passe
```
```
Last State:     Terminated
  Reason:       Error
  Exit Code:    1
Restart Count:  3
Events:
  Warning  BackOff  Back-off restarting failed container uniflow-backend ...
```
`describe` dit que le conteneur **s'arrête avec le code 1** et que Kubernetes le relance en boucle, mais pas pourquoi.

**Diagnostic : `logs`** (utiliser `--previous` si le conteneur vient de redémarrer)
```bash
kubectl logs -n uniflow -l app=panne-mot-de-passe --previous --tail=40
```
Extrait typique :
```
Caused by: org.postgresql.util.PSQLException: FATAL: password authentication failed for user "uniflow"
...
APPLICATION FAILED TO START / HikariPool-1 - Exception during pool initialization
```
Explication : Spring Boot démarre, tente de se connecter à PostgreSQL, la base refuse le mot de passe, l'application s'arrête
(code 1), Kubernetes la relance avec des délais croissants : `CrashLoopBackOff`. On confirme côté base :
```bash
kubectl logs -n uniflow postgres-0 --tail=20       # "FATAL: password authentication failed for user ..."
```

**Résolution** : faire lire le mot de passe au Secret au lieu d'une valeur écrite en dur.
```bash
kubectl set env deployment/panne-mot-de-passe --from=secret/uniflow-db-secret -n uniflow
kubectl get pods -n uniflow -w               # nouveau pod : Running, 1/1
kubectl logs -n uniflow -l app=panne-mot-de-passe --tail=20 | grep -i started
```
Dans un vrai projet, on corrige le manifeste (`secretKeyRef`) puis `kubectl apply -f`, sans valeur en clair.

## 5. Statuts courants et premier réflexe

| Statut | Cause fréquente | Où regarder |
|---|---|---|
| `ImagePullBackOff` / `ErrImagePull` | Image ou tag inexistant, image non chargée dans Minikube | `describe` (Events) |
| `CrashLoopBackOff` | L'application démarre puis plante (base inaccessible, mauvaise config) | `logs --previous` |
| `CreateContainerConfigError` | ConfigMap ou Secret manquant, clé inexistante | `describe` (Events) ; `kubectl get configmap,secret -n uniflow` |
| `Pending` | Pas de ressources, PVC non lié | `describe` (Events) ; `kubectl get pvc -n uniflow` |
| `Init:0/1` qui dure | L'init container attend PostgreSQL | `kubectl logs <pod> -c attendre-postgres -n uniflow` |
| `Running` mais `0/1` | Sonde de disponibilité (readiness) en échec | `describe` (Events) ; `logs` |
| `OOMKilled` (dans `Last State`) | Dépassement de la limite mémoire | `describe` ; augmenter `limits.memory` |

## 6. Nettoyage

```bash
kubectl delete -f kubernetes/depannage/panne-image.yaml
kubectl delete -f kubernetes/depannage/panne-mot-de-passe.yaml
kubectl get pods -n uniflow                  # seuls postgres-0 et uniflow-backend restent
```
