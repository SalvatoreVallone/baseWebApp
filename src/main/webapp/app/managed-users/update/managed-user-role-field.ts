import { Component, computed, input, model } from '@angular/core';

import { RoleCheckboxes, RoleChoice } from 'app/admin/roles/role-checkboxes';
import { buildRoleBranches, flattenRoleTree } from 'app/admin/roles/role-tree';
import { TranslateDirective } from 'app/shared/language';
import { AssignableRole } from '../managed-user.model';

/** La scelta dei ruoli di un utente gestito (B9c): almeno uno, fra quelli assegnabili. */
@Component({
  selector: 'jhi-managed-user-role-field',
  template: `
    <fieldset class="mb-3" data-cy="managedUserRoles">
      <legend class="form-label fs-6 mb-2" jhiTranslate="roles.title">Roles</legend>
      <jhi-role-checkboxes [choices]="choices()" [selected]="selected()" (toggled)="toggle($event.code, $event.isAssigned)" />
      @if (isErrorShown() && selected().length === 0) {
        <small class="form-text text-danger" role="alert" data-cy="managedUserRolesRequired" jhiTranslate="managedUsers.rolesRequired"
          >At least one role is required.</small
        >
      }
    </fieldset>
  `,
  imports: [RoleCheckboxes, TranslateDirective],
})
export class ManagedUserRoleField {
  readonly roles = input.required<AssignableRole[]>();
  readonly isErrorShown = input(false);
  /** I codici dei ruoli scelti. */
  readonly selected = model.required<string[]>();

  readonly choices = computed<RoleChoice[]>(() =>
    flattenRoleTree(buildRoleBranches(this.roles())).map(({ role, depth }) => ({ code: role.code, role, depth })),
  );

  toggle(code: string, isAssigned: boolean): void {
    const others = this.selected().filter(selected => selected !== code);
    this.selected.set(isAssigned ? [...others, code] : others);
  }
}
