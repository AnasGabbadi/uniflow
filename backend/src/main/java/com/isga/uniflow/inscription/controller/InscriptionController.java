package com.isga.uniflow.inscription.controller;

import com.isga.uniflow.inscription.dto.InscriptionRequest;
import com.isga.uniflow.inscription.dto.InscriptionResponse;
import com.isga.uniflow.inscription.dto.StatutInscriptionRequest;
import com.isga.uniflow.inscription.entity.StatutInscription;
import com.isga.uniflow.inscription.service.InscriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * Endpoints REST des inscriptions. Aucune logique métier ici : on délègue au service.
 */
@Tag(name = "Inscriptions", description = "Inscription des étudiants aux formations, consultation, validation et annulation")
@RestController
@RequestMapping("/api/inscriptions")
public class InscriptionController {

    private final InscriptionService inscriptionService;

    public InscriptionController(InscriptionService inscriptionService) {
        this.inscriptionService = inscriptionService;
    }

    /**
     * Inscrit un étudiant à une formation.
     * Réponses : 201 Created (avec l'en-tête Location), 400 si données invalides,
     * 404 si l'étudiant ou la formation n'existe pas, 409 si doublon, formation complète ou non ouverte.
     * Une inscription annulée est réactivée (EN_ATTENTE, date du jour) au lieu d'être recréée.
     */
    @Operation(summary = "Inscrire un étudiant à une formation")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Inscription créée (en-tête Location renseigné)"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "404", description = "Étudiant ou formation introuvable"),
            @ApiResponse(responseCode = "409", description = "Inscription en double, formation complète ou formation non ouverte")
    })
    @PostMapping
    public ResponseEntity<InscriptionResponse> inscrire(@Valid @RequestBody InscriptionRequest request) {
        InscriptionResponse response = inscriptionService.creer(request);

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.id())
                .toUri();

        return ResponseEntity.created(location).body(response);
    }

    /**
     * Liste les inscriptions, triées par identifiant (liste vide s'il n'y en a aucune).
     * Filtres facultatifs et combinables : etudiantId, formationId et statut (EN_ATTENTE, VALIDEE ou ANNULEE).
     * Réponses : 200 OK, 400 si un filtre est invalide (identifiant non numérique, statut inconnu).
     */
    @Operation(summary = "Lister les inscriptions, avec filtres facultatifs")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Inscriptions correspondant aux filtres (liste vide si aucune)"),
            @ApiResponse(responseCode = "400", description = "Filtre invalide (identifiant non numérique ou statut inconnu)")
    })
    @GetMapping
    public ResponseEntity<List<InscriptionResponse>> lister(
            @Parameter(description = "Identifiant de l'étudiant")
            @RequestParam(required = false) Integer etudiantId,
            @Parameter(description = "Identifiant de la formation")
            @RequestParam(required = false) Integer formationId,
            @Parameter(description = "Statut : EN_ATTENTE, VALIDEE ou ANNULEE")
            @RequestParam(required = false) StatutInscription statut) {
        return ResponseEntity.ok(inscriptionService.lister(etudiantId, formationId, statut));
    }

    /**
     * Renvoie une inscription par son identifiant.
     * Réponses : 200 OK, 404 si l'identifiant est inconnu, 400 si l'identifiant n'est pas un nombre.
     */
    @Operation(summary = "Consulter une inscription")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Détail de l'inscription"),
            @ApiResponse(responseCode = "400", description = "Identifiant invalide (non numérique)"),
            @ApiResponse(responseCode = "404", description = "Inscription introuvable")
    })
    @GetMapping("/{id}")
    public ResponseEntity<InscriptionResponse> trouverParId(@PathVariable Integer id) {
        return ResponseEntity.ok(inscriptionService.trouverParId(id));
    }

    /**
     * Change le statut d'une inscription. Sert aussi à l'ANNULER : {"statut": "ANNULEE"}.
     * L'annulation libère une place : la capacité d'une formation ne compte que les inscriptions
     * actives (EN_ATTENTE et VALIDEE).
     * Réponses : 200 OK, 400 si statut absent/inconnu, 404 si l'inscription est inconnue,
     * 409 si la transition de statut est interdite.
     */
    @Operation(summary = "Changer le statut d'une inscription (valider ou annuler)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Statut modifié"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "404", description = "Inscription introuvable"),
            @ApiResponse(responseCode = "409", description = "Transition de statut interdite")
    })
    @PatchMapping("/{id}/statut")
    public ResponseEntity<InscriptionResponse> changerStatut(@PathVariable Integer id,
                                                             @Valid @RequestBody StatutInscriptionRequest request) {
        return ResponseEntity.ok(inscriptionService.changerStatut(id, request.statut()));
    }
}
