import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import { MESSAGES_PAR_CODE, MESSAGE_SERVEUR_INJOIGNABLE } from '../../services/api-error-messages';
import { CLE_SUCCES_ETUDIANTS } from './student-messages';
import { Students } from './students';

describe('Students', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Students],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
  });

  function render() {
    const fixture = TestBed.createComponent(Students);
    fixture.detectChanges();

    // Simuler la réponse de la requête des formations
    http.expectOne((req) => req.url.includes('/api/formations')).flush([]);

    return fixture;
  }

  it('affiche les étudiants', async () => {
    const fixture = render();

    http
      .expectOne((req) => req.url.includes('/api/etudiants'))
      .flush([
        {
          id: 1,
          nom: 'El Amrani',
          prenom: 'Sara',
          email: 's@x.ma',
          telephone: null,
          adresse: null,
          dateNaissance: null,
        },
      ]);

    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('El Amrani');
  });

  it('affiche un message si la liste est vide', async () => {
    const fixture = render();

    http.expectOne((req) => req.url.includes('/api/etudiants')).flush([]);

    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('No student matches');
  });

  it('affiche une erreur si le chargement échoue', async () => {
    const fixture = render();

    http
      .expectOne((req) => req.url.includes('/api/etudiants'))
      .flush(null, {
        status: 500,
        statusText: 'Server Error',
      });

    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[role="alert"]')).toBeTruthy();
  });

  it('affiche un message anglais lisible et Retry quand Nginx renvoie 502', async () => {
    const fixture = render();

    http
      .expectOne((req) => req.url.includes('/api/etudiants'))
      .flush('<html>502 Bad Gateway</html>', { status: 502, statusText: 'Bad Gateway' });
    await fixture.whenStable();
    fixture.detectChanges();

    const alerte = (fixture.nativeElement as HTMLElement).querySelector('[role="alert"]');
    expect(alerte?.textContent).toContain(MESSAGE_SERVEUR_INJOIGNABLE);

    (alerte?.querySelector('button') as HTMLButtonElement).click();
    http.expectOne((req) => req.url.includes('/api/etudiants')).flush([]);
    http.expectOne((req) => req.url.includes('/api/formations')).flush([]);
    await fixture.whenStable();

    expect(fixture.componentInstance.error()).toBeNull();
  });

  it("n'affiche ni le tableau ni l'état vide si le chargement échoue", async () => {
    const fixture = render();

    http
      .expectOne((req) => req.url.includes('/api/etudiants'))
      .flush(null, { status: 500, statusText: 'Server Error' });
    await fixture.whenStable();
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.querySelector('app-ui-alert button')?.textContent).toContain('Retry');
    expect(element.querySelector('table')).toBeNull();
    expect(element.querySelector('.empty-state')).toBeNull();
    expect(element.textContent).not.toContain('No student matches');
  });

  it("n'affiche pas l'état vide si le filtre par formation échoue", async () => {
    const fixture = render();
    http.expectOne((req) => req.url.includes('/api/etudiants')).flush([]);
    await fixture.whenStable();

    fixture.componentInstance.changerFormation('3');
    http
      .expectOne((req) => req.url.includes('/api/formations/3'))
      .error(new ProgressEvent('error'));
    await fixture.whenStable();
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.querySelector('[role="alert"]')).not.toBeNull();
    expect(element.querySelector('.empty-state')).toBeNull();
  });

  it('filtre par nom ou prénom sans tenir compte des accents ni de la casse', async () => {
    const fixture = render();
    http
      .expectOne((req) => req.url.includes('/api/etudiants'))
      .flush([
        { id: 1, nom: 'Bénali', prenom: 'Yassine', email: 'y@b.ma', telephone: null },
        { id: 2, nom: 'Haddad', prenom: 'Noûr', email: 'n@h.ma', telephone: null },
      ]);
    await fixture.whenStable();
    const composant = fixture.componentInstance;

    composant.rechercher('BENALI');
    expect(composant.students().map((s) => s.id)).toEqual([1]);

    composant.rechercher('  nour haddad ');
    expect(composant.students().map((s) => s.id)).toEqual([2]);

    composant.rechercher('');
    expect(composant.students().length).toBe(2);
  });

  it('affiche les étudiants de la formation sélectionnée, puis revient à la liste complète', async () => {
    const fixture = render();
    http
      .expectOne((req) => req.url.includes('/api/etudiants'))
      .flush([{ id: 1, nom: 'Benali', prenom: 'Yassine', email: 'y@b.ma', telephone: null }]);
    await fixture.whenStable();
    const composant = fixture.componentInstance;

    composant.changerFormation('3');
    expect(composant.filterLoading()).toBe(true);
    http
      .expectOne('/api/formations/3/etudiants')
      .flush([{ id: 7, nom: 'Tazi', prenom: 'Omar', email: 'o@t.ma', telephone: null }]);

    expect(composant.filterLoading()).toBe(false);
    expect(composant.students().map((s) => s.id)).toEqual([7]);

    composant.changerFormation('');
    expect(composant.selectedFormationId()).toBeNull();
    expect(composant.students().map((s) => s.id)).toEqual([1]);
  });
});

describe('Students — suppression (IP-86)', () => {
  let http: HttpTestingController;

  const sara = {
    id: 1,
    nom: 'El Amrani',
    prenom: 'Sara',
    email: 's@x.ma',
    telephone: null,
    adresse: null,
    dateNaissance: null,
  };
  const youssef = { ...sara, id: 2, nom: 'Benali', prenom: 'Youssef', email: 'y@x.ma' };

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [Students],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function charger(): ComponentFixture<Students> {
    const fixture = TestBed.createComponent(Students);
    fixture.detectChanges();
    http.expectOne('/api/etudiants').flush([sara, youssef]);
    http.expectOne('/api/formations').flush([]);
    fixture.detectChanges();
    return fixture;
  }

  function boutonsDelete(fixture: ComponentFixture<Students>): HTMLButtonElement[] {
    return [
      ...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>(
        'tbody button.btn-danger',
      ),
    ];
  }

  function ouvrirConfirmation(fixture: ComponentFixture<Students>): HTMLElement {
    boutonsDelete(fixture)[0].click();
    fixture.detectChanges();
    return (fixture.nativeElement as HTMLElement).querySelector(
      '[role="alertdialog"]',
    ) as HTMLElement;
  }

  it('demande une confirmation avec le nom, sans appeler l’API', () => {
    const fixture = charger();

    const dialogue = ouvrirConfirmation(fixture);

    expect(dialogue.textContent).toContain(
      'Delete Sara El Amrani? All their enrollments will also be deleted.',
    );
    http.expectNone((req) => req.method === 'DELETE');
  });

  it("n'appelle pas l'API si l'utilisateur annule", () => {
    const fixture = charger();
    const dialogue = ouvrirConfirmation(fixture);

    (dialogue.querySelector('button.cancel') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(fixture.componentInstance.aSupprimer()).toBeNull();
    expect((fixture.nativeElement as HTMLElement).querySelector('[role="alertdialog"]')).toBeNull();
    http.expectNone((req) => req.method === 'DELETE');
    expect(fixture.componentInstance.students().length).toBe(2);
  });

  it("supprime l'étudiant, le retire de la liste et affiche un succès", () => {
    const fixture = charger();
    const dialogue = ouvrirConfirmation(fixture);

    (dialogue.querySelector('button.confirm') as HTMLButtonElement).click();
    fixture.detectChanges();

    const requete = http.expectOne('/api/etudiants/1');
    expect(requete.request.method).toBe('DELETE');
    expect(boutonsDelete(fixture).every((b) => b.disabled)).toBe(true);

    requete.flush(null, { status: 204, statusText: 'No Content' });
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(fixture.componentInstance.students().map((e) => e.id)).toEqual([2]);
    expect(element.querySelector('tbody')?.textContent).not.toContain('El Amrani');
    expect(element.querySelector('[role="status"]')?.textContent).toContain(
      'Sara El Amrani was deleted successfully.',
    );
    expect(boutonsDelete(fixture).every((b) => !b.disabled)).toBe(true);
  });

  it("affiche l'erreur de l'API et garde l'étudiant si la suppression échoue", () => {
    const fixture = charger();
    const dialogue = ouvrirConfirmation(fixture);
    (dialogue.querySelector('button.confirm') as HTMLButtonElement).click();

    http
      .expectOne('/api/etudiants/1')
      .flush({ code: 'ERREUR_INTERNE' }, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();

    expect(fixture.componentInstance.error()).toBe(MESSAGES_PAR_CODE.ERREUR_INTERNE);
    expect(fixture.componentInstance.success()).toBeNull();
    expect(fixture.componentInstance.students().length).toBe(2);
    expect(boutonsDelete(fixture).every((b) => !b.disabled)).toBe(true);
  });
});

describe('Students — message transmis par la navigation (IP-86)', () => {
  it("affiche le message de succès reçu dans l'état de navigation", async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([{ path: 'students', component: Students }]),
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const harness = await RouterTestingHarness.create();

    await TestBed.inject(Router).navigate(['/students'], {
      state: { [CLE_SUCCES_ETUDIANTS]: 'Sara El Amrani was deleted successfully.' },
    });
    harness.detectChanges();
    http.expectOne('/api/etudiants').flush([]);
    http.expectOne('/api/formations').flush([]);
    harness.detectChanges();

    expect(harness.routeNativeElement?.querySelector('[role="status"]')?.textContent).toContain(
      'Sara El Amrani was deleted successfully.',
    );
    http.verify();
  });
});
