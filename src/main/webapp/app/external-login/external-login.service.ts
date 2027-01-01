import { DOCUMENT } from '@angular/common';
import { HttpClient, HttpContext, HttpErrorResponse } from '@angular/common/http';
import { InjectionToken, Service, inject } from '@angular/core';

import dayjs from 'dayjs/esm';
import { Observable, catchError, map, of } from 'rxjs';

import { serverApiUrl } from 'app/config';
import { SKIP_ERROR_ALERT } from 'app/core/interceptor/error-handler.interceptor';

import {
  EXTERNAL_LOGIN_PROVIDERS,
  ExternalIdentities,
  ExternalLoginCompletion,
  ExternalLoginProvider,
  RestExternalIdentities,
  RestExternalIdentity,
} from './external-login.model';

/** Porta il browser fuori dall'app. È un token perché nei test `location` non si può sostituire. */
export const LEAVE_APP = new InjectionToken<(url: string) => void>('LEAVE_APP', {
  providedIn: 'root',
  factory() {
    const document = inject(DOCUMENT);
    return (url: string): void => document.location.assign(url);
  },
});

/** Gli errori di questi endpoint che hanno un testo proprio. */
const ERROR_KEYS = [
  'error.externalLoginExpired',
  'error.externalLoginCancelled',
  'error.externalLoginFailed',
  'error.externalLoginNotAllowed',
  'error.externalIdentityInUse',
  'error.externalIdentityAlreadyLinked',
  'error.externalIdentityAdministrator',
];

/** La chiave del messaggio scelto dal server, se è uno di quelli previsti. */
export function externalLoginErrorKey(error: unknown): string | undefined {
  const body = (error instanceof HttpErrorResponse ? error.error : null) as { message?: unknown } | null;
  return ERROR_KEYS.find(key => key === body?.message);
}

/** Accesso con un provider esterno e account collegati all'utente corrente (B13). Gli errori li mostra chi chiama. */
@Service()
export class ExternalLoginService {
  private linkedProvider: string | null = null;

  private readonly http = inject(HttpClient);
  private readonly leaveApp = inject(LEAVE_APP);

  private readonly loginUrl = `${serverApiUrl}api/v1/external-login`;
  private readonly identitiesUrl = `${serverApiUrl}api/v1/external-identities`;

  /** I provider attivi, nessuno se non si riesce a leggerli: resta l'accesso con la password. */
  providers(): Observable<ExternalLoginProvider[]> {
    return this.http.get<{ id: string }[]>(`${this.loginUrl}/providers`, this.options()).pipe(
      map(active => EXTERNAL_LOGIN_PROVIDERS.filter(({ id }) => active.some(provider => provider.id === id))),
      catchError(() => of([])),
    );
  }

  /** Avvia un accesso e porta il browser dal provider. */
  signIn(provider: string, rememberMe: boolean, langKey: string | null): Observable<void> {
    return this.http
      .post<{ authorizationUrl: string }>(`${this.providerUrl(this.loginUrl, provider)}/start`, { rememberMe, langKey }, this.options())
      .pipe(map(({ authorizationUrl }) => this.goToProvider(authorizationUrl)));
  }

  /** Chiede l'esito al ritorno dal provider. Un accesso riuscito si consegna una volta sola. */
  complete(): Observable<ExternalLoginCompletion> {
    return this.http.post<ExternalLoginCompletion>(`${this.loginUrl}/complete`, {}, this.options());
  }

  identities(): Observable<ExternalIdentities> {
    return this.http.get<RestExternalIdentities>(this.identitiesUrl, this.options()).pipe(
      map(({ linkAllowed, identities }) => ({
        linkAllowed,
        identities: identities.map(identity => ({ ...identity, linkedAt: dayjs(identity.linkedAt) })),
      })),
    );
  }

  /** Avvia il collegamento all'utente corrente e porta il browser dal provider. */
  link(provider: string, password: string): Observable<void> {
    return this.http
      .post<{ authorizationUrl: string }>(`${this.providerUrl(this.identitiesUrl, provider)}/link`, { password }, this.options())
      .pipe(map(({ authorizationUrl }) => this.goToProvider(authorizationUrl)));
  }

  /** Conclude il collegamento, che il server accetta solo dall'utente che lo ha avviato. */
  completeLink(): Observable<void> {
    return this.http.post<RestExternalIdentity>(`${this.identitiesUrl}/link/complete`, {}, this.options()).pipe(
      map(({ provider }) => {
        this.linkedProvider = provider;
      }),
    );
  }

  unlink(provider: string, password: string): Observable<unknown> {
    return this.http.post(`${this.providerUrl(this.identitiesUrl, provider)}/unlink`, { password }, this.options());
  }

  /** Il provider appena collegato, da annunciare una volta sola nelle impostazioni. */
  takeLinkedProvider(): string | null {
    const provider = this.linkedProvider;
    this.linkedProvider = null;
    return provider;
  }

  private goToProvider(url: string): void {
    // Solo https: un indirizzo `javascript:` verrebbe eseguito nella pagina. L'indirizzo non va nell'errore.
    if (!URL.canParse(url) || new URL(url).protocol !== 'https:') {
      throw new Error('Unexpected address of the external login provider');
    }
    this.leaveApp(url);
  }

  private providerUrl(baseUrl: string, provider: string): string {
    return `${baseUrl}/${encodeURIComponent(provider)}`;
  }

  private options(): { context: HttpContext } {
    return { context: new HttpContext().set(SKIP_ERROR_ALERT, true) };
  }
}
