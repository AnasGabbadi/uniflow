import { Component, input, output } from '@angular/core';

export type VarianteBouton = 'primary' | 'secondary' | 'danger' | 'link';

/** Bouton commun : applique les classes globales .btn et .btn-<variante> (styles/_buttons.scss). */
@Component({
  selector: 'app-ui-button',
  templateUrl: './ui-button.html',
})
export class UiButton {
  readonly label = input('Submit');
  readonly variant = input<VarianteBouton>('primary');
  readonly disabled = input(false);

  readonly clicked = output<void>();
}
