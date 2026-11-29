package com.isga.uniflow.api;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Tests d'API de bout en bout de /api/inscriptions (contrat : docs/api-contract.md, §5). */
@DisplayName("API Inscriptions (/api/inscriptions)")
class InscriptionApiTest extends ApiTestSupport {

    private static final String URL = "/api/inscriptions";

    // ==================== POST /api/inscriptions ====================

    @Test
    @DisplayName("POST : 201, inscription EN_ATTENTE à la date du jour, avec les résumés étudiant et formation")
    void inscrireRenvoie201AvecLInscriptionEnAttente() throws Exception {
        String email = emailUnique();
        int idEtudiant = creerEtudiant(etudiantJson("Inscrit", "Sara", email));
        String intitule = intituleUnique();
        int idFormation = creerFormationAvecIntitule(intitule);

        MvcResult resultat = envoyer(post(URL), inscriptionJson(idEtudiant, idFormation))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.dateInscription").value(LocalDate.now().toString()))
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"))
                .andExpect(jsonPath("$.etudiant.id").value(idEtudiant))
                .andExpect(jsonPath("$.etudiant.nom").value("Inscrit"))
                .andExpect(jsonPath("$.etudiant.prenom").value("Sara"))
                .andExpect(jsonPath("$.etudiant.email").value(email))
                .andExpect(jsonPath("$.formation.id").value(idFormation))
                .andExpect(jsonPath("$.formation.intitule").value(intitule))
                .andReturn();

        int id = JsonPath.read(resultat.getResponse().getContentAsString(), "$.id");
        assertThat(resultat.getResponse().getHeader("Location")).endsWith(URL + "/" + id);
    }

    @Test
    @DisplayName("POST : l'inscription occupe une place de la formation")
    void inscrireDecrementeLesPlacesRestantes() throws Exception {
        int idFormation = creerFormation(3);
        inscrire(creerEtudiant(), idFormation);

        mvc.perform(get("/api/formations/{id}", idFormation))
                .andExpect(jsonPath("$.placesRestantes").value(2));
    }

    @ParameterizedTest(name = "[{index}] champ {0} absent")
    @CsvSource(delimiter = '|', textBlock = """
            etudiantId  | {"formationId":1}
            formationId | {"etudiantId":1}
            """)
    @DisplayName("POST : 400 VALIDATION si un identifiant manque")
    void inscrireSansIdentifiantRenvoie400Validation(String champ, String json) throws Exception {
        envoyer(post(URL), json)
                .andExpect(problemDetails(400, "VALIDATION", URL))
                .andExpect(erreursSurLesChamps(champ));
    }

    @Test
    @DisplayName("POST : 400 VALIDATION sur les deux champs si le corps est vide")
    void inscrireAvecUnCorpsVideRenvoie400SurLesDeuxChamps() throws Exception {
        envoyer(post(URL), "{}")
                .andExpect(problemDetails(400, "VALIDATION", URL))
                .andExpect(erreursSurLesChamps("etudiantId", "formationId"));
    }

    @Test
    @DisplayName("POST : 400 REQUETE_INVALIDE si le JSON est mal formé")
    void inscrireAvecUnJsonMalFormeRenvoie400() throws Exception {
        envoyer(post(URL), "{\"etudiantId\": ")
                .andExpect(problemDetails(400, "REQUETE_INVALIDE", URL));
    }

    @Test
    @DisplayName("POST : 404 RESSOURCE_INTROUVABLE si l'étudiant n'existe pas")
    void inscrireUnEtudiantInconnuRenvoie404() throws Exception {
        int idFormation = creerFormation(5);

        envoyer(post(URL), inscriptionJson(ID_INCONNU, idFormation))
                .andExpect(problemDetails(404, "RESSOURCE_INTROUVABLE", URL));
    }

    @Test
    @DisplayName("POST : 404 RESSOURCE_INTROUVABLE si la formation n'existe pas")
    void inscrireAUneFormationInconnueRenvoie404() throws Exception {
        int idEtudiant = creerEtudiant();

        envoyer(post(URL), inscriptionJson(idEtudiant, ID_INCONNU))
                .andExpect(problemDetails(404, "RESSOURCE_INTROUVABLE", URL));
    }

    @ParameterizedTest(name = "[{index}] inscription existante {0}")
    @CsvSource({"EN_ATTENTE", "VALIDEE"})
    @DisplayName("POST : 409 INSCRIPTION_EN_DOUBLE si l'étudiant a déjà une inscription active")
    void inscrireDeuxFoisRenvoie409EnDouble(String statutExistant) throws Exception {
        int idEtudiant = creerEtudiant();
        int idFormation = creerFormation(5);
        int existante = inscrire(idEtudiant, idFormation);
        if (!"EN_ATTENTE".equals(statutExistant)) {
            changerStatut(existante, statutExistant);
        }

        envoyer(post(URL), inscriptionJson(idEtudiant, idFormation))
                .andExpect(problemDetails(409, "INSCRIPTION_EN_DOUBLE", URL));

        // Le doublon refusé ne consomme pas de place.
        mvc.perform(get("/api/formations/{id}", idFormation))
                .andExpect(jsonPath("$.placesRestantes").value(4));
    }

    @Test
    @DisplayName("POST : 409 FORMATION_COMPLETE s'il ne reste plus de place")
    void inscrireAUneFormationCompleteRenvoie409() throws Exception {
        int idFormation = creerFormation(1);
        inscrire(creerEtudiant(), idFormation);

        envoyer(post(URL), inscriptionJson(creerEtudiant(), idFormation))
                .andExpect(problemDetails(409, "FORMATION_COMPLETE", URL));
    }

    @Test
    @DisplayName("POST : une annulation libère la place pour un autre étudiant")
    void uneAnnulationLibereUnePlace() throws Exception {
        int idFormation = creerFormation(1);
        changerStatut(inscrire(creerEtudiant(), idFormation), "ANNULEE");

        envoyer(post(URL), inscriptionJson(creerEtudiant(), idFormation))
                .andExpect(status().isCreated());
    }

    @Disabled("Écart E5 au contrat : une inscription ANNULEE n'est pas réactivée (409 INSCRIPTION_EN_DOUBLE au lieu de 201) — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("POST : une inscription annulée est réactivée (même id, EN_ATTENTE, date du jour) — RG-03")
    void reinscrireApresAnnulationReactiveLInscription() throws Exception {
        int idEtudiant = creerEtudiant();
        int idFormation = creerFormation(5);
        int idInscription = inscrire(idEtudiant, idFormation);
        changerStatut(idInscription, "ANNULEE");

        envoyer(post(URL), inscriptionJson(idEtudiant, idFormation))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(idInscription))
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"))
                .andExpect(jsonPath("$.dateInscription").value(LocalDate.now().toString()));

        mvc.perform(get("/api/formations/{id}", idFormation))
                .andExpect(jsonPath("$.placesRestantes").value(4));
    }

    @Disabled("Écart E6 au contrat : l'inscription à une formation FERMEE ou ARCHIVEE est acceptée (201 au lieu de 409 FORMATION_NON_OUVERTE) — voir docs/api-tests/ecarts-contrat.md")
    @ParameterizedTest(name = "[{index}] formation {0}")
    @CsvSource({"FERMEE", "ARCHIVEE"})
    @DisplayName("POST : 409 FORMATION_NON_OUVERTE si la formation est FERMEE ou ARCHIVEE")
    void inscrireAUneFormationNonOuverteRenvoie409(String statutFormation) throws Exception {
        int idFormation = creerFormation(5, statutFormation);

        envoyer(post(URL), inscriptionJson(creerEtudiant(), idFormation))
                .andExpect(problemDetails(409, "FORMATION_NON_OUVERTE", URL));
    }

    // ==================== GET /api/inscriptions ====================

    @Test
    @DisplayName("GET liste : 200, tableau contenant l'inscription créée")
    void listerContientLInscriptionCreee() throws Exception {
        int id = inscrire(creerEtudiant(), creerFormation(5));

        mvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[*].id", hasItem(id)));
    }

    @Disabled("Écart E4 au contrat : le filtre etudiantId de GET /api/inscriptions est ignoré — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("GET liste : filtre etudiantId")
    void listerFiltreParEtudiant() throws Exception {
        Jeu jeu = creerJeuDeDonnees();

        mvc.perform(get(URL).param("etudiantId", String.valueOf(jeu.etudiant1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].etudiant.id", everyItem(is(jeu.etudiant1))))
                .andExpect(jsonPath("$[*].id", containsInAnyOrder(jeu.e1f1, jeu.e1f2)));
    }

    @Disabled("Écart E4 au contrat : le filtre formationId de GET /api/inscriptions est ignoré — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("GET liste : filtre formationId")
    void listerFiltreParFormation() throws Exception {
        Jeu jeu = creerJeuDeDonnees();

        mvc.perform(get(URL).param("formationId", String.valueOf(jeu.formation1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].formation.id", everyItem(is(jeu.formation1))))
                .andExpect(jsonPath("$[*].id", containsInAnyOrder(jeu.e1f1, jeu.e2f1)));
    }

    @Disabled("Écart E4 au contrat : le filtre statut de GET /api/inscriptions est ignoré — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("GET liste : filtre statut")
    void listerFiltreParStatut() throws Exception {
        Jeu jeu = creerJeuDeDonnees();

        mvc.perform(get(URL).param("statut", "VALIDEE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].statut", everyItem(is("VALIDEE"))))
                .andExpect(jsonPath("$[*].id", hasItems(jeu.e1f2)))
                .andExpect(jsonPath("$[*].id", not(hasItem(jeu.e1f1))));
    }

    @Disabled("Écart E4 au contrat : les filtres combinés de GET /api/inscriptions sont ignorés — voir docs/api-tests/ecarts-contrat.md")
    @Test
    @DisplayName("GET liste : filtres etudiantId, formationId et statut combinés")
    void listerAvecLesFiltresCombines() throws Exception {
        Jeu jeu = creerJeuDeDonnees();

        mvc.perform(get(URL)
                        .param("etudiantId", String.valueOf(jeu.etudiant1))
                        .param("formationId", String.valueOf(jeu.formation2))
                        .param("statut", "VALIDEE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(jeu.e1f2)));

        mvc.perform(get(URL)
                        .param("etudiantId", String.valueOf(jeu.etudiant1))
                        .param("formationId", String.valueOf(jeu.formation1))
                        .param("statut", "VALIDEE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    // ==================== GET /api/inscriptions/{id} ====================

    @Test
    @DisplayName("GET détail : 200 avec l'inscription demandée")
    void trouverParIdRenvoieLInscription() throws Exception {
        int idEtudiant = creerEtudiant();
        int idFormation = creerFormation(5);
        int id = inscrire(idEtudiant, idFormation);

        mvc.perform(get(URL + "/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"))
                .andExpect(jsonPath("$.dateInscription").value(LocalDate.now().toString()))
                .andExpect(jsonPath("$.etudiant.id").value(idEtudiant))
                .andExpect(jsonPath("$.formation.id").value(idFormation));
    }

    @Test
    @DisplayName("GET détail : 404 RESSOURCE_INTROUVABLE si l'identifiant est inconnu")
    void trouverParIdInconnuRenvoie404() throws Exception {
        mvc.perform(get(URL + "/{id}", ID_INCONNU))
                .andExpect(problemDetails(404, "RESSOURCE_INTROUVABLE", URL + "/" + ID_INCONNU));
    }

    @Test
    @DisplayName("GET détail : la réponse 404 RESSOURCE_INTROUVABLE a un type absent ou égal à about:blank (RFC 9457)")
    void erreurIntrouvableALeTypeAbsentOuAboutBlank() throws Exception {
        mvc.perform(get(URL + "/{id}", ID_INCONNU))
                .andExpect(problemDetails(404, "RESSOURCE_INTROUVABLE", URL + "/" + ID_INCONNU))
                .andExpect(typeAbsentOuAboutBlank());
    }

    @Test
    @DisplayName("GET détail : 400 REQUETE_INVALIDE si l'identifiant n'est pas un nombre")
    void trouverParIdNonNumeriqueRenvoie400() throws Exception {
        mvc.perform(get(URL + "/abc"))
                .andExpect(problemDetails(400, "REQUETE_INVALIDE", URL + "/abc"));
    }

    // ==================== PATCH /api/inscriptions/{id}/statut ====================

    @ParameterizedTest(name = "[{index}] {0} -> {1}")
    @CsvSource({
            "EN_ATTENTE, VALIDEE",
            "EN_ATTENTE, ANNULEE",
            "VALIDEE,    ANNULEE"
    })
    @DisplayName("PATCH statut : 200 pour une transition autorisée")
    void changerStatutAutoriseRenvoie200(String depart, String cible) throws Exception {
        int id = inscriptionAuStatut(depart);

        envoyer(patch(URL + "/{id}/statut", id), statutJson(cible))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.statut").value(cible));

        mvc.perform(get(URL + "/{id}", id))
                .andExpect(jsonPath("$.statut").value(cible));
    }

    @ParameterizedTest(name = "[{index}] {0} -> {1}")
    @CsvSource({
            "VALIDEE, VALIDEE",
            "ANNULEE, VALIDEE",
            "ANNULEE, ANNULEE"
    })
    @DisplayName("PATCH statut : 409 TRANSITION_INTERDITE pour une transition interdite")
    void changerStatutInterditRenvoie409(String depart, String cible) throws Exception {
        int id = inscriptionAuStatut(depart);
        String chemin = URL + "/" + id + "/statut";

        envoyer(patch(chemin), statutJson(cible))
                .andExpect(problemDetails(409, "TRANSITION_INTERDITE", chemin));

        mvc.perform(get(URL + "/{id}", id))
                .andExpect(jsonPath("$.statut").value(depart));
    }

    @Test
    @DisplayName("PATCH statut : 404 RESSOURCE_INTROUVABLE si l'inscription est inconnue")
    void changerStatutDUneInscriptionInconnueRenvoie404() throws Exception {
        String chemin = URL + "/" + ID_INCONNU + "/statut";

        envoyer(patch(chemin), statutJson("VALIDEE"))
                .andExpect(problemDetails(404, "RESSOURCE_INTROUVABLE", chemin));
    }

    @Test
    @DisplayName("PATCH statut : 400 VALIDATION si le statut est absent")
    void changerStatutSansStatutRenvoie400Validation() throws Exception {
        int id = inscriptionAuStatut("EN_ATTENTE");
        String chemin = URL + "/" + id + "/statut";

        envoyer(patch(chemin), "{}")
                .andExpect(problemDetails(400, "VALIDATION", chemin))
                .andExpect(erreursSurLesChamps("statut"));
    }

    @Test
    @DisplayName("PATCH statut : 400 REQUETE_INVALIDE si le statut n'existe pas")
    void changerStatutAvecUnStatutInconnuRenvoie400() throws Exception {
        int id = inscriptionAuStatut("EN_ATTENTE");
        String chemin = URL + "/" + id + "/statut";

        envoyer(patch(chemin), statutJson("TERMINEE"))
                .andExpect(problemDetails(400, "REQUETE_INVALIDE", chemin));
    }

    // ---------- Outils ----------

    private int creerFormationAvecIntitule(String intitule) throws Exception {
        String reponse = envoyer(post("/api/formations"), formationJson(intitule, 5))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.id");
    }

    /** Crée une inscription et l'amène au statut demandé par des transitions autorisées. */
    private int inscriptionAuStatut(String statut) throws Exception {
        int id = inscrire(creerEtudiant(), creerFormation(5));
        if (!"EN_ATTENTE".equals(statut)) {
            changerStatut(id, statut);
        }
        return id;
    }

    /** Deux étudiants, deux formations, trois inscriptions de statuts différents. */
    private record Jeu(int etudiant1, int etudiant2, int formation1, int formation2,
                       int e1f1, int e1f2, int e2f1) {
    }

    private Jeu creerJeuDeDonnees() throws Exception {
        int etudiant1 = creerEtudiant();
        int etudiant2 = creerEtudiant();
        int formation1 = creerFormation(5);
        int formation2 = creerFormation(5);
        int e1f1 = inscrire(etudiant1, formation1);                 // EN_ATTENTE
        int e1f2 = inscrire(etudiant1, formation2);
        changerStatut(e1f2, "VALIDEE");                              // VALIDEE
        int e2f1 = inscrire(etudiant2, formation1);
        changerStatut(e2f1, "ANNULEE");                              // ANNULEE
        return new Jeu(etudiant1, etudiant2, formation1, formation2, e1f1, e1f2, e2f1);
    }
}
