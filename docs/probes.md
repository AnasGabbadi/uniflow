# Sondes de santé (startup, liveness, readiness) : IP-64

L'API expose ses états de santé avec Spring Boot Actuator (`management.endpoint.health.probes.enabled=true`).
Trois sondes répondent à trois questions différentes.

| Sonde | Question posée | Endpoint | Ce qui est testé |
|---|---|---|---|
| **Startup** | L'application a-t-elle fini de démarrer (migrations Flyway comprises) ? | `/actuator/health/liveness` | Le processus répond. Laisse du temps au démarrage avant que liveness ne s'applique. |
| **Liveness** | L'application est-elle vivante ou bloquée ? | `/actuator/health/liveness` | État interne de l'application **uniquement** (`livenessState`). |
| **Readiness** | L'application peut-elle recevoir du trafic maintenant ? | `/actuator/health/readiness` | État applicatif **et connexion à la base** (`readinessState`, `db`). |

## Pourquoi la base est dans readiness mais pas dans liveness

- Si la base tombe, l'API ne peut plus servir de requêtes : elle doit sortir du trafic (**readiness DOWN**, réponse 503).
- Mais redémarrer l'API ne répare pas la base. Si liveness testait la base, Kubernetes redémarrerait l'API en boucle pour rien.
- Quand la base revient, readiness repasse à UP sans redémarrage.

Configuration dans `application.properties` :

```properties
management.endpoint.health.group.liveness.include=livenessState
management.endpoint.health.group.readiness.include=readinessState,db
```

## Docker Compose

Le service `app` a un `healthcheck` basé sur la readiness (`wget`, présent dans l'image alpine) :

- `start_period: 60s` : pas d'échec compté pendant le démarrage de Spring Boot et de Flyway ;
- `interval: 10s`, `timeout: 5s`, `retries: 5`.

Le front-end (`frontend`) attend maintenant que l'API soit **healthy** (`condition: service_healthy`), comme l'API attend que la base le soit.

## Kubernetes (`kubernetes/app/deployment.yaml`)

Les anciennes sondes `tcpSocket` (simple test d'ouverture du port, qui ne dit rien de l'état réel de l'application) sont remplacées par trois sondes HTTP sur Actuator. Le port est le port nommé `http` (8080).

```yaml
startupProbe:
  httpGet:
    path: /actuator/health/liveness
    port: http
  periodSeconds: 5
  failureThreshold: 30      # jusqu'à 150 s pour démarrer
livenessProbe:
  httpGet:
    path: /actuator/health/liveness
    port: http
  periodSeconds: 10
  timeoutSeconds: 3
  failureThreshold: 3
readinessProbe:
  httpGet:
    path: /actuator/health/readiness
    port: http
  periodSeconds: 5
  timeoutSeconds: 3
  failureThreshold: 3
```

Le `startupProbe` désactive liveness et readiness tant qu'il n'a pas réussi : une application lente à démarrer n'est donc pas tuée trop tôt. Les `initialDelaySeconds` ne sont plus nécessaires.

## Vérifier

```bash
docker compose up -d --build
docker compose ps                                   # app doit passer à "healthy" (environ 40 à 60 s)
curl -i http://localhost:8080/actuator/health/liveness
curl -i http://localhost:8080/actuator/health/readiness
```

Réponse attendue : `200` et `{"status":"UP"}`.

### Démonstration : panne de la base

```bash
docker compose stop db
curl -i http://localhost:8080/actuator/health/readiness   # 503 {"status":"DOWN"} (peut prendre jusqu'à environ 30 s)
curl -i http://localhost:8080/actuator/health/liveness    # 200 {"status":"UP"} : l'API n'est pas redémarrée
docker compose start db
curl -i http://localhost:8080/actuator/health/readiness   # 200 à nouveau, sans redémarrage de l'API
```

### Vérifier dans Minikube

```bash
docker build -t uniflow:latest ./backend
minikube image load uniflow:latest
kubectl apply -f kubernetes/app/
kubectl rollout restart deployment/uniflow-backend -n uniflow     # pour utiliser la nouvelle image
kubectl rollout status deployment/uniflow-backend -n uniflow
kubectl get pods -n uniflow                                       # uniflow-backend : 1/1 Running
kubectl describe pod -n uniflow -l app=uniflow-backend            # sections Startup, Liveness et Readiness
```

Démonstration : panne de la base dans Kubernetes.

```bash
kubectl scale statefulset postgres --replicas=0 -n uniflow
kubectl get pods -n uniflow          # uniflow-backend passe à 0/1 (readiness en échec), RESTARTS inchangé
kubectl scale statefulset postgres --replicas=1 -n uniflow
kubectl get pods -n uniflow          # uniflow-backend revient à 1/1 sans redémarrage
```

Le test automatique correspondant est `HealthProbesIntegrationTest` (Testcontainers, exécuté par la CI).
