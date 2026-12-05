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
# fichiers temporaires et PID dans /tmp. Tag de version précis, jamais latest.
FROM nginxinc/nginx-unprivileged:1.28-alpine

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
