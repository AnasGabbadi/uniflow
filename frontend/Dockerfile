# ---------- Étape 1 : build Angular ----------
FROM node:22-alpine AS build
WORKDIR /app

# Dépendances d'abord, pour profiter du cache Docker
COPY package.json package-lock.json ./
RUN npm ci

# Code source puis build de production
COPY . .
RUN npm run build -- --configuration production

# ---------- Étape 2 : exécution avec Nginx, sans root ----------
# Image officielle Nginx « unprivileged » : utilisateur nginx (uid 101), port 8080,
# fichiers temporaires et PID dans /tmp. Tag de version précis (Nginx et Alpine), jamais latest.
FROM nginxinc/nginx-unprivileged:1.30.6-alpine3.24

# L'image de base est figée pour la reproductibilité ; apk upgrade applique les correctifs
# de sécurité Alpine publiés depuis sa construction, ce qu'exige le scan Trivy de la CI
# (aucune faille CRITICAL).
# Nginx et ses modules viennent du dépôt nginx.org et sont épinglés en 1.30.6 dans l'image :
# apk upgrade ne les touche pas. On installe donc la version corrigée 1.30.8 depuis ce même
# dépôt (signé, clé déjà présente dans l'image). À retirer quand une image
# nginx-unprivileged 1.30.8 (ou plus) sera publiée : il suffira alors de changer le FROM.
# Retour immédiat à l'utilisateur nginx (uid 101).
USER root
RUN apk upgrade --no-cache \
 && apk add --no-cache -X https://nginx.org/packages/alpine/v3.24/main \
      nginx=1.30.8-r1 \
      nginx-module-geoip=1.30.8-r1 \
      nginx-module-image-filter=1.30.8-r1 \
      nginx-module-njs=1.30.8.1.0.2-r1 \
      nginx-module-xslt=1.30.8-r1
USER 101

# Modèle de configuration : au démarrage, le script envsubst de l'image remplace ${API_UPSTREAM}
# et écrit /etc/nginx/conf.d/default.conf (dossier accessible en écriture à l'utilisateur nginx).
COPY nginx/default.conf.template /etc/nginx/templates/default.conf.template

# En-têtes de sécurité, inclus par chaque bloc de default.conf.template
COPY nginx/security-headers.conf /etc/nginx/snippets/security-headers.conf

# Fichiers statiques produits par Angular (propriétaire root, lecture seule pour nginx : suffisant)
COPY --from=build /app/dist/uniflow-frontend/browser /usr/share/nginx/html

# Adresse de l'API par défaut : le service "app" de Docker Compose.
# Kubernetes la remplace par le Service uniflow-backend (ConfigMap uniflow-config).
ENV API_UPSTREAM=http://app:8080

EXPOSE 8080
