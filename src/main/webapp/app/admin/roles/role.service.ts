import { HttpClient, HttpContext } from '@angular/common/http';
import { Service, inject } from '@angular/core';

import { Observable, map } from 'rxjs';

import { serverApiUrl } from 'app/config';
import { SKIP_ERROR_ALERT } from 'app/core/interceptor/error-handler.interceptor';

import { IPermission, IRole, IRoleChange } from './role.model';

/**
 * Ruoli e permessi (B9b). Gli errori li mostra chi chiama, vicino a dove servono e finché servono: per questo le richieste
 * non passano dagli avvisi, che spariscono dopo pochi secondi.
 */
@Service()
export class RoleService {
  private readonly http = inject(HttpClient);

  private readonly rolesUrl = `${serverApiUrl}api/v1/roles`;
  private readonly permissionsUrl = `${serverApiUrl}api/v1/permissions`;
  private readonly authoritiesUrl = `${serverApiUrl}api/authorities`;

  query(): Observable<IRole[]> {
    return this.http.get<IRole[]>(this.rolesUrl, this.options());
  }

  permissions(): Observable<IPermission[]> {
    return this.http.get<IPermission[]>(this.permissionsUrl, this.options());
  }

  /** I codici di tutti i ruoli assegnabili, compresi quelli creati a mano prima di B9b, che non sono in `query()`. */
  assignableCodes(): Observable<string[]> {
    return this.http
      .get<{ name: string }[]>(this.authoritiesUrl, this.options())
      .pipe(map(authorities => authorities.map(({ name }) => name)));
  }

  create(change: IRoleChange): Observable<IRole> {
    return this.http.post<IRole>(this.rolesUrl, change, this.options());
  }

  update(code: string, change: IRoleChange): Observable<IRole> {
    return this.http.put<IRole>(this.roleUrl(code), change, this.options());
  }

  delete(code: string, removeFromUsers: boolean): Observable<undefined> {
    return this.http.delete<undefined>(this.roleUrl(code), { ...this.options(), params: { removeFromUsers } });
  }

  private roleUrl(code: string): string {
    return `${this.rolesUrl}/${encodeURIComponent(code)}`;
  }

  private options(): { context: HttpContext } {
    return { context: new HttpContext().set(SKIP_ERROR_ALERT, true) };
  }
}
