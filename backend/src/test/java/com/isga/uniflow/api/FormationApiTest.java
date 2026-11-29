package com.isga.uniflow.api;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests d'API de bout en bout de /api/formations (contrat : docs/api-contract.md, §4).
 *
 * Tous les cas d'erreur des formations sont désactivés (écart E1) : FormationExceptionHandler
 * répond hors du format Problem Details du contrat (§6). Ils sont écrits d'après le contrat :
 * le correctif n'aura qu'à retirer le {@code @Disabled}.
 */
@DisplayName("API Formations (/api/formations)")
class FormationApiTest extends ApiTestSupport {

    private static final String URL = "/api/formations";

    // ==================== POST /api/formations ====================

    @Test
    @DisplayName("POST : crée la formation (201) avec tous les champs du contrat, OUVERTE par défaut")
    void creerRenvoie201AvecLaFormationComplete() throws Exception {
        String intitule = intituleUnique();
        String json = """
                {"intitule":"%s","description":"Conteneurisation et orchestration.","duree":40,
                 "capaciteMax":25,"dateDebut":"2027-01-10","dateFin":"2027-01-20"}
                """.formatted(intitule);

        MvcResult resultat = envoyer(post(URL), json)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.intitule").value(intitule))
                .andExpect(jsonPath("$.description").value("Conteneurisation et orchestration."))
                .andExpect(jsonPath("$.duree").value(40))
                .andExpect(jsonPath("$.capaciteMax").value(25))
                .andExpect(jsonPath("$.dateDebut").value("2027-01-10"))
                .andExpect(jsonPath("$.dateFin").value("2027-01-20"))
                .andExpect(jsonPath("$.statut").value("OUVERTE"))
                .andExpect(jsonPath("$.placesRestantes").value(25))
                .andReturn();

        int id = JsonPath.read(resultat.getResponse().getContentAsString(), "$.id");
        assertThat(resultat.getResponse().getHeader("Location")).endsWith(URL + "/" + id);
    }

    @Test
    @DisplayName("POST : description absente = null dans la réponse")
    void creerSansDescriptionRenvoieDescriptionNull() throws Exception {
        envoyer(post(URL), formationJson(intituleUnique(), 10))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value(nullValue()));
    }

    @Test
    @DisplayName("POST : une date de fin égale à la date de début est acceptée")
    void creerAvecDateDeFinEgaleALaDateDeDebutRenvoie201() throws Exception {
        String json = """
                {"intitule":"%s","duree":7,"capaciteMax":10,"dateDebut":"2027-05-05","dateFin":"2027-05-05"}
                """.formatted(intituleUnique());

        envoyer(post(URL), json)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dateDebut").value("2027-05-05"))
                .andExpect(jsonPath("$.dateFin").value("2027-05-05"));
    }

    @ParameterizedTest(name = "[{index}] statut {0}")
    @CsvSource({"OUVERTE", "FERMEE", "ARCHIVEE"})
    @DisplayName("POST : le statut fourni est enregistré")
    void creerAvecUnStatutFourniLEnregistre(String statut) throws Exception {
        envoyer(post(URL), formationJson(intituleUnique(), 10, statut))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value(statut));
    }

    @Disabled("Écart E1 au contrat : erreurs des formations hors format Problem Details (pas de code ni d'instance) — voir docs/api-tests/ecarts-contrat.md")
    @ParameterizedTest(name = "[{index}] champ {0} invalide")
    @CsvSource(delimiter = '|', textBlock = """
            intitule    | {"intitule":"","duree":20,"capaciteMax":10,"dateDebut":"2027-03-01","dateFin":"2027-03-15"}
            intitule    | {"duree":20,"capaciteMax":10,"dateDebut":"2027-03-01","dateFin":"2027-03-15"}
            duree       | {"intitule":"%s","duree":0,"capaciteMax":10,"dateDebut":"2027-03-01","dateFin":"2027-03-15"}
            duree       | {"intitule":"%s","capaciteMax":10,"dateDebut":"2027-03-01","dateFin":"2027-03-15"}
            capaciteMax | {"intitule":"%s","duree":20,"capaciteMax":-1,"dateDebut":"2027-03-01","dateFin":"2027-03-15"}
            capaciteMax | {"intitule":"%s","duree":20,"dateDebut":"2027-03-01","dateFin":"2027-03-15"}
            statut      | {"intitule":"%s","duree":20,"capaciteMax":10,"dateDebut":"2027-03-01","dateFin":"2027-03-15","statut":"INCONNU"}
            """)
    @DisplayName("POST : 400 VALIDATION, avec le champ fautif dans erreurs")
    void creerAvecUnChampInvalideRenvoie400Validation(String champ, String modele) throws Exception {
        envoyer(post(URL), modele.formatted(intituleUnique()))
                .andExpect(problemDetails(400, "VALIDATION", URL))
                .andExpect(erreursSurLesChamps(champ));
    }

    @Disabled("Écart E1 au contrat : erreurs des formations hors format Problem Details (pas de code ni d'instance) — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("POST : 400 VALIDATION (champ periodeValide) si la date de fin précède la date de début")
    void creerAvecDateDeFinAvantDateDeDebutRenvoie400() throws Exception {
        String json = """
                {"intitule":"%s","duree":20,"capaciteMax":10,"dateDebut":"2027-03-15","dateFin":"2027-03-01"}
                """.formatted(intituleUnique());

        envoyer(post(URL), json)
                .andExpect(problemDetails(400, "VALIDATION", URL))
                .andExpect(erreursSurLesChamps("periodeValide"));
    }

    @Disabled("Écart E1 au contrat : erreurs des formations hors format Problem Details (pas de code ni d'instance) — voir docs/api-tests/ecarts-contrat.md")
    @ParameterizedTest(name = "[{index}] {0} absente")
    @CsvSource(delimiter = '|', textBlock = """
            dateDebut | {"intitule":"%s","duree":20,"capaciteMax":10,"dateFin":"2027-03-15"}
            dateFin   | {"intitule":"%s","duree":20,"capaciteMax":10,"dateDebut":"2027-03-01"}
            """)
    @DisplayName("POST : 400 VALIDATION si une date obligatoire manque")
    void creerSansUneDateRenvoie400(String champ, String modele) throws Exception {
        envoyer(post(URL), modele.formatted(intituleUnique()))
                .andExpect(problemDetails(400, "VALIDATION", URL))
                .andExpect(erreursSurLesChamps(champ));
    }

    @Disabled("Écart E1 au contrat : erreurs des formations hors format Problem Details (pas de code ni d'instance) — voir docs/api-tests/ecarts-contrat.md")
    @ParameterizedTest(name = "[{index}] {0}")
    @CsvSource(delimiter = '|', textBlock = """
            JSON mal formé          | {"intitule": "Test",
            date au mauvais format  | {"intitule":"%s","duree":20,"capaciteMax":10,"dateDebut":"01/03/2027","dateFin":"2027-03-15"}
            """)
    @DisplayName("POST : 400 REQUETE_INVALIDE si le corps est illisible")
    void creerAvecUnCorpsIllisibleRenvoie400RequeteInvalide(String cas, String modele) throws Exception {
        envoyer(post(URL), modele.formatted(intituleUnique()))
                .andExpect(problemDetails(400, "REQUETE_INVALIDE", URL));
    }

    @Disabled("Écart E1 au contrat : erreurs des formations hors format Problem Details (pas de code ni d'instance) — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("POST : 409 INTITULE_DEJA_UTILISE si l'intitulé existe déjà")
    void creerAvecUnIntituleDejaUtiliseRenvoie409() throws Exception {
        String intitule = intituleUnique();
        envoyer(post(URL), formationJson(intitule, 10)).andExpect(status().isCreated());

        envoyer(post(URL), formationJson(intitule, 10))
                .andExpect(problemDetails(409, "INTITULE_DEJA_UTILISE", URL));
    }

    // ==================== GET /api/formations ====================

    @Test
    @DisplayName("GET liste : 200, tableau contenant la formation créée avec ses places restantes")
    void listerContientLaFormationCreee() throws Exception {
        int id = creerFormation(8);

        mvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[*].id", hasItem(id)))
                .andExpect(jsonPath("$[?(@.id == %d)].placesRestantes".formatted(id), hasItem(8)));
    }

    // ==================== GET /api/formations/{id} ====================

    @Test
    @DisplayName("GET détail : 200 avec tous les champs du contrat")
    void trouverParIdRenvoieLaFormation() throws Exception {
        String intitule = intituleUnique();
        int id = envoyerEtLireId(formationJson(intitule, 12));

        mvc.perform(get(URL + "/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.intitule").value(intitule))
                .andExpect(jsonPath("$.description").value(nullValue()))
                .andExpect(jsonPath("$.duree").value(20))
                .andExpect(jsonPath("$.capaciteMax").value(12))
                .andExpect(jsonPath("$.dateDebut").value("2027-03-01"))
                .andExpect(jsonPath("$.dateFin").value("2027-03-15"))
                .andExpect(jsonPath("$.statut").value("OUVERTE"))
                .andExpect(jsonPath("$.placesRestantes").value(12));
    }

    @Test
    @DisplayName("GET détail : placesRestantes ne compte que les inscriptions EN_ATTENTE et VALIDEE")
    void placesRestantesNeComptentQueLesInscriptionsActives() throws Exception {
        int idFormation = creerFormation(5);
        inscrire(creerEtudiant(), idFormation);                                   // EN_ATTENTE
        changerStatut(inscrire(creerEtudiant(), idFormation), "VALIDEE");          // VALIDEE
        changerStatut(inscrire(creerEtudiant(), idFormation), "ANNULEE");          // ANNULEE

        mvc.perform(get(URL + "/{id}", idFormation))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capaciteMax").value(5))
                .andExpect(jsonPath("$.placesRestantes").value(3));
    }

    @Disabled("Écart E1 au contrat : erreurs des formations hors format Problem Details (pas de code ni d'instance) — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("GET détail : 404 RESSOURCE_INTROUVABLE si l'identifiant est inconnu")
    void trouverParIdInconnuRenvoie404() throws Exception {
        mvc.perform(get(URL + "/{id}", ID_INCONNU))
                .andExpect(problemDetails(404, "RESSOURCE_INTROUVABLE", URL + "/" + ID_INCONNU));
    }

    @Disabled("Écart E1 au contrat : erreurs des formations hors format Problem Details (pas de code ni d'instance) — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("GET détail : 400 REQUETE_INVALIDE si l'identifiant n'est pas un nombre")
    void trouverParIdNonNumeriqueRenvoie400() throws Exception {
        mvc.perform(get(URL + "/abc"))
                .andExpect(problemDetails(400, "REQUETE_INVALIDE", URL + "/abc"));
    }

    // ==================== PUT /api/formations/{id} ====================

    @Test
    @DisplayName("PUT : 200 avec la formation modifiée, puis relue à l'identique")
    void modifierRenvoie200EtEnregistreLesModifications() throws Exception {
        int id = creerFormation(10);
        String intitule = intituleUnique();
        String json = """
                {"intitule":"%s","description":"Nouvelle description","duree":35,"capaciteMax":30,
                 "dateDebut":"2027-06-01","dateFin":"2027-06-30","statut":"FERMEE"}
                """.formatted(intitule);

        envoyer(put(URL + "/{id}", id), json)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.intitule").value(intitule))
                .andExpect(jsonPath("$.description").value("Nouvelle description"))
                .andExpect(jsonPath("$.duree").value(35))
                .andExpect(jsonPath("$.capaciteMax").value(30))
                .andExpect(jsonPath("$.dateDebut").value("2027-06-01"))
                .andExpect(jsonPath("$.dateFin").value("2027-06-30"))
                .andExpect(jsonPath("$.statut").value("FERMEE"))
                .andExpect(jsonPath("$.placesRestantes").value(30));

        mvc.perform(get(URL + "/{id}", id))
                .andExpect(jsonPath("$.intitule").value(intitule))
                .andExpect(jsonPath("$.statut").value("FERMEE"));
    }

    @Test
    @DisplayName("PUT : un statut absent laisse le statut actuel inchangé")
    void modifierSansStatutConserveLeStatutActuel() throws Exception {
        int id = creerFormation(10, "FERMEE");

        envoyer(put(URL + "/{id}", id), formationJson(intituleUnique(), 15))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("FERMEE"))
                .andExpect(jsonPath("$.capaciteMax").value(15));
    }

    @Test
    @DisplayName("PUT : 200 si la capacité est égale au nombre d'inscriptions actives")
    void modifierAvecUneCapaciteEgaleAuxInscriptionsActivesRenvoie200() throws Exception {
        int id = creerFormation(5);
        inscrire(creerEtudiant(), id);
        inscrire(creerEtudiant(), id);

        envoyer(put(URL + "/{id}", id), formationJson(intituleUnique(), 2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capaciteMax").value(2))
                .andExpect(jsonPath("$.placesRestantes").value(0));
    }

    @Disabled("Écart E1 au contrat : erreurs des formations hors format Problem Details (pas de code ni d'instance) — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("PUT : 400 VALIDATION si les données sont invalides")
    void modifierAvecDesDonneesInvalidesRenvoie400() throws Exception {
        int id = creerFormation(10);
        String json = """
                {"intitule":"","duree":-5,"capaciteMax":10,"dateDebut":"2027-03-01","dateFin":"2027-03-15"}
                """;

        envoyer(put(URL + "/{id}", id), json)
                .andExpect(problemDetails(400, "VALIDATION", URL + "/" + id))
                .andExpect(erreursSurLesChamps("intitule", "duree"));
    }

    @Disabled("Écart E1 au contrat : erreurs des formations hors format Problem Details (pas de code ni d'instance) — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("PUT : 404 RESSOURCE_INTROUVABLE si l'identifiant est inconnu")
    void modifierUneFormationInconnueRenvoie404() throws Exception {
        envoyer(put(URL + "/{id}", ID_INCONNU), formationJson(intituleUnique(), 10))
                .andExpect(problemDetails(404, "RESSOURCE_INTROUVABLE", URL + "/" + ID_INCONNU));
    }

    @Disabled("Écart E1 au contrat : erreurs des formations hors format Problem Details (pas de code ni d'instance) — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("PUT : 409 INTITULE_DEJA_UTILISE si l'intitulé appartient à une autre formation")
    void modifierAvecLIntituleDUneAutreFormationRenvoie409() throws Exception {
        String intitulePris = intituleUnique();
        envoyerEtLireId(formationJson(intitulePris, 10));
        int id = creerFormation(10);

        envoyer(put(URL + "/{id}", id), formationJson(intitulePris, 10))
                .andExpect(problemDetails(409, "INTITULE_DEJA_UTILISE", URL + "/" + id));
    }

    @Disabled("Écart E1 au contrat : erreurs des formations hors format Problem Details (pas de code ni d'instance) — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("PUT : 409 CAPACITE_INSUFFISANTE si la capacité passe sous les inscriptions actives")
    void modifierAvecUneCapaciteTropFaibleRenvoie409() throws Exception {
        int id = creerFormation(5);
        inscrire(creerEtudiant(), id);
        inscrire(creerEtudiant(), id);

        envoyer(put(URL + "/{id}", id), formationJson(intituleUnique(), 1))
                .andExpect(problemDetails(409, "CAPACITE_INSUFFISANTE", URL + "/" + id));
    }

    // ==================== DELETE /api/formations/{id} ====================

    @Test
    @DisplayName("DELETE : 204 sans contenu pour une formation sans inscription, puis 404")
    void supprimerRenvoie204PuisLaFormationEstIntrouvable() throws Exception {
        int id = creerFormation(10);

        mvc.perform(delete(URL + "/{id}", id))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        // Seul le statut est vérifié ici : le format de ce 404 relève du test dédié (écart E1).
        mvc.perform(get(URL + "/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Disabled("Écart E3 au contrat : DELETE d'une formation avec inscriptions renvoie 409 au lieu de 204 avec cascade — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("DELETE : 204 et suppression en cascade des inscriptions de la formation")
    void supprimerUneFormationAvecInscriptionsLesSupprimeEnCascade() throws Exception {
        int idFormation = creerFormation(5);
        int enAttente = inscrire(creerEtudiant(), idFormation);
        int annulee = inscrire(creerEtudiant(), idFormation);
        changerStatut(annulee, "ANNULEE");

        mvc.perform(delete(URL + "/{id}", idFormation))
                .andExpect(status().isNoContent());

        mvc.perform(get(URL + "/{id}", idFormation))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/inscriptions/{id}", enAttente))
                .andExpect(problemDetails(404, "RESSOURCE_INTROUVABLE", "/api/inscriptions/" + enAttente));
        mvc.perform(get("/api/inscriptions/{id}", annulee))
                .andExpect(problemDetails(404, "RESSOURCE_INTROUVABLE", "/api/inscriptions/" + annulee));
    }

    @Disabled("Écart E1 au contrat : erreurs des formations hors format Problem Details (pas de code ni d'instance) — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("DELETE : 404 RESSOURCE_INTROUVABLE si l'identifiant est inconnu")
    void supprimerUneFormationInconnueRenvoie404() throws Exception {
        mvc.perform(delete(URL + "/{id}", ID_INCONNU))
                .andExpect(problemDetails(404, "RESSOURCE_INTROUVABLE", URL + "/" + ID_INCONNU));
    }

    @Disabled("Écart E1 au contrat : erreurs des formations hors format Problem Details (pas de code ni d'instance) — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("DELETE : 400 REQUETE_INVALIDE si l'identifiant n'est pas un nombre")
    void supprimerAvecUnIdentifiantNonNumeriqueRenvoie400() throws Exception {
        mvc.perform(delete(URL + "/abc"))
                .andExpect(problemDetails(400, "REQUETE_INVALIDE", URL + "/abc"));
    }

    // ==================== GET /api/formations/{id}/etudiants ====================

    @Test
    @DisplayName("GET étudiants : 200 avec les seuls étudiants EN_ATTENTE ou VALIDEE, au format Etudiant")
    void trouverEtudiantsRenvoieLesInscritsActifs() throws Exception {
        int idFormation = creerFormation(5);
        int enAttente = creerEtudiant();
        int validee = creerEtudiant();
        int annulee = creerEtudiant();
        inscrire(enAttente, idFormation);
        changerStatut(inscrire(validee, idFormation), "VALIDEE");
        changerStatut(inscrire(annulee, idFormation), "ANNULEE");

        mvc.perform(get(URL + "/{id}/etudiants", idFormation))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", containsInAnyOrder(enAttente, validee)))
                .andExpect(jsonPath("$[0].nom").isString())
                .andExpect(jsonPath("$[0].prenom").isString())
                .andExpect(jsonPath("$[0].email").isString());
    }

    @Test
    @DisplayName("GET étudiants : tableau vide [] si personne n'est inscrit")
    void trouverEtudiantsSansInscritRenvoieUnTableauVide() throws Exception {
        int idFormation = creerFormation(5);

        mvc.perform(get(URL + "/{id}/etudiants", idFormation))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Disabled("Écart E1 au contrat : erreurs des formations hors format Problem Details (pas de code ni d'instance) — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("GET étudiants : 404 RESSOURCE_INTROUVABLE si la formation est inconnue")
    void trouverEtudiantsDUneFormationInconnueRenvoie404() throws Exception {
        mvc.perform(get(URL + "/{id}/etudiants", ID_INCONNU))
                .andExpect(problemDetails(404, "RESSOURCE_INTROUVABLE", URL + "/" + ID_INCONNU + "/etudiants"));
    }

    // ---------- Outils ----------

    private int envoyerEtLireId(String json) throws Exception {
        String reponse = envoyer(post(URL), json)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.id");
    }
}
