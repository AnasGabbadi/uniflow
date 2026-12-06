import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { ConfirmationDialog } from '../../components/shared/confirmation-dialog/confirmation-dialog';
import { UiAlert } from '../../components/shared/ui-alert/ui-alert';
import { UiLoading } from '../../components/shared/ui-loading/ui-loading';
import { Etudiant } from '../../models/etudiant.model';
import { messageErreurApi } from '../../services/api-error-messages';
import { EtudiantService } from '../../services/etudiant.service';
import { lireIdRoute } from '../../utils/route-id';
import {
  CLE_SUCCES_ETUDIANTS,
  messageEtudiantSupprime,
  messageSuppressionEtudiant,
} from '../students/student-messages';

@Component({
  selector: 'app-student-detail',
  imports: [RouterLink, DatePipe, ConfirmationDialog, UiAlert, UiLoading],
  templateUrl: './student-detail.html',
})
export class StudentDetail implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly etudiantService = inject(EtudiantService);

  readonly student = signal<Etudiant | null>(null);
  readonly loading = signal(true);
  readonly notFound = signal(false);
  readonly error = signal<string | null>(null);
  readonly confirmationOuverte = signal(false);
  /** Vrai pendant la requête de suppression : le bouton « Delete » est désactivé. */
  readonly suppressionEnCours = signal(false);

  readonly messageSuppression = computed(() => {
    const etudiant = this.student();
    return etudiant ? messageSuppressionEtudiant(etudiant) : '';
  });

  ngOnInit(): void {
    this.charger();
  }

  /** Charge l'étudiant ; rappelée par le bouton « Retry » après une erreur. */
  charger(): void {
    const id = lireIdRoute(this.route);
    if (id === null) {
      this.notFound.set(true);
      this.loading.set(false);
      return;
    }

    this.loading.set(true);
    this.error.set(null);
    this.etudiantService.obtenir(id).subscribe({
      next: (etudiant) => {
        this.student.set(etudiant);
        this.loading.set(false);
      },
      error: (err: unknown) => {
        if (err instanceof HttpErrorResponse && err.status === 404) {
          this.notFound.set(true);
        } else {
          this.error.set(messageErreurApi(err));
        }
        this.loading.set(false);
      },
    });
  }

  supprimer(): void {
    const etudiant = this.student();
    this.confirmationOuverte.set(false);
    if (!etudiant) {
      return;
    }
    this.error.set(null);
    this.suppressionEnCours.set(true);
    this.etudiantService.supprimer(etudiant.id).subscribe({
      next: () => {
        this.suppressionEnCours.set(false);
        void this.router.navigate(['/students'], {
          state: { [CLE_SUCCES_ETUDIANTS]: messageEtudiantSupprime(etudiant) },
        });
      },
      error: (err: unknown) => {
        this.error.set(messageErreurApi(err));
        this.suppressionEnCours.set(false);
      },
    });
  }
}
