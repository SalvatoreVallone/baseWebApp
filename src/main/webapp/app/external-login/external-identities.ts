import { Component, OnInit, inject, signal } from '@angular/core';

import { catchError, forkJoin, of, switchMap } from 'rxjs';

import ExternalIdentityLink from './external-identity-link';
import { ExternalIdentity, ExternalLoginProvider } from './external-login.model';
import { ExternalLoginService } from './external-login.service';

/** Gli account esterni dell'utente corrente, nelle impostazioni (B13). Senza provider attivi non mostra nulla. */
@Component({
  selector: 'jhi-external-identities',
  imports: [ExternalIdentityLink],
  template: `
    @for (provider of providers(); track provider.id) {
      <jhi-external-identity-link
        [provider]="provider"
        [identity]="identityOf(provider)"
        [linkAllowed]="linkAllowed()"
        [justLinked]="provider.id === linkedProvider"
        (unlinked)="remove(provider)"
      />
    }
  `,
})
export default class ExternalIdentities implements OnInit {
  readonly providers = signal<ExternalLoginProvider[]>([]);
  readonly identities = signal<ExternalIdentity[]>([]);
  readonly linkAllowed = signal(false);

  private readonly externalLoginService = inject(ExternalLoginService);

  // eslint-disable-next-line @typescript-eslint/member-ordering -- usa il servizio, che deve venire prima
  protected readonly linkedProvider = this.externalLoginService.takeLinkedProvider();

  ngOnInit(): void {
    this.externalLoginService
      .providers()
      .pipe(
        switchMap(providers =>
          providers.length > 0
            ? forkJoin({ providers: of(providers), mine: this.externalLoginService.identities() }).pipe(catchError(() => of(null)))
            : of(null),
        ),
      )
      .subscribe(loaded => {
        if (loaded) {
          this.identities.set(loaded.mine.identities);
          this.linkAllowed.set(loaded.mine.linkAllowed);
          this.providers.set(loaded.providers);
        }
      });
  }

  protected identityOf({ id }: ExternalLoginProvider): ExternalIdentity | undefined {
    return this.identities().find(({ provider }) => provider === id);
  }

  protected remove({ id }: ExternalLoginProvider): void {
    this.identities.update(identities => identities.filter(({ provider }) => provider !== id));
  }
}
