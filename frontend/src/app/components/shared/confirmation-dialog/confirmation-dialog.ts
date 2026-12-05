import { Component, ElementRef, effect, input, output, viewChild } from '@angular/core';

let compteur = 0;

/**
 * Boîte de confirmation modale (role="alertdialog").
 * - à l'ouverture, le focus va sur le premier bouton (le choix sans risque) ;
 * - Échap ferme la boîte (émet `cancelled`) ;
 * - à la fermeture, le focus revient à l'élément qui avait le focus avant l'ouverture.
 */
@Component({
  selector: 'app-confirmation-dialog',
  templateUrl: './confirmation-dialog.html',
  styleUrl: './confirmation-dialog.scss',
  host: { '(document:keydown.escape)': 'fermerParEchap()' },
})
export class ConfirmationDialog {
  readonly open = input(false);
  readonly title = input('');
  readonly message = input('');
  readonly confirmLabel = input('Confirm');
  readonly cancelLabel = input('Cancel');

  readonly confirmed = output<void>();
  readonly cancelled = output<void>();

  private readonly identifiant = ++compteur;
  readonly titreId = `dialog-title-${this.identifiant}`;
  readonly messageId = `dialog-message-${this.identifiant}`;

  private readonly premierBouton = viewChild<ElementRef<HTMLButtonElement>>('premierBouton');
  private focusPrecedent: HTMLElement | null = null;

  constructor() {
    // Mémorise l'élément actif à l'ouverture, et le lui rend à la fermeture.
    effect(() => {
      if (this.open()) {
        const actif = document.activeElement;
        this.focusPrecedent = actif instanceof HTMLElement ? actif : null;
      } else if (this.focusPrecedent) {
        const precedent = this.focusPrecedent;
        this.focusPrecedent = null;
        if (precedent.isConnected) {
          precedent.focus();
        }
      }
    });

    // Le bouton n'existe qu'une fois la boîte affichée : on le focalise dès qu'il apparaît.
    effect(() => {
      this.premierBouton()?.nativeElement.focus();
    });
  }

  fermerParEchap(): void {
    if (this.open()) {
      this.cancelled.emit();
    }
  }
}
