package com.isga.uniflow.etudiant.controller;

import com.isga.uniflow.etudiant.dto.EtudiantRequest;
import com.isga.uniflow.etudiant.dto.EtudiantResponse;
import com.isga.uniflow.etudiant.service.EtudiantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;


@Tag(name = "Étudiants", description = "Gestion des étudiants : création, consultation, recherche, modification et suppression")
@RestController
@RequestMapping("/api/etudiants")
public class EtudiantController {

    private final EtudiantService etudiantService;

    public EtudiantController(EtudiantService etudiantService) {
        this.etudiantService = etudiantService;
    }

    @Operation(summary = "Créer un étudiant")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Étudiant créé (en-tête Location renseigné)"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "409", description = "Email déjà utilisé")
    })
    @PostMapping
    public ResponseEntity<EtudiantResponse> creer(@Valid @RequestBody EtudiantRequest request) {
        EtudiantResponse response = etudiantService.creer(request);

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.id())
                .toUri();

        return ResponseEntity.created(location).body(response);
    }

    @Operation(summary = "Lister les étudiants, avec recherche facultative")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste triée par nom puis prénom (vide si aucun résultat)")
    })
    @GetMapping
    public ResponseEntity<List<EtudiantResponse>> lister(
            @Parameter(description = "Texte recherché dans le nom, le prénom ou le nom complet (partiel, insensible à la casse)")
            @RequestParam(required = false) String recherche) {
        return ResponseEntity.ok(etudiantService.lister(recherche));
    }

    @Operation(summary = "Consulter un étudiant")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Détail de l'étudiant"),
            @ApiResponse(responseCode = "400", description = "Identifiant invalide (non numérique)"),
            @ApiResponse(responseCode = "404", description = "Étudiant introuvable")
    })
    @GetMapping("/{id}")
    public ResponseEntity<EtudiantResponse> trouverParId(@PathVariable Integer id) {
        return ResponseEntity.ok(etudiantService.trouverParId(id));
    }

    @Operation(summary = "Modifier un étudiant")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Étudiant modifié"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "404", description = "Étudiant introuvable"),
            @ApiResponse(responseCode = "409", description = "Email déjà utilisé par un autre étudiant")
    })
    @PutMapping("/{id}")
    public ResponseEntity<EtudiantResponse> modifier(@PathVariable Integer id,
                                                     @Valid @RequestBody EtudiantRequest request) {
        return ResponseEntity.ok(etudiantService.modifier(id, request));
    }

    @Operation(summary = "Supprimer un étudiant et ses inscriptions")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Étudiant supprimé"),
            @ApiResponse(responseCode = "400", description = "Identifiant invalide (non numérique)"),
            @ApiResponse(responseCode = "404", description = "Étudiant introuvable")
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Integer id) {
        etudiantService.supprimer(id);
        return ResponseEntity.noContent().build();
    }
}
