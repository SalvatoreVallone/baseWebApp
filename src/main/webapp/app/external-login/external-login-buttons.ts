import { Component, ElementRef, OnInit, effect, inject, input, signal, viewChild } from '@angular/core';
import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';

import { TranslateService } from '@ngx-translate/core';

import { TranslateDirective } from 'app/shared/language';

import { ExternalLoginProvider } from './external-login.model';
import { ExternalLoginService } from './external-login.service';

const TOO_MANY_REQUESTS: number = HttpStatusCode.TooManyRequests;

/** I pulsanti dei provider esterni nella pagina di accesso (B13). Senza provider attivi non mostra nulla. */
@Component({
  selector: 'jhi-external-login-buttons',
  imports: [TranslateDirective],
  templateUrl: './external-login-buttons.html',
  styleUrl: './external-login-buttons.scss',
  // Chi torna indietro dal provider può ritrovare la pagina com'era, con il pulsante ancora disabilitato.
  host: { '(window:pageshow)': 'starting.set(false)' },
})
export default class ExternalLoginButtons implements OnInit {
  readonly rememberMe = input(false);

  readonly providers = signal<ExternalLoginProvider[]>([]);
  readonly starting = signal(false);
  readonly error = signal<{ key: string; provider: string } | null>(null);

  private readonly errorElement = viewChild<ElementRef<HTMLElement>>('errorElement');
  private readonly externalLoginService = inject(ExternalLoginService);
  private readonly translateService = inject(TranslateService);

  constructor() {
    // Il pulsante premuto, disabilitato durante l'avvio, ha perso il focus.
    effect(() => this.errorElement()?.nativeElement.focus());
  }

  ngOnInit(): void {
    this.externalLoginService.providers().subscribe(providers => this.providers.set(providers));
  }

  start(provider: ExternalLoginProvider): void {
    if (this.starting()) {
      return;
    }
    this.starting.set(true);
    this.error.set(null);
    this.externalLoginService.signIn(provider.id, this.rememberMe(), this.translateService.getCurrentLang()).subscribe({
      // Se riesce il pulsante resta disabilitato: il browser sta lasciando la pagina.
      error: (error: unknown) => {
        const tooManyRequests = error instanceof HttpErrorResponse && error.status === TOO_MANY_REQUESTS;
        this.error.set({ key: tooManyRequests ? 'error.http.429' : 'externalLogin.startFailed', provider: provider.name });
        this.starting.set(false);
      },
    });
  }
}
