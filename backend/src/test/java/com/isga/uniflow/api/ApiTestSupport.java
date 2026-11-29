package com.isga.uniflow.api;

import com.isga.uniflow.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;

import static com.isga.uniflow.TestData.unique;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.isA;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Socle des tests d'API de bout en bout (IP-47) : requête HTTP simulée par MockMvc -> contrôleur
 * -> gestionnaires d'erreurs réels -> service -> PostgreSQL (Testcontainers). Aucun mock.
 *
 * Les assertions suivent docs/api-contract.md, et non l'implémentation. Un test qui révèle un écart
 * au contrat est marqué {@code @Disabled("Écart E<n> ...")} : voir docs/api-tests/ecarts-contrat.md.
 *
 * Les requêtes ne sont pas annulées (chaque appel HTTP a sa propre transaction) : toutes les données
 * sont créées par l'API avec des valeurs uniques, et seules ces données sont vérifiées.
 * Aucun test ne dépend du seed V2 ni d'un total global.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
abstract class ApiTestSupport {

    /** Identifiant qui n'existe dans aucune table (colonne INTEGER, séquence loin de cette valeur). */
    protected static final int ID_INCONNU = Integer.MAX_VALUE;

    /** Titre imposé par le contrat (§6) pour chaque code d'erreur, quand le contrat le fixe. */
    private static final Map<String, String> TITRES = Map.ofEntries(
            Map.entry("VALIDATION", "Données invalides"),
            Map.entry("RESSOURCE_INTROUVABLE", "Ressource introuvable"),
            Map.entry("EMAIL_DEJA_UTILISE", "Conflit"),
            Map.entry("INTITULE_DEJA_UTILISE", "Conflit"),
            Map.entry("CAPACITE_INSUFFISANTE", "Conflit"),
            Map.entry("INSCRIPTION_EN_DOUBLE", "Conflit"),
            Map.entry("FORMATION_COMPLETE", "Conflit"),
            Map.entry("FORMATION_NON_OUVERTE", "Conflit"),
            Map.entry("TRANSITION_INTERDITE", "Conflit"));

    @Autowired
    protected MockMvc mvc;

    // ---------- Appels HTTP ----------

    /** Ajoute le corps JSON à la requête et l'exécute. */
    protected ResultActions envoyer(MockHttpServletRequestBuilder requete, String json) throws Exception {
        return mvc.perform(requete.contentType(MediaType.APPLICATION_JSON).content(json));
    }

    // ---------- Création des données par l'API ----------

    protected static String etudiantJson(String nom, String prenom, String email) {
        return """
                {"nom":"%s","prenom":"%s","email":"%s"}
                """.formatted(nom, prenom, email);
    }

    protected static String emailUnique() {
        return "api." + unique() + "@test.uniflow";
    }

    protected int creerEtudiant() throws Exception {
        return creerEtudiant(etudiantJson("Api-" + unique(), "Test", emailUnique()));
    }

    protected int creerEtudiant(String json) throws Exception {
        return idCree(post("/api/etudiants"), json);
    }

    /** Corps de formation conforme au contrat (§4), sans statut (OUVERTE par défaut). */
    protected static String formationJson(String intitule, int capaciteMax) {
        return """
                {"intitule":"%s","duree":20,"capaciteMax":%d,
                 "dateDebut":"2027-03-01","dateFin":"2027-03-15"}
                """.formatted(intitule, capaciteMax);
    }

    protected static String formationJson(String intitule, int capaciteMax, String statut) {
        return """
                {"intitule":"%s","duree":20,"capaciteMax":%d,
                 "dateDebut":"2027-03-01","dateFin":"2027-03-15","statut":"%s"}
                """.formatted(intitule, capaciteMax, statut);
    }

    protected static String intituleUnique() {
        return "Formation API " + unique();
    }

    protected int creerFormation(int capaciteMax) throws Exception {
        return idCree(post("/api/formations"), formationJson(intituleUnique(), capaciteMax));
    }

    protected int creerFormation(int capaciteMax, String statut) throws Exception {
        return idCree(post("/api/formations"), formationJson(intituleUnique(), capaciteMax, statut));
    }

    protected static String inscriptionJson(int etudiantId, int formationId) {
        return """
                {"etudiantId":%d,"formationId":%d}
                """.formatted(etudiantId, formationId);
    }

    protected int inscrire(int etudiantId, int formationId) throws Exception {
        return idCree(post("/api/inscriptions"), inscriptionJson(etudiantId, formationId));
    }

    protected static String statutJson(String statut) {
        return """
                {"statut":"%s"}
                """.formatted(statut);
    }

    /** Change le statut d'une inscription et vérifie que l'API l'accepte (200). */
    protected void changerStatut(int idInscription, String statut) throws Exception {
        envoyer(patch("/api/inscriptions/{id}/statut", idInscription), statutJson(statut))
                .andExpect(status().isOk());
    }

    private int idCree(MockHttpServletRequestBuilder requete, String json) throws Exception {
        String reponse = envoyer(requete, json)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.id");
    }

    // ---------- Vérification du format d'erreur (contrat, §6) ----------

    /**
     * Vérifie une réponse d'erreur au format Problem Details (RFC 9457) du contrat :
     * statut HTTP, {@code type} (absent ou {@code about:blank}), {@code title}, {@code status},
     * {@code detail}, {@code instance} (égal au chemin appelé) et {@code code}.
     */
    protected static ResultMatcher problemDetails(int statut, String code, String instance) {
        return resultat -> {
            status().is(statut).match(resultat);
            typeAbsentOuAboutBlank().match(resultat);
            jsonPath("$.title").value(not(emptyOrNullString())).match(resultat);
            if (TITRES.containsKey(code)) {
                jsonPath("$.title").value(TITRES.get(code)).match(resultat);
            }
            jsonPath("$.status").value(statut).match(resultat);
            jsonPath("$.detail").value(not(emptyOrNullString())).match(resultat);
            jsonPath("$.instance").value(instance).match(resultat);
            jsonPath("$.code").value(code).match(resultat);
        };
    }

    /**
     * Vérifie le champ {@code type} d'une réponse d'erreur (contrat, §6) : absent, ou égal à
     * {@code "about:blank"}. Selon la RFC 9457 (§3.1.1), un {@code type} absent équivaut à {@code about:blank}.
     */
    protected static ResultMatcher typeAbsentOuAboutBlank() {
        return resultat -> {
            Map<String, Object> corps = JsonPath.read(resultat.getResponse().getContentAsString(), "$");
            assertThat(corps).as("corps de l'erreur").isNotNull();
            if (corps.containsKey("type")) {
                assertThat(corps.get("type")).as("type").isEqualTo("about:blank");
            }
        };
    }

    /**
     * Vérifie que {@code erreurs} est un TABLEAU d'objets {@code {champ, message}} (contrat, §6)
     * et qu'il signale au moins les champs attendus. Le texte des messages n'est pas vérifié.
     */
    protected static ResultMatcher erreursSurLesChamps(String... champs) {
        return resultat -> {
            jsonPath("$.erreurs").isArray().match(resultat);
            jsonPath("$.erreurs").isNotEmpty().match(resultat);
            jsonPath("$.erreurs[*].champ", everyItem(isA(String.class))).match(resultat);
            jsonPath("$.erreurs[*].message", everyItem(not(emptyOrNullString()))).match(resultat);
            jsonPath("$.erreurs[*].champ", hasItems(champs)).match(resultat);
        };
    }
}
