import { Component, input } from '@angular/core';

import { RoleNamePipe } from './role-name.pipe';
import { RoleSummary } from './role.model';

/** I ruoli di un utente con i loro nomi (B9b). */
@Component({
  selector: 'jhi-role-badges',
  template: `
    @for (code of codes(); track code) {
      <span class="badge bg-info text-dark text-wrap me-1 mb-1">{{ code | roleName: roles() }}</span>
    }
  `,
  // Un nome va a capo fra le parole; una parola si spezza solo se da sola non ci sta.
  styles: '.badge { overflow-wrap: break-word; max-width: 20rem; }',
  imports: [RoleNamePipe],
})
export class RoleBadges {
  readonly codes = input.required<string[]>();
  readonly roles = input.required<Pick<RoleSummary, 'code' | 'name'>[]>();
}
