#!/usr/bin/env sh
# Crée (ou met à jour) le Secret Kubernetes "uniflow-db-secret" à partir de DB_USERNAME et DB_PASSWORD
# du fichier .env. Aucun fichier contenant le mot de passe n'est écrit sur le disque.
# Usage, depuis la racine du dépôt :  sh kubernetes/create-secret.sh
set -eu

ENV_FILE="${1:-.env}"
[ -f "$ENV_FILE" ] || { echo "Fichier $ENV_FILE introuvable (copier .env.example en .env)."; exit 1; }

# Lecture des deux variables sans exécuter le fichier
DB_USERNAME=$(grep -E '^DB_USERNAME=' "$ENV_FILE" | head -n1 | cut -d= -f2-)
DB_PASSWORD=$(grep -E '^DB_PASSWORD=' "$ENV_FILE" | head -n1 | cut -d= -f2-)
[ -n "$DB_USERNAME" ] && [ -n "$DB_PASSWORD" ] || { echo "DB_USERNAME ou DB_PASSWORD manquant dans $ENV_FILE."; exit 1; }
[ "$DB_PASSWORD" != "change_me" ] || { echo "Remplacez change_me par un vrai mot de passe dans $ENV_FILE."; exit 1; }

kubectl create secret generic uniflow-db-secret \
  --namespace uniflow \
  --from-literal=DB_USERNAME="$DB_USERNAME" \
  --from-literal=DB_PASSWORD="$DB_PASSWORD" \
  --dry-run=client -o yaml | kubectl apply -f -
