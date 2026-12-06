import { Component, input } from '@angular/core';

/**
 * Libellé + champ projeté + message d'erreur.
 * Les styles sont globaux (styles/_forms.scss) : le champ projeté n'appartient pas à ce composant.
 * Le message d'erreur porte l'id `<controlId>-error`, à référencer par aria-describedby sur le champ.
 */
@Component({
  selector: 'app-ui-form-field',
  templateUrl: './ui-form-field.html',
})
export class UiFormField {
  readonly label = input('');
  readonly required = input(false);
  readonly controlId = input('');
  readonly error = input<string | null>(null);
}
