import { HttpClient, HttpContext, HttpErrorResponse, HttpResponse } from '@angular/common/http';
import { Service, inject } from '@angular/core';

import dayjs from 'dayjs/esm';
import { Observable, map } from 'rxjs';

import { RoleProblem, toRoleProblem } from 'app/admin/roles/role-problem';
import { serverApiUrl } from 'app/config';
import { SKIP_ERROR_ALERT } from 'app/core/interceptor/error-handler.interceptor';
import { createRequestOption } from 'app/core/request';

import { AssignableRole, IManagedUser, INewManagedUser, RestManagedUser } from './managed-user.model';

/** Gestione delegata degli utenti (B9c). Quali utenti e quali ruoli lo decide il server. Gli errori li mostra chi chiama. */
@Service()
export class ManagedUserService {
  private readonly http = inject(HttpClient);

  private readonly usersUrl = `${serverApiUrl}api/v1/managed-users`;

  query(request: { page: number; size: number; sort: string[] }): Observable<HttpResponse<IManagedUser[]>> {
    return this.http
      .get<RestManagedUser[]>(this.usersUrl, { ...this.options(), params: createRequestOption(request), observe: 'response' })
      .pipe(map(response => response.clone({ body: response.body?.map(toManagedUser) ?? [] })));
  }

  find(login: string): Observable<IManagedUser> {
    return this.http.get<RestManagedUser>(this.userUrl(login), this.options()).pipe(map(toManagedUser));
  }

  assignableRoles(): Observable<AssignableRole[]> {
    return this.http.get<AssignableRole[]>(`${this.usersUrl}/roles/assignable`, this.options());
  }

  create(user: INewManagedUser): Observable<IManagedUser> {
    return this.http.post<RestManagedUser>(this.usersUrl, user, this.options()).pipe(map(toManagedUser));
  }

  replaceRoles(login: string, roles: string[]): Observable<IManagedUser> {
    return this.http.put<RestManagedUser>(`${this.userUrl(login)}/roles`, { roles }, this.options()).pipe(map(toManagedUser));
  }

  deactivate(login: string): Observable<unknown> {
    return this.http.post(`${this.userUrl(login)}/deactivate`, null, this.options());
  }

  private userUrl(login: string): string {
    return `${this.usersUrl}/${encodeURIComponent(login)}`;
  }

  private options(): { context: HttpContext } {
    return { context: new HttpContext().set(SKIP_ERROR_ALERT, true) };
  }
}

/** Il messaggio di un errore. Un 404 non dice se l'utente non esiste o non è gestibile, e nemmeno la pagina lo sa. */
export function toManagedUserProblem(error: HttpErrorResponse): RoleProblem {
  if (error.status === 404) {
    return { key: 'managedUsers.notFound', params: {} };
  }
  const { fieldErrors } = (error.error ?? {}) as { fieldErrors?: { field: string }[] };
  if (Array.isArray(fieldErrors) && fieldErrors.some(({ field }) => field === 'firstName' || field === 'lastName')) {
    // La lunghezza la controlla già la pagina: restano i caratteri.
    return { key: 'managedUsers.invalidCharacters', params: {} };
  }
  return toRoleProblem(error);
}

function toManagedUser(user: RestManagedUser): IManagedUser {
  return { ...user, createdDate: user.createdDate ? dayjs(user.createdDate) : null };
}
