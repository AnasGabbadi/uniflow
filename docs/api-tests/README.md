# Tests d'API REST — collection Postman (IP-47)

Ce dossier contient une collection Postman qui teste l'API UniFlow **en boîte noire**, contre une API réellement démarrée. Les assertions suivent le [contrat d'API](../api-contract.md), et non l'implémentation.

Elle complète les tests Java de bout en bout (`backend/src/test/java/com/isga/uniflow/api/`), décrits dans [tests.md](../tests.md).

| Fichier | Rôle |
|---|---|
| [`uniflow.postman_collection.json`](uniflow.postman_collection.json) | Collection Postman (format v2.1) |
| [`uniflow-local.postman_environment.json`](uniflow-local.postman_environment.json) | Environnement local : `baseUrl = http://localhost:8080` |
| [`resultats/newman-junit.xml`](resultats/newman-junit.xml) | Preuve d'exécution : rapport JUnit de Newman sur toute la collection |
| [`ecarts-contrat.md`](ecarts-contrat.md) | Registre des écarts entre l'API et le contrat |

## Contenu de la collection

| Dossier | Contenu | Résultat attendu |
|---|---|---|
| `Étudiants` | CRUD, recherche, 400 `VALIDATION` / `REQUETE_INVALIDE`, 404, 409 `EMAIL_DEJA_UTILISE`, champ `type` des erreurs | 0 échec |
| `Formations` | Création (avec et sans description), liste, détail, 404 `RESSOURCE_INTROUVABLE`, modification, étudiants inscrits, suppression (dont la suppression en cascade d'une formation qui a des inscriptions) | 0 échec |
| `Inscriptions` | Inscription, places restantes, 409 `INSCRIPTION_EN_DOUBLE` / `FORMATION_COMPLETE` / `FORMATION_NON_OUVERTE`, 404, liste filtrée par `etudiantId`, réactivation d'une inscription annulée, transitions de statut (200 et 409 `TRANSITION_INTERDITE`) | 0 échec |

Il n'y a plus de dossier d'écarts : tous les écarts relevés par IP-47 sont corrigés ou réglés dans le contrat (voir [ecarts-contrat.md](ecarts-contrat.md)).

Chaque requête vérifie le code HTTP et les champs principaux de la réponse. Pour les erreurs, elle vérifie aussi le format Problem Details du contrat (§6) : `type` (absent ou égal à `about:blank`, RFC 9457 §3.1.1), `title`, `status`, `detail`, `instance`, `code`, et `erreurs` sous forme de tableau de `{champ, message}`.

**Données.** Chaque dossier crée ses propres données, avec des valeurs uniques (horodatage et suffixe aléatoire) : il ne dépend ni du seed `V2__seed_dev.sql` ni des autres dossiers. Les identifiants créés sont enregistrés dans des variables de collection. Chaque dossier se termine par un **nettoyage** qui supprime par `DELETE` tout ce qu'il a créé : d'abord les étudiants (leurs inscriptions sont supprimées en cascade), puis les formations, qui n'ont alors plus d'inscription. La collection peut donc être relancée autant de fois que nécessaire.

## Prérequis

- Node.js (pour `npx`). Newman n'est **pas** installé dans le projet : `npx --yes` le télécharge dans son cache.
- L'API démarrée sur `http://localhost:8080`, par exemple avec la stack Compose, depuis la racine du dépôt (fichier `.env` renseigné, voir `.env.example`) :

  ```bash
  docker compose up --build -d
  curl -s http://localhost:8080/actuator/health     # {"status":"UP",...}
  ```

## Exécution

Commandes à lancer depuis la racine du dépôt (Git Bash ou terminal Linux/macOS).

**Preuve (toute la collection, avec rapport JUnit versionné)** — résultat attendu : 0 échec.

```bash
npx --yes newman run docs/api-tests/uniflow.postman_collection.json \
  -e docs/api-tests/uniflow-local.postman_environment.json \
  --reporters cli,junit --reporter-junit-export docs/api-tests/resultats/newman-junit.xml
```

Pour viser une autre API (Kubernetes, autre port), remplacez l'environnement par `--env-var baseUrl=http://<hôte>:<port>`.

## Import dans Postman

1. **Import** → sélectionner `uniflow.postman_collection.json` et `uniflow-local.postman_environment.json`.
2. Choisir l'environnement **UniFlow — local** en haut à droite.
3. Sur un dossier : **Run folder** (Collection Runner). Les requêtes d'un dossier dépendent les unes des autres : lancez le dossier entier, dans l'ordre, plutôt qu'une requête isolée.

## Si un nouvel écart est constaté

Le dossier `Écarts au contrat (échecs attendus)` a été supprimé une fois vide. Si un nouvel écart au contrat est constaté, recréez ce dossier avec **une requête dont les assertions sont celles du contrat**, accompagnée de ses requêtes `Préparation …` et `Nettoyage …` (qui, elles, doivent réussir). Ce dossier ne doit pas être inclus dans la preuve : lancez alors la preuve avec `--folder "Étudiants" --folder "Formations" --folder "Inscriptions"`. Une fois l'écart corrigé, déplacez la requête dans son dossier normal en suivant la procédure de [ecarts-contrat.md](ecarts-contrat.md#procédure-de-correction-dun-écart).
