# Incidents simulés suivis comme tickets Jira (IP-56)

Quatre pannes du déploiement Docker sont provoquées volontairement. Chacune est ensuite créée dans Jira comme ticket de type **Bug**, avec son diagnostic et sa correction. Ils servent de preuves pour IP-63 et pour le rapport final.

Règles :

- Marquer chaque ticket avec le label `incident-simule`, pour ne pas le confondre avec un vrai incident.
- Le lier au ticket IP-63 (lien « relates to »).
- Joindre au ticket les captures du symptôme et de la correction.
- Passer le ticket à « Terminé » une fois la panne corrigée, avec un commentaire de résolution.

Avant chaque simulation, partir d'un état propre :

```bash
docker compose down -v
copy .env.example .env     # puis remplir les mots de passe, si le .env n'existe pas
docker compose up -d --build
docker compose ps          # tout fonctionne : c'est l'état de référence
```

## INC-1 : fichier `.env` absent

- **Simulation** : `ren .env .env.bak` puis `docker compose up -d`.
- **Symptôme** : `required variable POSTGRES_PASSWORD is missing a value`. Aucun conteneur n'est créé.
- **Diagnostic** : `dir .env` (introuvable) ; le message cite la variable manquante.
- **Correction** : `ren .env.bak .env` puis `docker compose up -d`.

**Ticket Jira**
- Résumé : `[Incident simulé] Le déploiement Docker échoue : variable POSTGRES_PASSWORD manquante`
- Type : Bug, priorité Medium, label `incident-simule`, lié à IP-63.
- Description :
  ```
  Contexte : démarrage de la stack avec docker compose up sans fichier .env.
  Comportement observé : compose s'arrête avec "required variable POSTGRES_PASSWORD is missing a value".
  Comportement attendu : la stack démarre.
  Cause : le .env (non versionné) est absent du dossier.
  Correction : recréer le .env depuis .env.example et renseigner les mots de passe.
  Vérification : docker compose ps montre db, app et frontend démarrés.
  Prévention : le message d'erreur de compose.yaml indique déjà la variable manquante.
  ```

## INC-2 : mot de passe de la base incohérent

- **Simulation** : avec une base déjà créée, mettre `DB_PASSWORD=mauvais` dans `.env`, puis `docker compose up -d`.
- **Symptôme** : le service `app` redémarre en boucle (`Restarting` dans `docker compose ps`). Les logs contiennent `password authentication failed for user "uniflow"`.
- **Diagnostic** : `docker compose ps`, puis `docker compose logs --tail 50 app`.
- **Correction** : rétablir `DB_PASSWORD` avec la valeur de `POSTGRES_PASSWORD`, puis `docker compose up -d`.

**Ticket Jira**
- Résumé : `[Incident simulé] L'API redémarre en boucle : authentification PostgreSQL refusée`
- Type : Bug, priorité High, label `incident-simule`, lié à IP-63.
- Description :
  ```
  Contexte : DB_PASSWORD modifié dans le .env alors que la base existe déjà.
  Comportement observé : le conteneur app est en Restarting ; les logs indiquent "password authentication failed for user uniflow".
  Comportement attendu : l'API démarre et se connecte à la base.
  Cause : DB_PASSWORD (API) différent de POSTGRES_PASSWORD (base).
  Correction : remettre la même valeur dans les deux variables, puis docker compose up -d.
  Vérification : curl http://localhost:8080/actuator/health renvoie UP.
  Prévention : modifier ces deux variables ensemble ; PostgreSQL garde l'ancien mot de passe dans le volume (docker compose down -v pour repartir d'une base vide).
  ```

## INC-3 : mauvaise adresse de la base (`localhost` au lieu de `db`)

- **Simulation** : dans `.env`, mettre `DB_URL=jdbc:postgresql://localhost:5432/uniflow`, puis `docker compose up -d`.
- **Symptôme** : `app` redémarre ; les logs contiennent `Connection to localhost:5432 refused`.
- **Diagnostic** : `docker compose logs --tail 50 app` ; dans un conteneur, `localhost` désigne le conteneur lui-même.
- **Correction** : `DB_URL=jdbc:postgresql://db:5432/uniflow`, puis `docker compose up -d`.

**Ticket Jira**
- Résumé : `[Incident simulé] L'API ne joint pas la base : DB_URL pointe vers localhost`
- Type : Bug, priorité High, label `incident-simule`, lié à IP-63.
- Description :
  ```
  Contexte : DB_URL configuré avec localhost dans le .env.
  Comportement observé : "Connection to localhost:5432 refused" dans les logs de l'API.
  Comportement attendu : l'API se connecte à PostgreSQL.
  Cause : dans Docker Compose, la base se joint par le nom du service (db), pas par localhost.
  Correction : DB_URL=jdbc:postgresql://db:5432/uniflow.
  Vérification : les logs affichent la fin du démarrage Spring Boot ; /actuator/health renvoie UP.
  Prévention : .env.example documente déjà cette règle.
  ```

## INC-4 : port 8080 déjà utilisé

- **Simulation** : `docker compose down`, puis `docker run -d --name port-occupe -p 8080:80 nginx` et `docker compose up -d`.
- **Symptôme** : `Bind for 0.0.0.0:8080 failed: port is already allocated`. Le service `app` ne démarre pas.
- **Diagnostic** : `docker ps` montre le conteneur `port-occupe` sur le port 8080 ; `netstat -ano | findstr :8080` pour un programme hors Docker.
- **Correction** : `docker rm -f port-occupe` puis `docker compose up -d` (ou `APP_PORT=8081` dans `.env`).

**Ticket Jira**
- Résumé : `[Incident simulé] L'API ne démarre pas : le port 8080 est déjà utilisé`
- Type : Bug, priorité Medium, label `incident-simule`, lié à IP-63.
- Description :
  ```
  Contexte : un autre conteneur occupe le port 8080 de la machine.
  Comportement observé : "Bind for 0.0.0.0:8080 failed: port is already allocated".
  Comportement attendu : l'API est accessible sur http://localhost:8080.
  Cause : conflit de port sur la machine hôte.
  Correction : arrêter le conteneur ou le programme concerné, ou choisir un autre port avec APP_PORT dans le .env.
  Vérification : docker compose ps montre app avec le port publié ; /actuator/health renvoie UP.
  Prévention : le port publié est configurable (APP_PORT).
  ```

## Créer les tickets dans Jira

1. **Créer**, type **Bug**, coller le résumé et la description du ticket.
2. Ajouter le label `incident-simule` et un lien « est lié à » vers IP-63.
3. Joindre les captures : le symptôme (message d'erreur) et la correction (service rétabli).
4. Une fois corrigé, ajouter un commentaire « Résolu : <correction> » et passer le ticket à « Terminé ».
5. Revenir ensuite à l'état propre avec `docker compose down -v` puis `docker compose up -d --build`.
