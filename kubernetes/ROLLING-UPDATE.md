# Kubernetes Rolling Update Strategy

## 1. Objective

This document describes the rolling update strategy configured for the UniFlow backend and frontend Kubernetes Deployments.

The objective is to update application Pods progressively while maintaining the availability of the configured replicas.

## 2. Scope

The RollingUpdate strategy applies to:

- `uniflow-backend`
- `uniflow-frontend`

PostgreSQL is managed by a StatefulSet and is excluded from this Deployment rolling update configuration.

## 3. Deployment configuration

Both application Deployments use the following configuration:

```yaml
replicas: 2
strategy:
  type: RollingUpdate
  rollingUpdate:
    maxSurge: 1
    maxUnavailable: 0
minReadySeconds: 5
progressDeadlineSeconds: 600
```

| Parameter | Value | Description |
|---|---:|---|
| replicas | 2 | Two desired application Pods |
| type | RollingUpdate | Progressively replaces Pods |
| maxSurge | 1 | Allows one additional Pod during an update |
| maxUnavailable | 0 | Prevents intentionally reducing available replicas during an update |
| minReadySeconds | 5 | Requires a Pod to remain Ready for five seconds |
| progressDeadlineSeconds | 600 | Maximum deployment progress deadline in seconds |

Readiness probes help Kubernetes determine whether new Pods can receive traffic.

This configuration supports availability during updates, provided that application health checks, cluster capacity and Services function correctly. It does not independently guarantee zero downtime.

## 4. Apply the Deployments

```bash
kubectl apply -f kubernetes/app/
kubectl apply -f kubernetes/frontend/

kubectl rollout status deployment/uniflow-backend -n uniflow
kubectl rollout status deployment/uniflow-frontend -n uniflow
```

## 5. Rolling update validation

The backend rolling update was tested using two image tags:

```bash
kubectl set image deployment/uniflow-backend uniflow-backend=uniflow:ip66-v1 -n uniflow
kubectl rollout status deployment/uniflow-backend -n uniflow

kubectl set image deployment/uniflow-backend uniflow-backend=uniflow:ip66-v2 -n uniflow
kubectl rollout status deployment/uniflow-backend -n uniflow
```

Both rollout operations completed successfully.

**Test limitation:** `ip66-v1` and `ip66-v2` were created from the same `uniflow:latest` image. This validates Kubernetes rollout mechanics and revision handling, not a functional difference between two application builds.

## 6. Rollback procedure

The rollback mechanism was tested successfully:

```bash
kubectl rollout undo deployment/uniflow-backend -n uniflow
kubectl rollout status deployment/uniflow-backend -n uniflow
```

The Deployment returned to the previous image tag, `uniflow:ip66-v1`, and both replicas became Ready.

After the test, the backend manifest was reapplied to restore the declared configuration:

```bash
kubectl apply -f kubernetes/app/
kubectl rollout status deployment/uniflow-backend -n uniflow
```

## 7. Final validation

The following commands were used:

```bash
kubectl get deployments -n uniflow
kubectl get pods -n uniflow
kubectl get services -n uniflow
kubectl get endpointslices -n uniflow
```

Final observed state:

- Backend: 2/2 replicas available.
- Frontend: 2/2 replicas available.
- PostgreSQL: 1/1 Pod Running.
- All Pods Ready.
- No Pod restarts in the final check.
- Backend Service: ClusterIP on port 8080.
- Frontend Service: NodePort on port 32107.
- Two backend and two frontend endpoints registered.

No continuous external traffic test was performed.

## 8. Evidence

Execution evidence is stored in `docs/evidence/IP-66/`:

- `backend-deployment.txt`
- `frontend-deployment.txt`
- `deployments-status.txt`
- `pods-status.txt`
- `endpointslices.txt`
- `backend-rollout-history.txt`
- `frontend-rollout-history.txt`
