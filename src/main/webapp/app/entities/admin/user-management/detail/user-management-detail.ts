import { Component, inject, input } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { catchError, of } from 'rxjs';

import { RoleBadges } from 'app/admin/roles/role-badges';
import { RoleService } from 'app/admin/roles/role.service';
import { Alert, AlertError } from 'app/shared/alert';
import { FormatMediumDatetimePipe } from 'app/shared/date';
import { TranslateDirective } from 'app/shared/language';
import { IUserManagement } from '../user-management.model';

@Component({
  selector: 'jhi-user-management-detail',
  templateUrl: './user-management-detail.html',
  imports: [FontAwesomeModule, Alert, AlertError, TranslateDirective, RouterLink, FormatMediumDatetimePipe, RoleBadges],
})
export class UserManagementDetail {
  readonly userManagement = input<IUserManagement | null>(null);
  /** B9b: per mostrare i nomi dei ruoli; se non si leggono restano i codici. */
  readonly roles = toSignal(
    inject(RoleService)
      .query()
      .pipe(catchError(() => of([]))),
    { initialValue: [] },
  );

  previousState(): void {
    globalThis.history.back();
  }
}
