import { Component } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';

import { StudentForm } from './student-form';

@Component({ selector: 'app-vide', template: '' })
class Vide {}

const ROUTES = [
  { path: 'students', component: Vide },
  { path: 'students/:id', component: Vide },
];

function creerComposant(id: string | null): StudentForm {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter(ROUTES),
      {
        provide: ActivatedRoute,
        useValue: {
          snapshot: {
            paramMap: convertToParamMap(id ? { id } : {}),
          },
        },
      },
    ],
  });

  return TestBed.createComponent(StudentForm).componentInstance;
}

function remplir(composant: StudentForm): void {
  composant.form.setValue({
    nom: '  El Azami  ',
    prenom: '  Youssef  ',
    email: 'Youssef@Example.com',
    telephone: '0612345678',
    adresse: 'Fès',
    dateNaissance: '2000-01-15',
  });
}

describe('StudentForm', () => {
  afterEach(() => {
    TestBed.inject(HttpTestingController).verify();
  });

  describe('accessibilité', () => {
    it('marque les champs obligatoires et relie chaque erreur à son champ', () => {
      creerComposant(null);
      const fixture = TestBed.createComponent(StudentForm);
      fixture.detectChanges();
      const element = fixture.nativeElement as HTMLElement;
      const nom = element.querySelector('#nom') as HTMLInputElement;

      expect(nom.getAttribute('aria-required')).toBe('true');
      expect(nom.getAttribute('aria-invalid')).toBeNull();
      expect(element.querySelector('#telephone')?.getAttribute('aria-required')).toBeNull();

      fixture.componentInstance.enregistrer();
      fixture.detectChanges();

      expect(nom.getAttribute('aria-invalid')).toBe('true');
      expect(nom.getAttribute('aria-describedby')).toBe('nom-error');
      expect(element.querySelector('#nom-error')?.textContent).toContain('This field is required.');
    });
  });

  describe('création', () => {
    let composant: StudentForm;
    let http: HttpTestingController;

    beforeEach(() => {
      composant = creerComposant(null);
      http = TestBed.inject(HttpTestingController);
    });

    it("n'appelle pas l'API si le formulaire est invalide", () => {
      composant.enregistrer();

      http.expectNone('/api/etudiants');

      expect(composant.modeEdition).toBe(false);
      expect(composant.messageErreur('nom')).toBe('This field is required.');
    });

    it('refuse une adresse email invalide', () => {
      remplir(composant);
      composant.form.controls.email.setValue('email-invalide');
      composant.form.controls.email.markAsTouched();

      expect(composant.form.invalid).toBe(true);
      expect(composant.messageErreur('email')).toBe('Please enter a valid email address.');

      http.expectNone('/api/etudiants');
    });

    it('refuse une date de naissance dans le futur', () => {
      remplir(composant);

      composant.form.controls.dateNaissance.setValue('2099-01-01');
      composant.form.controls.dateNaissance.markAsTouched();

      expect(composant.messageErreur('dateNaissance')).toBe('Date of birth must be in the past.');

      http.expectNone('/api/etudiants');
    });

    it('envoie les données nettoyées en POST', () => {
      remplir(composant);
      composant.enregistrer();

      const requete = http.expectOne('/api/etudiants');

      expect(requete.request.method).toBe('POST');
      expect(requete.request.body).toEqual({
        nom: 'El Azami',
        prenom: 'Youssef',
        email: 'youssef@example.com',
        telephone: '0612345678',
        adresse: 'Fès',
        dateNaissance: '2000-01-15',
      });

      expect(composant.enCours()).toBe(true);

      requete.flush({
        id: 1,
        ...requete.request.body,
      });

      expect(composant.enCours()).toBe(false);
    });

    it("affiche le conflit d'email renvoyé par l'API", () => {
      remplir(composant);
      composant.enregistrer();

      http.expectOne('/api/etudiants').flush(
        {
          status: 409,
          message: 'Cette adresse email est déjà utilisée.',
        },
        {
          status: 409,
          statusText: 'Conflict',
        },
      );

      expect(composant.erreurServeur()).toContain('email');
      expect(composant.enCours()).toBe(false);
    });

    it('affiche les erreurs de validation du serveur', () => {
      remplir(composant);
      composant.enregistrer();

      http.expectOne('/api/etudiants').flush(
        {
          status: 400,
          message: 'Données invalides',
          erreurs: {
            email: 'Format email incorrect.',
          },
        },
        {
          status: 400,
          statusText: 'Bad Request',
        },
      );

      expect(composant.messageErreur('email')).toBe('Format email incorrect.');
    });
  });

  describe('modification', () => {
    it('charge un étudiant puis envoie un PUT', () => {
      const composant = creerComposant('3');
      const http = TestBed.inject(HttpTestingController);

      http.expectOne('/api/etudiants/3').flush({
        id: 3,
        nom: 'El Azami',
        prenom: 'Youssef',
        email: 'youssef@example.com',
        telephone: '0612345678',
        adresse: 'Fès',
        dateNaissance: '2000-01-15',
      });

      expect(composant.modeEdition).toBe(true);
      expect(composant.form.controls.nom.value).toBe('El Azami');
      expect(composant.form.controls.email.value).toBe('youssef@example.com');

      composant.form.controls.nom.setValue('El Hassani');
      composant.enregistrer();

      const requete = http.expectOne('/api/etudiants/3');

      expect(requete.request.method).toBe('PUT');
      expect(requete.request.body.nom).toBe('El Hassani');

      requete.flush({
        id: 3,
        ...requete.request.body,
      });

      expect(composant.enCours()).toBe(false);
    });
  });

  describe('validation', () => {
    let composant: StudentForm;

    /** Date du jour au format AAAA-MM-JJ (heure locale, comme le validateur du formulaire). */
    function aujourdhui(): string {
      const d = new Date();
      return [
        d.getFullYear(),
        String(d.getMonth() + 1).padStart(2, '0'),
        String(d.getDate()).padStart(2, '0'),
      ].join('-');
    }

    function saisir(champ: keyof StudentForm['form']['controls'], valeur: string): void {
      const controle = composant.form.controls[champ];
      controle.setValue(valeur);
      controle.markAsTouched();
    }

    beforeEach(() => {
      composant = creerComposant(null);
      remplir(composant);
    });

    it("n'affiche aucun message tant que le champ n'a pas été touché", () => {
      composant.form.controls.nom.setValue('');

      expect(composant.form.controls.nom.invalid).toBe(true);
      expect(composant.messageErreur('nom')).toBeNull();
    });

    it.each(['nom', 'prenom', 'email'] as const)('rend le champ %s obligatoire', (champ) => {
      saisir(champ, '');

      expect(composant.form.invalid).toBe(true);
      expect(composant.messageErreur(champ)).toBe('This field is required.');
    });

    it('accepte un formulaire avec seulement les champs obligatoires', () => {
      saisir('telephone', '');
      saisir('adresse', '');
      saisir('dateNaissance', '');

      expect(composant.form.valid).toBe(true);
    });

    it.each([
      ['nom', 100],
      ['prenom', 100],
      ['adresse', 255],
      ['telephone', 30],
    ] as const)('limite %s à %i caractères', (champ, max) => {
      const valeur = champ === 'telephone' ? '1'.repeat(max) : 'a'.repeat(max);
      saisir(champ, valeur);
      expect(composant.form.controls[champ].valid).toBe(true);

      saisir(champ, valeur + (champ === 'telephone' ? '1' : 'a'));
      expect(composant.messageErreur(champ)).toBe(`Maximum ${max} characters.`);
    });

    it("limite l'e-mail à 255 caractères", () => {
      const domaine = '@example.com';
      saisir('email', 'a'.repeat(256 - domaine.length) + domaine);

      expect(composant.form.controls.email.hasError('maxlength')).toBe(true);
    });

    it.each(['0612345678', '+212 6 12 34 56 78', '06-12-34-56-78'])(
      'accepte le numéro de téléphone « %s »',
      (numero) => {
        saisir('telephone', numero);

        expect(composant.form.controls.telephone.valid).toBe(true);
      },
    );

    it.each(['06.12.34.56.78', '06-abc', '(06) 12 34'])(
      'refuse le numéro de téléphone « %s »',
      (numero) => {
        saisir('telephone', numero);

        expect(composant.messageErreur('telephone')).toBe('Invalid phone number.');
      },
    );

    it("refuse une date de naissance égale à aujourd'hui", () => {
      saisir('dateNaissance', aujourdhui());

      expect(composant.messageErreur('dateNaissance')).toBe('Date of birth must be in the past.');
    });

    it('accepte une date de naissance passée', () => {
      saisir('dateNaissance', '2001-06-30');

      expect(composant.form.controls.dateNaissance.valid).toBe(true);
    });

    it("affiche en priorité l'erreur du serveur sur un champ", () => {
      const controle = composant.form.controls.email;
      controle.setErrors({ required: true, serveur: 'Adresse déjà utilisée.' });
      controle.markAsTouched();

      expect(composant.messageErreur('email')).toBe('Adresse déjà utilisée.');
    });

    it('envoie null pour les champs facultatifs vides', () => {
      saisir('telephone', '   ');
      saisir('adresse', '');
      saisir('dateNaissance', '');
      composant.enregistrer();

      const requete = TestBed.inject(HttpTestingController).expectOne('/api/etudiants');
      expect(requete.request.body).toEqual(
        expect.objectContaining({ telephone: null, adresse: null, dateNaissance: null }),
      );
      requete.flush({ id: 1, ...requete.request.body });
    });
  });
});

describe('StudentForm — identifiant de l’URL (IP-84)', () => {
  function creer(id: string): {
    fixture: ComponentFixture<StudentForm>;
    http: HttpTestingController;
  } {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter(ROUTES),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap({ id }) } },
        },
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(StudentForm);
    fixture.detectChanges();
    return { fixture, http };
  }

  it.each(['abc', '0', '-1', '1.5'])(
    '« %s » : « Student not found », sans GET ni PUT même si on enregistre',
    (id) => {
      const { fixture, http } = creer(id);
      const composant = fixture.componentInstance;
      const vide = (fixture.nativeElement as HTMLElement).querySelector('.empty-state');

      expect(composant.introuvable()).toBe(true);
      expect(composant.id).toBeNull();
      expect(vide?.textContent).toContain('Student not found');
      expect(vide?.querySelector('a')?.getAttribute('href')).toBe('/students');
      expect((fixture.nativeElement as HTMLElement).querySelector('form')).toBeNull();

      remplir(composant);
      composant.enregistrer();

      http.expectNone(() => true);
      http.verify();
    },
  );

  it('« 7 » : charge l’étudiant (GET) puis enregistre avec un PUT sur /7', () => {
    const { fixture, http } = creer('7');
    const composant = fixture.componentInstance;
    http.expectOne('/api/etudiants/7').flush({
      id: 7,
      nom: 'El Amrani',
      prenom: 'Sara',
      email: 'sara@example.ma',
      telephone: null,
      adresse: null,
      dateNaissance: null,
    });

    composant.enregistrer();

    const requete = http.expectOne('/api/etudiants/7');
    expect(requete.request.method).toBe('PUT');
    requete.flush({});
    http.verify();
  });

  it('création : id vaut null, sans « not found » ni appel au chargement', () => {
    const composant = creerComposant(null);

    expect(composant.id).toBeNull();
    expect(composant.modeEdition).toBe(false);
    expect(composant.introuvable()).toBe(false);
    TestBed.inject(HttpTestingController).expectNone(() => true);
  });
});
