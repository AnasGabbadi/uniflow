# Monitoring et supervision Kubernetes — UniFlow

Ce guide décrit les commandes de surveillance opérationnelle du cluster Kubernetes
local UniFlow (Minikube), ainsi que les premières actions à effectuer en cas d'incident.

## 1. Objectifs

Le monitoring permet de :

- vérifier l'état du cluster et de ses nœuds ;
- surveiller les Pods, Deployments et Services ;
- suivre la consommation CPU et mémoire ;
- consulter les logs des applications ;
- examiner les événements Kubernetes ;
- détecter rapidement les problèmes de disponibilité.

Le monitoring présenté ici repose sur `kubectl` et Metrics Server.
Prometheus et Grafana ne sont pas requis.

## 2. Prérequis

- Minikube démarré ;
- `kubectl` configuré sur le contexte Minikube ;
- application UniFlow déployée dans le namespace `uniflow` ;
- Metrics Server activé pour consulter les métriques de ressources.

Vérifier le contexte :

```powershell
kubectl config current-context
minikube status
kubectl cluster-info
```

Le contexte attendu est `minikube`.

## 3. Activer Metrics Server

Metrics Server fournit les métriques CPU et mémoire utilisées par les commandes
`kubectl top`.

Activer l'addon dans Minikube :

```powershell
minikube addons enable metrics-server
```

Vérifier le Deployment :

```powershell
kubectl get deployment metrics-server -n kube-system
```

Vérifier le Pod :

```powershell
kubectl get pods -n kube-system | Select-String "metrics"
```

Vérifier la disponibilité de l'API Metrics :

```powershell
kubectl get apiservices v1beta1.metrics.k8s.io
```

L'API doit afficher `True` dans la colonne `AVAILABLE`.

La première collecte peut prendre quelques dizaines de secondes après le démarrage
de Metrics Server. Il faut attendre que le Pod soit `1/1 Running` et que les
métriques soient disponibles.

## 4. Surveiller le cluster

### 4.1 État des nœuds

```powershell
kubectl get nodes -o wide
kubectl describe node minikube
```

Un nœud opérationnel doit être en état `Ready`.

### 4.2 État des ressources UniFlow

```powershell
kubectl get all -n uniflow
kubectl get pods -n uniflow -o wide
kubectl get deployments -n uniflow
kubectl get services -n uniflow
kubectl get pvc -n uniflow
```

Pour suivre les changements en temps réel :

```powershell
kubectl get pods -n uniflow -w
```

Quitter le suivi avec `Ctrl+C`.

### 4.3 Vérifier les réplicas

```powershell
kubectl get deployments -n uniflow
kubectl rollout status deployment/uniflow-backend -n uniflow
kubectl rollout status deployment/uniflow-frontend -n uniflow
```

Les valeurs `READY` et `AVAILABLE` doivent correspondre au nombre de réplicas
attendus dans les manifestes.

## 5. Surveiller CPU et mémoire

### 5.1 Consommation du nœud

```powershell
kubectl top nodes
```

Cette commande affiche notamment :

- CPU utilisé, en millicœurs (`m`) ;
- pourcentage CPU ;
- mémoire utilisée ;
- pourcentage mémoire.

### 5.2 Consommation des Pods

```powershell
kubectl top pods -n uniflow
```

Pour trier les Pods par consommation CPU :

```powershell
kubectl top pods -n uniflow --sort-by=cpu
```

Pour les trier par mémoire :

```powershell
kubectl top pods -n uniflow --sort-by=memory
```

Pour afficher les conteneurs individuellement :

```powershell
kubectl top pods -n uniflow --containers
```

Les valeurs sont des mesures instantanées. Elles peuvent varier selon la charge
de l'application et le moment de la collecte.

Pour comparer une consommation aux ressources configurées :

```powershell
kubectl describe pods -n uniflow
```

Les `requests` représentent les ressources demandées par un conteneur.
Les `limits` représentent les plafonds configurés.

## 6. Consulter les logs

### 6.1 Backend Spring Boot

```powershell
kubectl logs deployment/uniflow-backend -n uniflow --all-pods=true --prefix --tail=100
```

Suivre les nouveaux logs :

```powershell
kubectl logs deployment/uniflow-backend -n uniflow -f
```

### 6.2 Frontend Angular / Nginx

```powershell
kubectl logs deployment/uniflow-frontend -n uniflow --all-pods=true --prefix --tail=100
```

### 6.3 PostgreSQL

```powershell
kubectl logs postgres-0 -n uniflow --tail=100
```

### 6.4 Logs du conteneur précédent

En cas de redémarrage :

```powershell
kubectl logs <pod> -n uniflow --previous --tail=100
```

Remplacer `<pod>` par le nom réel du Pod.

Attention : les logs peuvent contenir des informations sensibles.
Ne pas publier de mots de passe, tokens ou données personnelles dans les preuves.

## 7. Consulter les événements Kubernetes

Afficher les événements du namespace :

```powershell
kubectl get events -n uniflow --sort-by=.metadata.creationTimestamp
```

Afficher les événements du cluster :

```powershell
kubectl get events -A --sort-by=.metadata.creationTimestamp
```

Les événements permettent notamment d'identifier :

- `FailedScheduling` : Pod impossible à planifier ;
- `Failed` : échec d'une opération ;
- `BackOff` : nouvelle tentative après un échec ;
- `Unhealthy` : échec d'une sonde de santé ;
- `Pulled` : image téléchargée ;
- `Started` : conteneur démarré.

## 8. Vérifier les sondes de santé

Les sondes du backend et du frontend sont de type HTTP. PostgreSQL utilise une sonde exec basée sur `pg_isready`.

### Backend

- Startup et liveness : `/actuator/health/liveness`
- Readiness : `/actuator/health/readiness`


### PostgreSQL

- Readiness et liveness : vérification exec avec `pg_isready`.
### Frontend

- Readiness et liveness : `/healthz`

Inspecter les sondes :

```powershell
kubectl describe deployment uniflow-backend -n uniflow
kubectl describe deployment uniflow-frontend -n uniflow
```

Un Pod `Running` mais `0/1 Ready` peut indiquer un échec de readiness.
Consulter les événements et les logs avant toute intervention.

Documentation complémentaire : [docs/probes.md](../docs/probes.md).

## 9. Diagnostic rapide

| Symptôme | Première vérification | Action |
|---|---|---|
| Pod `Pending` | `kubectl describe pod` | Examiner les événements et les ressources disponibles |
| `ImagePullBackOff` | `kubectl describe pod` | Vérifier l'image et son tag |
| `CrashLoopBackOff` | `kubectl logs --previous` | Identifier l'erreur applicative |
| Pod `Running` mais `0/1` | `kubectl describe pod` | Examiner les sondes readiness |
| `OOMKilled` | `kubectl describe pod` | Vérifier la consommation mémoire et les limites |
| `kubectl top` indisponible | État de Metrics Server et de son API | Vérifier le Pod, les logs et l'API Metrics |

### Si Metrics Server n'est pas disponible

```powershell
kubectl get pods -n kube-system | Select-String "metrics"
kubectl get deployment metrics-server -n kube-system
kubectl get apiservices v1beta1.metrics.k8s.io
kubectl logs deployment/metrics-server -n kube-system --tail=100
```

Sur Minikube, activer l'addon si nécessaire :

```powershell
minikube addons enable metrics-server
```

Attendre que le Pod soit `1/1 Running`, puis réessayer :

```powershell
kubectl top nodes
kubectl top pods -n uniflow
```

## 10. Collecter des preuves opérationnelles

Créer un dossier dédié à la tâche :

```powershell
New-Item -ItemType Directory -Force -Path "docs/evidence/IP-67"
```

Les commandes suivantes permettent de conserver des instantanés :

```powershell
kubectl get nodes -o wide |
    Out-File "docs/evidence/IP-67/nodes-status.txt" -Encoding utf8

kubectl get pods -n uniflow -o wide |
    Out-File "docs/evidence/IP-67/pods-status.txt" -Encoding utf8

kubectl get deployments -n uniflow |
    Out-File "docs/evidence/IP-67/deployments-status.txt" -Encoding utf8

kubectl top nodes |
    Out-File "docs/evidence/IP-67/node-resource-usage.txt" -Encoding utf8

kubectl top pods -n uniflow |
    Out-File "docs/evidence/IP-67/pod-resource-usage.txt" -Encoding utf8

kubectl get events -n uniflow --sort-by=.metadata.creationTimestamp |
    Out-File "docs/evidence/IP-67/events.txt" -Encoding utf8
```

Les fichiers de preuves doivent correspondre aux résultats réellement observés.
Les logs doivent être contrôlés avant leur partage.

## 11. Checklist opérationnelle

Avant de considérer le cluster opérationnel :

- [ ] Le contexte Kubernetes est `minikube`.
- [ ] Le nœud Minikube est `Ready`.
- [ ] PostgreSQL est `Running` et prêt.
- [ ] Les Pods backend et frontend sont prêts.
- [ ] Les Deployments disposent de leurs réplicas attendus.
- [ ] Les Services UniFlow sont présents.
- [ ] Metrics Server est `1/1 Running`.
- [ ] L'API Metrics est disponible.
- [ ] `kubectl top nodes` fonctionne.
- [ ] `kubectl top pods -n uniflow` fonctionne.
- [ ] Les logs et événements peuvent être consultés.

## 12. Documentation associée

- [README Kubernetes](README.md)
- [Guide de dépannage](DEPANNAGE.md)
- [Sécurité Kubernetes](SECURITE.md)
- [Sondes de santé](../docs/probes.md)
- [Preuves IP-67](../docs/evidence/IP-67/)
