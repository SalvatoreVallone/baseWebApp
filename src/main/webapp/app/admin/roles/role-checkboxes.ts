import { Component, input, output } from '@angular/core';

import { TranslateDirective } from 'app/shared/language';

import { RoleNamePipe } from './role-name.pipe';
import { RoleSummary } from './role.model';

/** Un ruolo da assegnare; senza `role` è un'authority creata a mano prima di B9b, che ha solo il codice. */
export interface RoleChoice {
  code: string;
  role?: RoleSummary;
  depth: number;
}

/** Le caselle con cui si scelgono i ruoli di un utente, rientrate come nell'albero (B9b, B9c). */
@Component({
  selector: 'jhi-role-checkboxes',
  templateUrl: './role-checkboxes.html',
  // Un blocco: la legenda di Bootstrap è flottante, e in linea la prima casella le finirebbe accanto.
  styles: ':host { display: block; }',
  imports: [TranslateDirective, RoleNamePipe],
})
export class RoleCheckboxes {
  readonly choices = input.required<RoleChoice[]>();
  /** I codici dei ruoli scelti. */
  readonly selected = input.required<string[]>();
  readonly toggled = output<{ code: string; isAssigned: boolean }>();
}
