package com.isga.uniflow.formation.controller;

import com.isga.uniflow.formation.dto.FormationRequest;
import com.isga.uniflow.etudiant.dto.EtudiantRequest;

import com.isga.uniflow.formation.dto.FormationResponse;
import com.isga.uniflow.etudiant.dto.EtudiantResponse;

import com.isga.uniflow.formation.service.FormationService;
import com.isga.uniflow.etudiant.service.EtudiantService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * Endpoints REST des formations. Aucune logique métier ici : on délègue au
 * service.
 */
@Tag(name = "Formations", description = "Gestion des formations : création, consultation, modification, suppression et étudiants inscrits")
@RestController
@RequestMapping("/api/formations")
public class FormationController {

    private final FormationService formationService;

    public FormationController(FormationService formationService) {
        this.formationService = formationService;
    }

    /**
     * Crée une formation. Renvoie 201 Created avec l'en-tête Location.
     */
    @Operation(summary = "Créer une formation")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Formation créée (en-tête Location renseigné)"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "409", description = "Intitulé déjà utilisé")
    })
    @PostMapping
    public ResponseEntity<FormationResponse> creer(@Valid @RequestBody FormationRequest request) {
        FormationResponse response = formationService.creer(request);

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.id())
                .toUri();

        return ResponseEntity.created(location).body(response);
    }

    /**
     * Modifie une formation existante.
     * Réponses : 200 OK, 400 si données invalides, 404 si l'identifiant est
     * inconnu,
     * 409 si l'intitulé est déjà pris ou si la capacité est inférieure aux
     * inscriptions actives.
     */
    @Operation(summary = "Modifier une formation")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Formation modifiée"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "404", description = "Formation introuvable"),
            @ApiResponse(responseCode = "409", description = "Intitulé déjà utilisé ou capacité inférieure aux inscriptions actives")
    })
    @PutMapping("/{id}")
    public ResponseEntity<FormationResponse> modifier(@PathVariable Integer id,
            @Valid @RequestBody FormationRequest request) {
        return ResponseEntity.ok(formationService.modifier(id, request));
    }

    /**
     * Renvoie une formation par son identifiant.
     * Réponses : 200 OK, 404 si l'identifiant est inconnu, 400 si l'identifiant
     * n'est pas un nombre.
     */
    @Operation(summary = "Consulter une formation")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Détail de la formation, avec les places restantes"),
            @ApiResponse(responseCode = "400", description = "Identifiant invalide (non numérique)"),
            @ApiResponse(responseCode = "404", description = "Formation introuvable")
    })
    @GetMapping("/{id}")
    public ResponseEntity<FormationResponse> trouverParId(@PathVariable Integer id) {
        return ResponseEntity.ok(formationService.trouverParId(id));
    }

    /**
     * Renvoie la liste de toutes les formations (liste vide s'il n'y en a aucune).
     */
    @Operation(summary = "Lister les formations")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste des formations (vide s'il n'y en a aucune)")
    })
    @GetMapping
    public ResponseEntity<List<FormationResponse>> trouverToutes() {
        return ResponseEntity.ok(formationService.trouverToutes());
    }

    /**
     * Supprime une formation qui n'a aucune inscription.
     * Réponses : 204 No Content, 404 si l'identifiant est inconnu,
     * 409 si la formation a des inscriptions, 400 si l'identifiant n'est pas un
     * nombre.
     */
    @Operation(summary = "Supprimer une formation sans inscription")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Formation supprimée"),
            @ApiResponse(responseCode = "400", description = "Identifiant invalide (non numérique)"),
            @ApiResponse(responseCode = "404", description = "Formation introuvable"),
            @ApiResponse(responseCode = "409", description = "La formation a des inscriptions")
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Integer id) {
        formationService.supprimer(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * renvoie les étudiants inscrits à une formation (inscription EN_ATTENTE ou
     * VALIDEE).
     * Réponses : 200 OK (liste vide si personne), 404 si la formation est inconnue,
     * 400 si l'identifiant n'est pas un nombre.
     */
    @Operation(summary = "Lister les étudiants inscrits à une formation")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Étudiants dont l'inscription est EN_ATTENTE ou VALIDEE (liste vide si aucun)"),
            @ApiResponse(responseCode = "400", description = "Identifiant invalide (non numérique)"),
            @ApiResponse(responseCode = "404", description = "Formation introuvable")
    })
    @GetMapping("/{id}/etudiants")
    public ResponseEntity<List<EtudiantResponse>> trouverEtudiants(@PathVariable Integer id) {
        return ResponseEntity.ok(formationService.trouverEtudiants(id));
    }

}
