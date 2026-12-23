#!/usr/bin/env bash
# IP-65 - Démonstration du scaling de l'API UniFlow dans Minikube.
#
# Rejoue, avec des pauses commentées :
#   1. le passage de 2 à 3 réplicas (Pods Ready, endpoints du Service) ;
#   2. la résilience : suppression d'UN Pod de l'API pendant une boucle de trafic ;
#   3. le retour à l'état nominal (2 réplicas, comme dans kubernetes/app/deployment.yaml).
#
# Prérequis : pile déployée selon kubernetes/README.md, Minikube démarré, port local libre.
# Le script ne supprime jamais autre chose qu'un seul Pod portant le label app=uniflow-backend.
#
# Usage (depuis la racine du dépôt, Git Bash / Linux / macOS) :
#   sh scripts/k8s-scaling-demo.sh                 # avec pauses (Entrée pour continuer)
#   PAUSE=0 sh scripts/k8s-scaling-demo.sh         # sans pause
#   PORT=8082 DUREE=60 sh scripts/k8s-scaling-demo.sh
set -eu

NS=uniflow
DEPLOY=uniflow-backend
LABEL=app=uniflow-backend
PORT="${PORT:-8081}"
DUREE="${DUREE:-60}"            # durée de la boucle de trafic, en secondes
PAUSE="${PAUSE:-1}"
URL="http://localhost:${PORT}/api/formations"
LOG="$(mktemp)"
PF_PID=""

titre() { printf '\n\033[1;34m=== %s ===\033[0m\n' "$1"; }
info()  { printf '\033[0;32m> %s\033[0m\n' "$1"; }
pause() { if [ "$PAUSE" = "1" ]; then printf '\n[Entrée pour continuer] '; read -r _; fi; }
endpoints() {
  kubectl get endpointslices -n "$NS" -l kubernetes.io/service-name="$DEPLOY" \
    -o jsonpath='{range .items[*].endpoints[*]}{"  "}{.addresses[0]}{"\t"}{.targetRef.name}{"\tready="}{.conditions.ready}{"\n"}{end}'
}
pods() { kubectl get pods -n "$NS" -l "$LABEL" -o wide; }

nettoyer() {
  if [ -n "$PF_PID" ]; then kill "$PF_PID" 2>/dev/null || true; fi
  rm -f "$LOG"
}
trap nettoyer EXIT INT TERM

titre "État initial"
kubectl get deployment "$DEPLOY" -n "$NS"
pods
info "Endpoints du Service $DEPLOY :"
endpoints
pause

titre "1. Scaling à 3 réplicas"
T0=$(date +%s)
kubectl scale deployment/"$DEPLOY" -n "$NS" --replicas=3
kubectl rollout status deployment/"$DEPLOY" -n "$NS" --timeout=180s
info "3 réplicas Ready en $(( $(date +%s) - T0 )) s"
pods
info "Endpoints : 3 adresses attendues"
endpoints
NOUVEAU=$(kubectl get pods -n "$NS" -l "$LABEL" --sort-by=.metadata.creationTimestamp -o jsonpath='{.items[-1:].metadata.name}')
info "Logs Flyway / Hikari du Pod le plus récent ($NOUVEAU) :"
kubectl logs -n "$NS" "$NOUVEAU" -c "$DEPLOY" | grep -E 'Flyway|flyway|HikariPool|Started' || true
info "Lignes ERROR/Exception : $(kubectl logs -n "$NS" "$NOUVEAU" -c "$DEPLOY" | grep -c -E ' ERROR |Exception' || true)"
pause

titre "2. Résilience : suppression d'un Pod pendant le trafic"
info "port-forward svc/uniflow-frontend ${PORT}:80 (parcours réel : Nginx -> Service uniflow-backend)"
kubectl port-forward -n "$NS" svc/uniflow-frontend "${PORT}:80" >/dev/null 2>&1 &
PF_PID=$!
sleep 3
curl -s -o /dev/null -w "  requête de contrôle : %{http_code}\n" "$URL"

NB=$(( DUREE * 2 ))
info "Boucle de $NB requêtes (une toutes les 0,5 s) vers $URL"
( for i in $(seq 1 "$NB"); do
    c=$(curl -s -o /dev/null -m 2 -w '%{http_code}' "$URL" || true)
    echo "$(date -u '+%H:%M:%S');$i;$c"
    sleep 0.5
  done ) > "$LOG" &
BOUCLE_PID=$!

sleep 10
CIBLE=$(kubectl get pods -n "$NS" -l "$LABEL" -o jsonpath='{.items[0].metadata.name}')
case "$CIBLE" in
  "$DEPLOY"-*) ;;
  *) echo "Pod inattendu : '$CIBLE', arrêt." >&2; exit 1 ;;
esac
info "Suppression du Pod $CIBLE"
kubectl delete pod "$CIBLE" -n "$NS" --wait=false

for k in 1 2 3 4 5 6 7 8; do
  printf '\n--- %s\n' "$(date -u '+%H:%M:%S')"
  kubectl get pods -n "$NS" -l "$LABEL" --no-headers \
    -o custom-columns=POD:.metadata.name,READY:.status.containerStatuses[0].ready,PHASE:.status.phase,IP:.status.podIP
  echo "  endpoints :"; endpoints
  sleep 5
done

info "Attente de la fin de la boucle de trafic..."
wait "$BOUCLE_PID"
TOTAL=$(wc -l < "$LOG" | tr -d ' ')
OK=$(grep -c ';200$' "$LOG" || true)
info "Résultat : $TOTAL requêtes, $OK en 200, $(( TOTAL - OK )) erreurs"
if [ "$OK" != "$TOTAL" ]; then grep -v ';200$' "$LOG"; fi
kill "$PF_PID" 2>/dev/null || true; PF_PID=""
pause

titre "3. Retour à l'état nominal (2 réplicas, manifeste)"
kubectl apply -f kubernetes/app/deployment.yaml
kubectl rollout status deployment/"$DEPLOY" -n "$NS" --timeout=180s
sleep 5
kubectl get deployment "$DEPLOY" -n "$NS"
pods
info "Endpoints : 2 adresses attendues"
endpoints
info "Démonstration terminée."
