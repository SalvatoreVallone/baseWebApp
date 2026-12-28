import { Pipe, PipeTransform, inject } from '@angular/core';

import { TranslateService } from '@ngx-translate/core';

import { ADMINISTRATOR_ROLE, REGISTERED_USER_ROLE, RoleSummary } from './role.model';

/**
 * Il nome di un ruolo da mostrare (B9b): tradotto per quelli di sistema, scelto dall'amministratore per gli altri. Un ruolo
 * che non è nell'elenco, come quelli creati a mano prima di B9b, resta con il suo codice.
 */
@Pipe({
  name: 'roleName',
  // Come `translate`: il nome cambia con la lingua.
  pure: false,
})
export class RoleNamePipe implements PipeTransform {
  private readonly translateService = inject(TranslateService);

  transform(code: string, roles: Pick<RoleSummary, 'code' | 'name'>[]): string {
    if (code === ADMINISTRATOR_ROLE) {
      return this.translateService.instant('roles.administrator') as string;
    }
    if (code === REGISTERED_USER_ROLE) {
      return this.translateService.instant('roles.registeredUser') as string;
    }
    return roles.find(role => role.code === code)?.name ?? code;
  }
}
