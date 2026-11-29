#!/usr/bin/env sh
# Vérifie que les données PostgreSQL survivent à la recréation du pod.
# Étapes : PVC lié -> écriture d'une ligne -> suppression du pod -> relecture de la ligne.
# Usage, depuis la racine du dépôt :  sh kubernetes/postgres/verifier-persistance.sh
set -eu
NS=uniflow
PSQL='psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -tA'
sql() { kubectl exec -n "$NS" postgres-0 -- sh -c "$PSQL -c \"$1\""; }

echo "1. PVC lié ?"
PHASE=$(kubectl get pvc donnees-postgres-0 -n "$NS" -o jsonpath='{.status.phase}')
echo "   donnees-postgres-0 : $PHASE"
[ "$PHASE" = "Bound" ] || { echo "ECHEC : le PVC n'est pas Bound."; exit 1; }

echo "2. Écriture d'une ligne de test"
MARQUEUR="persistance-$(date +%s)"
sql "CREATE TABLE IF NOT EXISTS test_persistance (valeur text);"
sql "INSERT INTO test_persistance VALUES ('$MARQUEUR');"

echo "3. Suppression du pod postgres-0 (le StatefulSet le recrée)"
kubectl delete pod postgres-0 -n "$NS"
until kubectl get pod postgres-0 -n "$NS" >/dev/null 2>&1; do sleep 1; done
kubectl wait --for=condition=ready pod/postgres-0 -n "$NS" --timeout=180s

echo "4. Relecture de la ligne de test"
TROUVE=$(sql "SELECT valeur FROM test_persistance WHERE valeur = '$MARQUEUR';")
if [ "$TROUVE" = "$MARQUEUR" ]; then
  echo "   OK : la donnée '$MARQUEUR' existe toujours après la recréation du pod."
  sql "DROP TABLE test_persistance;"
else
  echo "ECHEC : la donnée a disparu."; exit 1
fi
