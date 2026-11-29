package com.isga.uniflow.api;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.MvcResult;

import static com.isga.uniflow.TestData.unique;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Tests d'API de bout en bout de /api/etudiants (contrat : docs/api-contract.md, §3). */
@DisplayName("API Étudiants (/api/etudiants)")
class EtudiantApiTest extends ApiTestSupport {

    private static final String URL = "/api/etudiants";

    // ==================== POST /api/etudiants ====================

    @Test
    @DisplayName("POST : crée l'étudiant (201), renvoie tous les champs du contrat et l'en-tête Location")
    void creerRenvoie201AvecLEtudiantComplet() throws Exception {
        String email = emailUnique();
        String json = """
                {"nom":"El Amrani","prenom":"Sara","email":"%s","telephone":"+212 6 12 34 56 78",
                 "adresse":"12 rue des Écoles, Casablanca","dateNaissance":"2003-04-21"}
                """.formatted(email);

        MvcResult resultat = envoyer(post(URL), json)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.nom").value("El Amrani"))
                .andExpect(jsonPath("$.prenom").value("Sara"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.telephone").value("+212 6 12 34 56 78"))
                .andExpect(jsonPath("$.adresse").value("12 rue des Écoles, Casablanca"))
                .andExpect(jsonPath("$.dateNaissance").value("2003-04-21"))
                .andReturn();

        int id = JsonPath.read(resultat.getResponse().getContentAsString(), "$.id");
        assertThat(resultat.getResponse().getHeader("Location")).endsWith(URL + "/" + id);
    }

    @Test
    @DisplayName("POST : les champs facultatifs absents valent null dans la réponse")
    void creerSansChampsFacultatifsRenvoieDesNull() throws Exception {
        envoyer(post(URL), etudiantJson("Min-" + unique(), "Test", emailUnique()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.telephone").value(nullValue()))
                .andExpect(jsonPath("$.adresse").value(nullValue()))
                .andExpect(jsonPath("$.dateNaissance").value(nullValue()));
    }

    @Test
    @DisplayName("POST : l'e-mail est enregistré en minuscules")
    void creerEnregistreLEmailEnMinuscules() throws Exception {
        String email = emailUnique();
        envoyer(post(URL), etudiantJson("Casse-" + unique(), "Test", email.toUpperCase()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email));
    }

    @ParameterizedTest(name = "[{index}] champ {0} invalide")
    @CsvSource(delimiter = '|', textBlock = """
            nom           | {"nom":"","prenom":"Test","email":"%s"}
            nom           | {"prenom":"Test","email":"%s"}
            prenom        | {"nom":"Test","prenom":"  ","email":"%s"}
            email         | {"nom":"Test","prenom":"Test","email":"pas-un-email"}
            telephone     | {"nom":"Test","prenom":"Test","email":"%s","telephone":"06 12 AB 34"}
            dateNaissance | {"nom":"Test","prenom":"Test","email":"%s","dateNaissance":"2999-01-01"}
            """)
    @DisplayName("POST : 400 VALIDATION, avec le champ fautif dans erreurs")
    void creerAvecUnChampInvalideRenvoie400Validation(String champ, String modele) throws Exception {
        envoyer(post(URL), modele.formatted(emailUnique()))
                .andExpect(problemDetails(400, "VALIDATION", URL))
                .andExpect(erreursSurLesChamps(champ));
    }

    @Test
    @DisplayName("POST : 400 VALIDATION listant tous les champs fautifs à la fois")
    void creerAvecPlusieursChampsInvalidesLesSignaleTous() throws Exception {
        envoyer(post(URL), "{\"nom\":\"\",\"prenom\":\"\",\"email\":\"invalide\"}")
                .andExpect(problemDetails(400, "VALIDATION", URL))
                .andExpect(erreursSurLesChamps("nom", "prenom", "email"));
    }

    @Test
    @DisplayName("POST : 400 REQUETE_INVALIDE si le JSON est mal formé")
    void creerAvecUnJsonMalFormeRenvoie400RequeteInvalide() throws Exception {
        envoyer(post(URL), "{\"nom\": \"Test\",")
                .andExpect(problemDetails(400, "REQUETE_INVALIDE", URL));
    }

    @Test
    @DisplayName("POST : 409 EMAIL_DEJA_UTILISE si l'e-mail existe déjà")
    void creerAvecUnEmailDejaUtiliseRenvoie409() throws Exception {
        String email = emailUnique();
        creerEtudiant(etudiantJson("Doublon-" + unique(), "Un", email));

        envoyer(post(URL), etudiantJson("Doublon-" + unique(), "Deux", email))
                .andExpect(problemDetails(409, "EMAIL_DEJA_UTILISE", URL));
    }

    @Test
    @DisplayName("POST : 409 EMAIL_DEJA_UTILISE même si la casse de l'e-mail diffère")
    void creerAvecUnEmailDejaUtiliseDansUneAutreCasseRenvoie409() throws Exception {
        String email = emailUnique();
        creerEtudiant(etudiantJson("Doublon-" + unique(), "Un", email));

        envoyer(post(URL), etudiantJson("Doublon-" + unique(), "Deux", email.toUpperCase()))
                .andExpect(problemDetails(409, "EMAIL_DEJA_UTILISE", URL));
    }

    @Test
    @DisplayName("POST : la réponse 400 VALIDATION a un type absent ou égal à about:blank (RFC 9457)")
    void erreurDeValidationALeTypeAbsentOuAboutBlank() throws Exception {
        envoyer(post(URL), "{\"nom\":\"\",\"prenom\":\"Test\",\"email\":\"invalide\"}")
                .andExpect(problemDetails(400, "VALIDATION", URL))
                .andExpect(typeAbsentOuAboutBlank());
    }

    @Test
    @DisplayName("POST : la réponse 409 EMAIL_DEJA_UTILISE a un type absent ou égal à about:blank (RFC 9457)")
    void erreurDeConflitALeTypeAbsentOuAboutBlank() throws Exception {
        String email = emailUnique();
        creerEtudiant(etudiantJson("Type-" + unique(), "Un", email));

        envoyer(post(URL), etudiantJson("Type-" + unique(), "Deux", email))
                .andExpect(problemDetails(409, "EMAIL_DEJA_UTILISE", URL))
                .andExpect(typeAbsentOuAboutBlank());
    }

    // ==================== GET /api/etudiants ====================

    @Test
    @DisplayName("GET liste : 200, tableau contenant l'étudiant créé")
    void listerContientLEtudiantCree() throws Exception {
        int id = creerEtudiant();

        mvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[*].id", hasItem(id)));
    }

    @Test
    @DisplayName("GET liste : recherche vide = tous les étudiants")
    void listerAvecUneRechercheVideRenvoieTousLesEtudiants() throws Exception {
        int id = creerEtudiant();

        mvc.perform(get(URL).param("recherche", ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(id)));
    }

    @Test
    @DisplayName("GET liste : recherche partielle et insensible à la casse sur le nom")
    void rechercherParNomPartielSansCasse() throws Exception {
        String marque = "Zx" + unique();
        int id = creerEtudiant(etudiantJson("Nom" + marque + "fin", "Test", emailUnique()));

        mvc.perform(get(URL).param("recherche", marque.toUpperCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(id)));
    }

    @Test
    @DisplayName("GET liste : recherche partielle et insensible à la casse sur le prénom")
    void rechercherParPrenomPartielSansCasse() throws Exception {
        String marque = "Zy" + unique();
        int id = creerEtudiant(etudiantJson("Test", "Pre" + marque, emailUnique()));

        mvc.perform(get(URL).param("recherche", marque.toLowerCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(id)));
    }

    @Test
    @DisplayName("GET liste : résultats triés par nom puis prénom")
    void rechercherTrieParNomPuisPrenom() throws Exception {
        String marque = "Tri" + unique();
        int bA = creerEtudiant(etudiantJson(marque + "-B", "Alice", emailUnique()));
        int aB = creerEtudiant(etudiantJson(marque + "-A", "Bruno", emailUnique()));
        int aA = creerEtudiant(etudiantJson(marque + "-A", "Amine", emailUnique()));

        mvc.perform(get(URL).param("recherche", marque))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(aA, aB, bA)));
    }

    @Test
    @DisplayName("GET liste : tableau vide [] si la recherche ne trouve rien")
    void rechercherSansResultatRenvoieUnTableauVide() throws Exception {
        mvc.perform(get(URL).param("recherche", "introuvable-" + unique()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    // ==================== GET /api/etudiants/{id} ====================

    @Test
    @DisplayName("GET détail : 200 avec l'étudiant demandé")
    void trouverParIdRenvoieLEtudiant() throws Exception {
        String email = emailUnique();
        int id = creerEtudiant(etudiantJson("Detail", "Test", email));

        mvc.perform(get(URL + "/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.nom").value("Detail"))
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    @DisplayName("GET détail : 404 RESSOURCE_INTROUVABLE si l'identifiant est inconnu")
    void trouverParIdInconnuRenvoie404() throws Exception {
        mvc.perform(get(URL + "/{id}", ID_INCONNU))
                .andExpect(problemDetails(404, "RESSOURCE_INTROUVABLE", URL + "/" + ID_INCONNU));
    }

    @Test
    @DisplayName("GET détail : 400 REQUETE_INVALIDE si l'identifiant n'est pas un nombre")
    void trouverParIdNonNumeriqueRenvoie400() throws Exception {
        mvc.perform(get(URL + "/abc"))
                .andExpect(problemDetails(400, "REQUETE_INVALIDE", URL + "/abc"));
    }

    // ==================== PUT /api/etudiants/{id} ====================

    @Test
    @DisplayName("PUT : 200 avec l'étudiant modifié, puis relu à l'identique")
    void modifierRenvoie200EtEnregistreLesModifications() throws Exception {
        int id = creerEtudiant();
        String nouvelEmail = emailUnique();
        String json = """
                {"nom":"Modifie","prenom":"Nouveau","email":"%s","telephone":"0612345678",
                 "adresse":"Rabat","dateNaissance":"2001-12-31"}
                """.formatted(nouvelEmail);

        envoyer(put(URL + "/{id}", id), json)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.nom").value("Modifie"))
                .andExpect(jsonPath("$.prenom").value("Nouveau"))
                .andExpect(jsonPath("$.email").value(nouvelEmail))
                .andExpect(jsonPath("$.telephone").value("0612345678"))
                .andExpect(jsonPath("$.adresse").value("Rabat"))
                .andExpect(jsonPath("$.dateNaissance").value("2001-12-31"));

        mvc.perform(get(URL + "/{id}", id))
                .andExpect(jsonPath("$.nom").value("Modifie"))
                .andExpect(jsonPath("$.email").value(nouvelEmail));
    }

    @Test
    @DisplayName("PUT : 200 si l'étudiant garde son propre e-mail")
    void modifierEnGardantSonEmailRenvoie200() throws Exception {
        String email = emailUnique();
        int id = creerEtudiant(etudiantJson("Garde", "Test", email));

        envoyer(put(URL + "/{id}", id), etudiantJson("Garde", "Modifie", email))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prenom").value("Modifie"));
    }

    @Test
    @DisplayName("PUT : 400 VALIDATION si les données sont invalides")
    void modifierAvecDesDonneesInvalidesRenvoie400() throws Exception {
        int id = creerEtudiant();

        envoyer(put(URL + "/{id}", id), "{\"nom\":\"\",\"prenom\":\"Test\",\"email\":\"invalide\"}")
                .andExpect(problemDetails(400, "VALIDATION", URL + "/" + id))
                .andExpect(erreursSurLesChamps("nom", "email"));
    }

    @Test
    @DisplayName("PUT : 404 RESSOURCE_INTROUVABLE si l'identifiant est inconnu")
    void modifierUnEtudiantInconnuRenvoie404() throws Exception {
        envoyer(put(URL + "/{id}", ID_INCONNU), etudiantJson("Test", "Test", emailUnique()))
                .andExpect(problemDetails(404, "RESSOURCE_INTROUVABLE", URL + "/" + ID_INCONNU));
    }

    @Test
    @DisplayName("PUT : 409 EMAIL_DEJA_UTILISE si l'e-mail appartient à un autre étudiant")
    void modifierAvecLEmailDUnAutreEtudiantRenvoie409() throws Exception {
        String emailPris = emailUnique();
        creerEtudiant(etudiantJson("Autre", "Test", emailPris));
        int id = creerEtudiant();

        envoyer(put(URL + "/{id}", id), etudiantJson("Test", "Test", emailPris))
                .andExpect(problemDetails(409, "EMAIL_DEJA_UTILISE", URL + "/" + id));
    }

    // ==================== DELETE /api/etudiants/{id} ====================

    @Test
    @DisplayName("DELETE : 204 sans contenu, puis l'étudiant est introuvable (404)")
    void supprimerRenvoie204PuisLEtudiantEstIntrouvable() throws Exception {
        int id = creerEtudiant();

        mvc.perform(delete(URL + "/{id}", id))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        mvc.perform(get(URL + "/{id}", id))
                .andExpect(problemDetails(404, "RESSOURCE_INTROUVABLE", URL + "/" + id));
    }

    @Test
    @DisplayName("DELETE : supprime aussi les inscriptions de l'étudiant (cascade)")
    void supprimerSupprimeAussiLesInscriptions() throws Exception {
        int idEtudiant = creerEtudiant();
        int idFormation = creerFormation(5);
        int idInscription = inscrire(idEtudiant, idFormation);

        mvc.perform(delete(URL + "/{id}", idEtudiant))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/inscriptions/{id}", idInscription))
                .andExpect(problemDetails(404, "RESSOURCE_INTROUVABLE", "/api/inscriptions/" + idInscription));
        // La place est libérée.
        mvc.perform(get("/api/formations/{id}", idFormation))
                .andExpect(jsonPath("$.placesRestantes").value(5));
    }

    @Test
    @DisplayName("DELETE : 404 RESSOURCE_INTROUVABLE si l'identifiant est inconnu")
    void supprimerUnEtudiantInconnuRenvoie404() throws Exception {
        mvc.perform(delete(URL + "/{id}", ID_INCONNU))
                .andExpect(problemDetails(404, "RESSOURCE_INTROUVABLE", URL + "/" + ID_INCONNU));
    }

    @Test
    @DisplayName("DELETE : 400 REQUETE_INVALIDE si l'identifiant n'est pas un nombre")
    void supprimerAvecUnIdentifiantNonNumeriqueRenvoie400() throws Exception {
        mvc.perform(delete(URL + "/abc"))
                .andExpect(problemDetails(400, "REQUETE_INVALIDE", URL + "/abc"));
    }
}
