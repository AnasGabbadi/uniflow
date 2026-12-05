import {
  HttpClient,
  HttpErrorResponse,
  provideHttpClient,
  withInterceptors,
} from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';

import { environment } from '../../environments/environment';
import { Etudiant } from '../models/etudiant.model';
import { Inscription } from '../models/inscription.model';
import { mockApiInterceptor } from './mock-api.interceptor';

/**
 * Mode mock désactivé : passage direct au back-end. Pour ne pas dépendre de la valeur
 * de `useMock` dans les fichiers d'environnement, chaque bloc la force puis la restaure.
 */
describe('mockApiInterceptor (mode mock désactivé)', () => {
  let http: HttpClient;
  let controleur: HttpTestingController;
  let valeurInitiale: boolean;

  beforeEach(() => {
    valeurInitiale = environment.useMock;
    environment.useMock = false;
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([mockApiInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    controleur = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controleur.verify();
    environment.useMock = valeurInitiale;
  });

  it("transmet les requêtes de l'API au back-end, sans réponse simulée", () => {
    let resultat: unknown;
    http.get('/api/formations').subscribe((r) => (resultat = r));

    const requete = controleur.expectOne('/api/formations');
    requete.flush([{ id: 42 }]);

    expect(resultat).toEqual([{ id: 42 }]);
  });

  it("transmet aussi les requêtes hors de l'API", () => {
    let resultat: unknown;
    http.get('/assets/config.json').subscribe((r) => (resultat = r));

    controleur.expectOne('/assets/config.json').flush({ theme: 'light' });

    expect(resultat).toEqual({ theme: 'light' });
  });
});

/** Mode mock activé : réponses simulées (IP-86). La latence simulée est réelle (300 ms). */
describe('mockApiInterceptor (mode mock activé)', () => {
  let http: HttpClient;
  let valeurInitiale: boolean;

  beforeEach(() => {
    valeurInitiale = environment.useMock;
    environment.useMock = true;
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([mockApiInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
  });

  afterEach(() => {
    environment.useMock = valeurInitiale;
  });

  it('liste les étudiants et filtre par recherche', async () => {
    const tous = await firstValueFrom(http.get<Etudiant[]>('/api/etudiants'));
    const filtres = await firstValueFrom(
      http.get<Etudiant[]>('/api/etudiants', { params: { recherche: 'sara' } }),
    );

    expect(tous.length).toBeGreaterThan(1);
    expect(filtres.map((e) => e.prenom)).toEqual(['Sara']);
  });

  it('répond 204 à DELETE /api/etudiants/{id}', async () => {
    const reponse = await firstValueFrom(http.delete('/api/etudiants/1', { observe: 'response' }));

    expect(reponse.status).toBe(204);
    expect(reponse.body).toBeNull();
  });

  it('répond 404 RESSOURCE_INTROUVABLE à DELETE sur un étudiant inexistant', async () => {
    const erreur = await firstValueFrom(http.delete('/api/etudiants/999')).catch((e: unknown) => e);

    expect(erreur).toBeInstanceOf(HttpErrorResponse);
    expect((erreur as HttpErrorResponse).status).toBe(404);
    expect((erreur as HttpErrorResponse).error.code).toBe('RESSOURCE_INTROUVABLE');
  });

  it("renvoie l'inscription complète au nouveau statut pour PATCH /statut", async () => {
    const inscription = await firstValueFrom(
      http.patch<Inscription>('/api/inscriptions/2/statut', { statut: 'VALIDEE' }),
    );

    expect(inscription.id).toBe(2);
    expect(inscription.statut).toBe('VALIDEE');
    expect(inscription.etudiant.prenom).toBe('Youssef');
    expect(inscription.formation.intitule).toContain('DevOps');
  });

  it("répond 201 à POST avec l'élément envoyé et un identifiant", async () => {
    const reponse = await firstValueFrom(
      http.post<{ id: number; etudiantId: number }>(
        '/api/inscriptions',
        { etudiantId: 1, formationId: 2 },
        { observe: 'response' },
      ),
    );

    expect(reponse.status).toBe(201);
    expect(reponse.body?.id).toBe(99);
    expect(reponse.body?.etudiantId).toBe(1);
  });

  it("renvoie les étudiants inscrits d'une formation", async () => {
    const inscrits = await firstValueFrom(http.get<Etudiant[]>('/api/formations/1/etudiants'));

    expect(inscrits.map((e) => e.id).sort()).toEqual([1, 2]);
  });
});
