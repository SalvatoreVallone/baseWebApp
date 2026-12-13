import { HttpClient, HttpContext } from '@angular/common/http';
import { Service, inject } from '@angular/core';

import { Observable, catchError, map, of, shareReplay } from 'rxjs';

import { serverApiUrl } from 'app/config';
import { AccountService } from 'app/core/auth';
import { SKIP_ERROR_ALERT } from 'app/core/interceptor/error-handler.interceptor';
import { Authority } from 'app/shared/jhipster/constants';

/** Risposta della pagina di discovery dell'actuator (`GET /management`). */
interface DiscoveryResponse {
  _links?: Record<string, unknown>;
}

/**
 * Endpoint dell'actuator richiesti da ciascuna pagina di amministrazione (B4d, R3): la pagina è
 * disponibile solo se sono esposti tutti. Health, Gestione utenti e Authority non dipendono da qui.
 */
export const ADMIN_PAGE_ENDPOINTS = {
  metrics: ['jhimetrics'],
  configuration: ['configprops', 'env'],
  logs: ['loggers'],
  docs: ['jhiopenapigroups'],
} as const satisfies Record<string, readonly string[]>;

export type AdminPage = keyof typeof ADMIN_PAGE_ENDPOINTS;

/** Vero se gli endpoint richiesti dalla pagina sono tutti in `endpoints`. */
export function isAdminPageAvailable(page: AdminPage, endpoints: ReadonlySet<string>): boolean {
  return ADMIN_PAGE_ENDPOINTS[page].every(id => endpoints.has(id));
}

const NO_ENDPOINTS: ReadonlySet<string> = new Set<string>();

/**
 * Endpoint dell'actuator esposti dal backend (B4d, R2), letti dalla discovery di
 * `/management`: il menu e le rotte admin seguono la configurazione reale del deploy invece
 * del nome del profilo. La chiamata parte solo per un utente ROLE_ADMIN (per gli altri risponderebbe
 * 401/403), una volta per account; se fallisce, nessun endpoint risulta esposto e non compaiono avvisi.
 */
@Service()
export class ManagementEndpointsService {
  private readonly http = inject(HttpClient);
  private readonly accountService = inject(AccountService);

  private readonly discoveryUrl = `${serverApiUrl}management`;
  private endpoints$?: Observable<ReadonlySet<string>>;
  private cachedLogin?: string;

  /** Id degli endpoint esposti per l'account corrente; insieme vuoto se non è ROLE_ADMIN. */
  exposedEndpoints(): Observable<ReadonlySet<string>> {
    const account = this.accountService.account();
    if (!account || !this.accountService.hasAnyAuthority(Authority.ADMIN)) {
      this.endpoints$ = undefined;
      this.cachedLogin = undefined;
      return of(NO_ENDPOINTS);
    }
    if (!this.endpoints$ || this.cachedLogin !== account.login) {
      this.cachedLogin = account.login;
      this.endpoints$ = this.http
        .get<DiscoveryResponse>(this.discoveryUrl, { context: new HttpContext().set(SKIP_ERROR_ALERT, true) })
        .pipe(
          map(response => new Set(Object.keys(response._links ?? {})) as ReadonlySet<string>),
          catchError(() => of(NO_ENDPOINTS)),
          shareReplay(1),
        );
    }
    return this.endpoints$;
  }
}
