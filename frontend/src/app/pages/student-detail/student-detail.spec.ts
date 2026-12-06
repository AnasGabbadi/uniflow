import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';

import { MESSAGES_PAR_CODE, MESSAGE_SERVEUR_INJOIGNABLE } from '../../services/api-error-messages';
import { CLE_SUCCES_ETUDIANTS } from '../students/student-messages';
import { StudentDetail } from './student-detail';

describe('StudentDetail', () => {
  let http: HttpTestingController;

  function configurer(id: string): void {
    TestBed.configureTestingModule({
      imports: [StudentDetail],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap({ id }) } },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  }

  afterEach(() => http.verify());

  it("affiche l'indicateur de chargement puis l'étudiant", () => {
    configurer('7');
    const fixture = TestBed.createComponent(StudentDetail);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.querySelector('app-ui-loading')).not.toBeNull();

    http.expectOne('/api/etudiants/7').flush({
      id: 7,
      nom: 'El Amrani',
      prenom: 'Sara',
      email: 'sara@example.ma',
      telephone: null,
      adresse: null,
      dateNaissance: null,
    });
    fixture.detectChanges();

    expect(element.querySelector('app-ui-loading')).toBeNull();
    expect(element.querySelector('h1')?.textContent).toContain('Sara El Amrani');
  });

  it('affiche « Student not found » pour un 404', () => {
    configurer('7');
    const fixture = TestBed.createComponent(StudentDetail);
    fixture.detectChanges();

    http
      .expectOne('/api/etudiants/7')
      .flush({ code: 'RESSOURCE_INTROUVABLE' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();

    expect(fixture.componentInstance.notFound()).toBe(true);
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Student not found');
  });

  it('affiche « Student not found » sans appeler l’API pour un identifiant invalide', () => {
    configurer('abc');
    const fixture = TestBed.createComponent(StudentDetail);
    fixture.detectChanges();

    expect(fixture.componentInstance.notFound()).toBe(true);
  });

  it('gère une panne réseau sans casser la page, puis réessaie', () => {
    configurer('7');
    const fixture = TestBed.createComponent(StudentDetail);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    http.expectOne('/api/etudiants/7').error(new ProgressEvent('error'));
    fixture.detectChanges();

    expect(element.querySelector('[role="alert"]')?.textContent).toContain(
      MESSAGE_SERVEUR_INJOIGNABLE,
    );
    expect(element.querySelector('a')?.textContent).toContain('Back to students');

    (element.querySelector('app-ui-alert button') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(fixture.componentInstance.error()).toBeNull();
    expect(fixture.componentInstance.loading()).toBe(true);
    http.expectOne('/api/etudiants/7').flush({
      id: 7,
      nom: 'El Amrani',
      prenom: 'Sara',
      email: 'sara@example.ma',
      telephone: null,
      adresse: null,
      dateNaissance: null,
    });
    expect(fixture.componentInstance.student()?.nom).toBe('El Amrani');
  });
});

describe('StudentDetail — Edit et Delete (IP-86)', () => {
  let http: HttpTestingController;
  let router: Router;

  const sara = {
    id: 7,
    nom: 'El Amrani',
    prenom: 'Sara',
    email: 'sara@example.ma',
    telephone: null,
    adresse: null,
    dateNaissance: null,
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [StudentDetail],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap({ id: '7' }) } },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
  });

  afterEach(() => http.verify());

  function charger(): ComponentFixture<StudentDetail> {
    const fixture = TestBed.createComponent(StudentDetail);
    fixture.detectChanges();
    http.expectOne('/api/etudiants/7').flush(sara);
    fixture.detectChanges();
    return fixture;
  }

  function boutonDelete(fixture: ComponentFixture<StudentDetail>): HTMLButtonElement {
    return (fixture.nativeElement as HTMLElement).querySelector(
      '.page-actions button.btn-danger',
    ) as HTMLButtonElement;
  }

  function confirmer(fixture: ComponentFixture<StudentDetail>): void {
    boutonDelete(fixture).click();
    fixture.detectChanges();
    (
      (fixture.nativeElement as HTMLElement).querySelector('button.confirm') as HTMLButtonElement
    ).click();
    fixture.detectChanges();
  }

  it('propose un lien Edit vers /students/:id/edit', () => {
    const fixture = charger();

    const lien = (fixture.nativeElement as HTMLElement).querySelector('.page-actions a');
    expect(lien?.textContent).toContain('Edit');
    expect(lien?.getAttribute('href')).toBe('/students/7/edit');
  });

  it('demande une confirmation, puis ne supprime rien si on annule', () => {
    const fixture = charger();
    boutonDelete(fixture).click();
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.querySelector('[role="alertdialog"]')?.textContent).toContain(
      'Delete Sara El Amrani? All their enrollments will also be deleted.',
    );

    (element.querySelector('button.cancel') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(element.querySelector('[role="alertdialog"]')).toBeNull();
    http.expectNone((req) => req.method === 'DELETE');
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('supprime, désactive le bouton pendant la requête, puis revient à la liste avec un succès', () => {
    const fixture = charger();
    confirmer(fixture);

    const requete = http.expectOne('/api/etudiants/7');
    expect(requete.request.method).toBe('DELETE');
    expect(boutonDelete(fixture).disabled).toBe(true);
    expect(boutonDelete(fixture).textContent).toContain('Deleting…');

    requete.flush(null, { status: 204, statusText: 'No Content' });

    expect(router.navigate).toHaveBeenCalledWith(['/students'], {
      state: { [CLE_SUCCES_ETUDIANTS]: 'Sara El Amrani was deleted successfully.' },
    });
  });

  it("affiche l'erreur de l'API et reste sur la page si la suppression échoue", () => {
    const fixture = charger();
    confirmer(fixture);

    http
      .expectOne('/api/etudiants/7')
      .flush({ code: 'RESSOURCE_INTROUVABLE' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('[role="alert"]')?.textContent).toContain(
      MESSAGES_PAR_CODE.RESSOURCE_INTROUVABLE,
    );
    expect(element.querySelector('h1')?.textContent).toContain('Sara El Amrani');
    expect(boutonDelete(fixture).disabled).toBe(false);
    expect(router.navigate).not.toHaveBeenCalled();
  });
});

describe('StudentDetail — identifiant de l’URL (IP-84)', () => {
  function creer(id: string): {
    fixture: ComponentFixture<StudentDetail>;
    http: HttpTestingController;
  } {
    TestBed.configureTestingModule({
      imports: [StudentDetail],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap({ id }) } },
        },
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(StudentDetail);
    fixture.detectChanges();
    return { fixture, http };
  }

  it.each(['abc', '0', '-1', '1.5'])(
    '« %s » : « Student not found » avec un lien vers la liste, sans appel HTTP',
    (id) => {
      const { fixture, http } = creer(id);
      const vide = (fixture.nativeElement as HTMLElement).querySelector('.empty-state');

      expect(vide?.textContent).toContain('Student not found');
      expect(vide?.querySelector('a')?.getAttribute('href')).toBe('/students');
      http.expectNone(() => true);
      http.verify();
    },
  );

  it('« 7 » : charge l’étudiant', () => {
    const { http } = creer('7');

    expect(http.expectOne('/api/etudiants/7').request.method).toBe('GET');
    http.verify();
  });
});
