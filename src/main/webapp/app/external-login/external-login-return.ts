import { Component, OnInit, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { EMPTY, Observable, map, switchMap } from 'rxjs';

import { AccountService, StateStorageService } from 'app/core/auth';
import { LoginService } from 'app/login/login.service';
import { TranslateDirective } from 'app/shared/language';

import { ExternalLoginCompletion } from './external-login.model';
import { ExternalLoginService, externalLoginErrorKey } from './external-login.service';

const SETTINGS_URL = '/account/settings';

/**
 * La pagina su cui il server rimanda il browser dopo il provider (B13). L'indirizzo non dice nulla dell'esito: lo si chiede
 * al server, che lo lega al browser con un cookie.
 */
@Component({
  selector: 'jhi-external-login-return',
  imports: [TranslateDirective, RouterLink],
  templateUrl: './external-login-return.html',
})
export default class ExternalLoginReturn implements OnInit {
  readonly errorKey = signal<string | null>(null);

  protected readonly accountService = inject(AccountService);
  protected readonly settingsUrl = SETTINGS_URL;

  private readonly externalLoginService = inject(ExternalLoginService);
  private readonly loginService = inject(LoginService);
  private readonly router = inject(Router);
  private readonly stateStorageService = inject(StateStorageService);

  ngOnInit(): void {
    // La destinazione si usa qui: se restasse salvata, la lettura dell'account lascerebbe la pagina prima dell'esito.
    const requestedUrl = this.stateStorageService.getUrl();
    this.stateStorageService.clearUrl();

    // Prima l'account attuale: la sua risposta, se arrivasse dopo il nuovo accesso, rimetterebbe l'utente di prima.
    this.accountService
      .identity()
      .pipe(
        switchMap(() => this.externalLoginService.complete()),
        switchMap(completion => this.conclude(completion, requestedUrl)),
      )
      .subscribe({
        // Questa pagina non resta nella cronologia: tornandoci l'esito risulterebbe scaduto.
        next: url => {
          this.router.navigateByUrl(url, { replaceUrl: true });
        },
        error: (error: unknown) => {
          if (requestedUrl && !this.accountService.isAuthenticated()) {
            this.stateStorageService.storeUrl(requestedUrl);
          }
          this.errorKey.set(externalLoginErrorKey(error) ?? 'error.externalLoginFailed');
        },
      });
  }

  private conclude(completion: ExternalLoginCompletion, requestedUrl: string | null): Observable<string> {
    if (completion.outcome === 'LINK_PENDING') {
      return this.link();
    }
    this.stateStorageService.storeAuthenticationToken(completion.id_token, completion.rememberMe);
    return this.accountService.identity(true).pipe(
      map(account => {
        if (!account) {
          this.loginService.logout();
          throw new Error('The account is not available after the external login');
        }
        return requestedUrl && !requestedUrl.startsWith('/login') ? requestedUrl : '/';
      }),
    );
  }

  private link(): Observable<string> {
    if (!this.accountService.isAuthenticated()) {
      // Senza un utente la conferma riceverebbe 401, che porta al login senza spiegazioni.
      this.errorKey.set('error.externalLoginExpired');
      return EMPTY;
    }
    return this.externalLoginService.completeLink().pipe(map(() => SETTINGS_URL));
  }
}
