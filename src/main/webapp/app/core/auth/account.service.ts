import { HttpClient } from '@angular/common/http';
import { Service, inject, signal } from '@angular/core';
import { Router } from '@angular/router';

import { TranslateService } from '@ngx-translate/core';
import { Observable, catchError, of, shareReplay, tap } from 'rxjs';

import { serverApiUrl } from 'app/config';

import { Account } from './account.model';
import { StateStorageService } from './state-storage.service';

function hasSameAccess(first: Account, second: Account): boolean {
  const access = ({ authorities, permissions }: Account): string => [...authorities, '', ...(permissions ?? [])].sort().join(' ');
  return access(first) === access(second);
}

@Service()
export class AccountService {
  private readonly userIdentity = signal<Account | null>(null);
  // eslint-disable-next-line @typescript-eslint/member-ordering
  readonly account = this.userIdentity.asReadonly();
  private accountCache$?: Observable<Account> | null;

  private readonly translateService = inject(TranslateService);
  private readonly http = inject(HttpClient);
  private readonly stateStorageService = inject(StateStorageService);
  private readonly router = inject(Router);

  save(account: Account): Observable<{}> {
    return this.http.post(`${serverApiUrl}api/account`, account);
  }

  authenticate(identity: Account | null): void {
    this.userIdentity.set(identity);
    if (!identity) {
      this.accountCache$ = null;
    }
  }

  hasAnyAuthority(authorities: string[] | string): boolean {
    const userIdentity = this.userIdentity();
    if (!userIdentity) {
      return false;
    }
    if (!Array.isArray(authorities)) {
      authorities = [authorities];
    }
    return userIdentity.authorities.some((authority: string) => authorities.includes(authority));
  }

  /**
   * B9b: se l'utente corrente ha almeno uno dei permessi (es. `invoices.read`). Un amministratore li ha tutti.
   * Serve a mostrare o nascondere: l'accesso vero lo decide il backend.
   */
  hasPermission(permissions: string[] | string): boolean {
    const granted = this.userIdentity()?.permissions ?? [];
    return (Array.isArray(permissions) ? permissions : [permissions]).some(permission => granted.includes(permission));
  }

  /**
   * B9b: rilegge ruoli e permessi, che un amministratore può cambiare mentre la sessione è aperta. L'account si sostituisce
   * solo se sono cambiati: chi reagisce al suo cambio con una richiesta rifiutata non entra in un ciclo.
   */
  refreshAccess(): void {
    this.fetch().subscribe({
      next: account => {
        const current = this.userIdentity();
        if (current?.login === account.login && !hasSameAccess(current, account)) {
          this.accountCache$ = of(account);
          this.authenticate(account);
        }
      },
      error() {
        // Resta l'account di prima: un 401 lo gestisce la prossima richiesta.
      },
    });
  }

  identity(force?: boolean): Observable<Account | null> {
    if (!this.accountCache$ || force) {
      this.accountCache$ = this.fetch().pipe(
        tap((account: Account) => {
          this.authenticate(account);

          // After retrieve the account info, the language will be changed to
          // the user's preferred language configured in the account setting
          // unless user have chosen another language in the current session
          if (account.langKey && !this.stateStorageService.getLocale()) {
            this.translateService.use(account.langKey);
          }

          this.navigateToStoredUrl();
        }),
        shareReplay(),
      );
    }
    return this.accountCache$.pipe(catchError(() => of(null)));
  }

  isAuthenticated(): boolean {
    return this.userIdentity() !== null;
  }

  private fetch(): Observable<Account> {
    return this.http.get<Account>(`${serverApiUrl}api/account`);
  }

  private navigateToStoredUrl(): void {
    // previousState can be set in the authExpiredInterceptor and in the userRouteAccessService
    // if login is successful, go to stored previousState and clear previousState
    const previousUrl = this.stateStorageService.getUrl();
    if (previousUrl) {
      this.stateStorageService.clearUrl();
      this.router.navigateByUrl(previousUrl);
    }
  }
}
