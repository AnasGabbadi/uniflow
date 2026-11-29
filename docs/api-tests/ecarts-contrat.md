# Écarts entre l'API et le contrat (IP-47)

Les tests d'API (IP-47) vérifient le [contrat d'API](../api-contract.md), et non l'implémentation. Ce registre liste chaque écart constaté entre l'API et le contrat, avec les tests qui le révèlent.

- Les tests Java d'un écart ouvert sont écrits **strictement d'après le contrat**, puis marqués `@Disabled("Écart E<n> au contrat : … — voir docs/api-tests/ecarts-contrat.md")`. Un `@Disabled` couvre un seul écart.
- La requête Postman d'un écart ouvert se trouve dans le dossier `Écarts au contrat (échecs attendus)` de la [collection](uniflow.postman_collection.json).
- Aucun test n'accepte un comportement contraire au contrat.

Chaque test désactivé a été exécuté une fois en neutralisant `@Disabled` (`-Djunit.jupiter.conditions.deactivate=org.junit.*DisabledCondition`) : **tous échouent**, chacun pour la raison décrite ci-dessous. Ils détectent donc bien l'écart.

## Registre

| N° | Écart | Fichier concerné | Tests Java désactivés | Requête Postman (dossier des écarts) | Ticket Jira | Statut |
|---|---|---|---|---|---|---|
| E1 | Les erreurs des formations ne suivent pas le format Problem Details (§6) : corps `{timestamp, status, message, erreurs}`, sans `title`, `detail`, `instance` ni `code`. `erreurs` y est un objet `{champ: message}`, et non un tableau de `{champ, message}`. Les codes `VALIDATION`, `REQUETE_INVALIDE`, `RESSOURCE_INTROUVABLE`, `INTITULE_DEJA_UTILISE` et `CAPACITE_INSUFFISANTE` ne sont jamais renvoyés pour `/api/formations/**`. | `formation/exception/FormationExceptionHandler.java` (prioritaire avec `@Order(HIGHEST_PRECEDENCE)`). Les exceptions `Formation*Exception` n'héritent pas de `RessourceIntrouvableException` / `ConflitMetierException` : supprimer ce gestionnaire ne suffit pas, elles finiraient en 500. | `FormationApiTest` : `creerAvecUnChampInvalideRenvoie400Validation` (7 cas), `creerAvecDateDeFinAvantDateDeDebutRenvoie400`, `creerSansUneDateRenvoie400` (2 cas), `creerAvecUnCorpsIllisibleRenvoie400RequeteInvalide` (2 cas), `creerAvecUnIntituleDejaUtiliseRenvoie409`, `trouverParIdInconnuRenvoie404`, `trouverParIdNonNumeriqueRenvoie400`, `modifierAvecDesDonneesInvalidesRenvoie400`, `modifierUneFormationInconnueRenvoie404`, `modifierAvecLIntituleDUneAutreFormationRenvoie409`, `modifierAvecUneCapaciteTropFaibleRenvoie409`, `supprimerUneFormationInconnueRenvoie404`, `supprimerAvecUnIdentifiantNonNumeriqueRenvoie400`, `trouverEtudiantsDUneFormationInconnueRenvoie404`. 14 méthodes, 22 cas. Exécution forcée : échec `No value at JSON path "$.title"`. | `E1 : formation inconnue → 404 au format Problem Details` | IP-70 | Ouvert |
| E2 | `dateDebut` et `dateFin` sont obligatoires, alors que l'ancien contrat ne les mentionnait pas. | `formation/dto/FormationRequest.java` | Aucun : le contrat a été mis à jour (§4). La règle est couverte par `FormationApiTest.creerSansUneDateRenvoie400`, désactivé pour E1 seulement. | Aucune | IP-47 (contrat) | Corrigé dans le contrat |
| E3 | `DELETE /api/formations/{id}` refuse (409) la suppression d'une formation qui a des inscriptions. Le contrat (§2) et RG-12 imposent une suppression en cascade (204). | `formation/service/FormationService.java` (`supprimer`), `formation/exception/FormationAvecInscriptionsException.java` | `FormationApiTest.supprimerUneFormationAvecInscriptionsLesSupprimeEnCascade`. Exécution forcée : `Status expected:<204> but was:<409>`. | `E3 : supprimer une formation avec inscriptions → 204 (cascade)` | IP-71 | Ouvert |
| E4 | `GET /api/inscriptions` ignore les filtres `etudiantId`, `formationId` et `statut` (§5) : toutes les inscriptions sont renvoyées. | `inscription/controller/InscriptionController.java` (`lister` sans `@RequestParam`), `inscription/service/InscriptionService.java` | `InscriptionApiTest` : `listerFiltreParEtudiant`, `listerFiltreParFormation`, `listerFiltreParStatut`, `listerAvecLesFiltresCombines`. Exécution forcée : échec des assertions `everyItem` / `contains`. | `E4 : filtre etudiantId de la liste des inscriptions` | IP-72 | Ouvert |
| E5 | Une inscription `ANNULEE` n'est pas réactivée (RG-03, §5) : se réinscrire renvoie 409 `INSCRIPTION_EN_DOUBLE` au lieu de 201 avec la même inscription, `EN_ATTENTE`, à la date du jour. | `inscription/service/InscriptionService.java` (`creer` : `existsByEtudiant_IdAndFormation_Id` ne tient pas compte du statut) | `InscriptionApiTest.reinscrireApresAnnulationReactiveLInscription`. Exécution forcée : `Status expected:<201> but was:<409>`. | `E5 : réinscription après annulation → réactivation (201)` | IP-73 | Ouvert |
| E6 | Aucun contrôle `FORMATION_NON_OUVERTE` : l'inscription à une formation `FERMEE` ou `ARCHIVEE` est acceptée (201 au lieu de 409). | `inscription/service/InscriptionService.java` (`creer`) | `InscriptionApiTest.inscrireAUneFormationNonOuverteRenvoie409` (`FERMEE`, `ARCHIVEE`). Exécution forcée : `Response status expected:<409> but was:<201>`. | `E6 : inscription à une formation FERMEE → 409 FORMATION_NON_OUVERTE` | IP-73 | Ouvert |
| E7 | La réponse formation contient `description`, `dateDebut` et `dateFin`, absents de l'ancien contrat. | `formation/dto/FormationResponse.java` | Aucun : le contrat a été mis à jour (§4). Les champs sont vérifiés par `FormationApiTest`. | Aucune | IP-47 (contrat) | Corrigé dans le contrat |
| E8 | En `PUT`, un `statut` absent conserve le statut actuel, alors que l'ancien contrat indiquait seulement « `OUVERTE` (défaut) ». | `formation/service/FormationService.java` (`modifier`) | Aucun : le contrat a été précisé (§4). Comportement vérifié par `FormationApiTest.modifierSansStatutConserveLeStatutActuel`. | Aucune (vérifié dans le dossier `Formations`) | IP-47 (contrat) | Corrigé dans le contrat |
| E9 | La valeur `CodeErreur.TRANSITION_STATUT_INVALIDE` n'est utilisée nulle part et n'existe pas dans le contrat. Non bloquant. | `erreur/CodeErreur.java` | Aucun (décision d'équipe) | Aucune | IP-70 | Ouvert |
| E10 | Les messages de validation diffèrent de l'exemple du contrat (« Format d'email invalide » au lieu de « doit être une adresse e-mail valide »). L'exemple n'est pas normatif. Non bloquant. | `etudiant/dto/EtudiantRequest.java`, `formation/dto/FormationRequest.java` | Aucun (décision d'équipe) : les tests vérifient `erreurs[].champ`, jamais le texte du message. | Aucune | — | Ouvert |
| E11 | Le champ `type` (`"about:blank"`, §6) est absent de toutes les réponses d'erreur, alors que les exemples du contrat le montrent. Découvert pendant IP-47. **Résolu dans le contrat** (§6) : conformément à la RFC 9457 (§3.1.1), un `type` absent équivaut à `about:blank`. | `erreur/ProblemeApi.java` (aucune modification nécessaire) | Aucun : `ApiTestSupport.problemDetails()` vérifie que `type` est absent ou égal à `about:blank`. Tests dédiés réactivés : `EtudiantApiTest.erreurDeValidationALeTypeAbsentOuAboutBlank`, `EtudiantApiTest.erreurDeConflitALeTypeAbsentOuAboutBlank`, `InscriptionApiTest.erreurIntrouvableALeTypeAbsentOuAboutBlank`. | Aucune : la requête a été déplacée dans le dossier `Étudiants` (`Réponse d'erreur : type absent ou égal à about:blank (RFC 9457)`) | IP-47 (contrat) | Corrigé dans le contrat |

## Tests existants qui contredisent le contrat : `FormationControllerTest`

`backend/src/test/java/com/isga/uniflow/formation/controller/FormationControllerTest.java` n'a **pas** été modifié par IP-47. Ce test MockMvc *standalone* branche directement `FormationExceptionHandler` (`setControllerAdvice`). Il vérifie donc le format actuel des erreurs, contraire au contrat. Les tests suivants devront être réécrits ou supprimés lors de la correction de l'écart indiqué :

| Test | Assertion contraire au contrat | Écart |
|---|---|---|
| `creer_DoitRetourner400SiStatutInconnu` | `$.erreurs.statut` (objet, au lieu d'un tableau `erreurs[].champ`) | E1 |
| `creer_DoitRetourner400SiIntituleEstVide` | `$.message = "Données invalides"`, `$.erreurs.intitule` | E1 |
| `creer_DoitRetourner400SiCapaciteEstNegative` | `$.erreurs.capaciteMax` | E1 |
| `creer_DoitRetourner400SiDatesSontIncoherentes` | `$.message = "Données invalides"` | E1 |
| `creer_DoitRetourner400SiChampsObligatoiresAbsents` | `$.erreurs.intitule`, `$.erreurs.duree`, `$.erreurs.capaciteMax`, `$.erreurs.dateDebut`, `$.erreurs.dateFin` | E1 |
| `creer_DoitRetourner400SiJsonEstIllisible` | `$.message` (au lieu de `code = REQUETE_INVALIDE`) | E1 |
| `creer_DoitRetourner409SiFormationExisteDeja` | `$.message` (au lieu de `code = INTITULE_DEJA_UTILISE`) | E1 |
| `modifier_DoitRetourner404SiIdentifiantInconnu` | `$.message` (au lieu de `code = RESSOURCE_INTROUVABLE`) | E1 |
| `modifier_DoitRetourner400SiDonneesInvalides` | `$.erreurs.duree` | E1 |
| `modifier_DoitRetourner400SiDateDeFinPrecedeLaDateDeDebut` | `$.erreurs.periodeValide` | E1 |
| `modifier_DoitRetourner400SiChampsObligatoiresAbsents` | `$.erreurs.intitule`, `$.erreurs.capaciteMax` | E1 |
| `modifier_DoitRetourner400SiIdentifiantNEstPasUnNombre` | `$.message = "Identifiant invalide : 'abc'"` | E1 |
| `modifier_DoitRetourner409SiIntituleDejaUtilise` | `$.message` (au lieu de `code = INTITULE_DEJA_UTILISE`) | E1 |
| `modifier_DoitRetourner409SiCapaciteInferieureAuxInscriptionsActives` | `$.message` (au lieu de `code = CAPACITE_INSUFFISANTE`) | E1 |
| `trouverParId_DoitRetourner404SiIdentifiantInconnu` | `$.message` (au lieu de `code = RESSOURCE_INTROUVABLE`) | E1 |
| `trouverParId_DoitRetourner400SiIdentifiantNEstPasUnNombre` | `$.message` | E1 |
| `supprimer_DoitRetourner409SiLaFormationADesInscriptions` | 409 et `$.message` pour une formation avec inscriptions (le contrat impose 204 avec cascade) | E3 (et E1) |

Les autres tests de cette classe vérifient seulement des codes HTTP ou des réponses de succès conformes au contrat.

## Procédure de correction d'un écart

1. **Corriger le code** dans `backend/src/main`, dans une branche et une Pull Request dédiées (référence du ticket Jira à reporter dans la colonne `Ticket Jira`).
2. **Retirer le `@Disabled`** des tests Java de l'écart (recherche : `Écart E<n> au contrat`). Ne modifier aucune assertion : si un test échoue encore, c'est le code qui doit changer.
3. Mettre à jour ou supprimer les tests existants qui vérifiaient l'ancien comportement (voir la section `FormationControllerTest` ci-dessus).
4. **Déplacer la requête Postman** `E<n> …` du dossier `Écarts au contrat (échecs attendus)` vers son dossier normal (`Étudiants`, `Formations` ou `Inscriptions`), avec ses éventuelles requêtes de préparation et de nettoyage.
5. Lancer `./mvnw clean verify`, puis la commande de preuve Newman du [README](README.md#exécution) : tout doit être vert. Committer le nouveau `resultats/newman-junit.xml`.
6. **Passer le statut à `Corrigé`** dans ce tableau.
