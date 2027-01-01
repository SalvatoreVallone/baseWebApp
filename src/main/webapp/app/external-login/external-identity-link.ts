import { Component, ElementRef, OnInit, effect, inject, input, output, signal, viewChild } from '@angular/core';
import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { TranslatePipe } from '@ngx-translate/core';

import { FormatMediumDatePipe } from 'app/shared/date';
import { TranslateDirective } from 'app/shared/language';

import { ExternalIdentity, ExternalLoginProvider } from './external-login.model';
import { ExternalLoginService, externalLoginErrorKey } from './external-login.service';

const BAD_REQUEST: number = HttpStatusCode.BadRequest;
const TOO_MANY_REQUESTS: number = HttpStatusCode.TooManyRequests;

function toErrorKey(error: unknown): string {
  const status = error instanceof HttpErrorResponse ? error.status : undefined;
  if (status === TOO_MANY_REQUESTS) {
    return 'error.http.429';
  }
  // Un 400 senza un testo proprio riguarda la password, l'unico dato inviato.
  return externalLoginErrorKey(error) ?? (status === BAD_REQUEST ? 'externalLogin.settings.wrongPassword' : 'externalLogin.startFailed');
}

/** Collega o scollega un provider esterno, con la password attuale (B13). */
@Component({
  selector: 'jhi-external-identity-link',
  imports: [TranslateDirective, TranslatePipe, FormatMediumDatePipe, ReactiveFormsModule, RouterLink],
  templateUrl: './external-identity-link.html',
  // Chi torna indietro dal provider può ritrovare la pagina com'era, con il pulsante ancora disabilitato.
  host: { '(window:pageshow)': 'sending.set(false)' },
})
export default class ExternalIdentityLink implements OnInit {
  readonly provider = input.required<ExternalLoginProvider>();
  readonly identity = input<ExternalIdentity>();
  /** Falso per un amministratore, che può solo scollegare. */
  readonly linkAllowed = input(false);
  /** Vero se la persona torna adesso da un collegamento riuscito. */
  readonly justLinked = input(false);
  readonly unlinked = output();

  readonly alert = signal<{ type: 'success' | 'danger'; key: string } | null>(null);
  readonly sending = signal(false);

  readonly passwordForm = new FormGroup({
    password: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
  });

  private readonly alertElement = viewChild<ElementRef<HTMLElement>>('alertElement');
  private readonly externalLoginService = inject(ExternalLoginService);

  constructor() {
    // L'esito riceve il focus: la sezione è in fondo alla pagina, e il pulsante premuto può non esserci più.
    effect(() => this.alertElement()?.nativeElement.focus());
  }

  ngOnInit(): void {
    if (this.justLinked()) {
      this.alert.set({ type: 'success', key: 'externalLogin.settings.linked' });
    }
  }

  send(): void {
    if (this.passwordForm.invalid || this.sending()) {
      return;
    }
    const { password } = this.passwordForm.getRawValue();
    // La password non resta nella pagina, qualunque sia l'esito.
    this.passwordForm.reset();
    this.alert.set(null);
    this.sending.set(true);

    if (this.identity()) {
      this.externalLoginService.unlink(this.provider().id, password).subscribe({
        next: () => {
          this.sending.set(false);
          this.alert.set({ type: 'success', key: 'externalLogin.settings.unlinked' });
          this.unlinked.emit();
        },
        error: (error: unknown) => this.fail(error),
      });
    } else {
      // Se riesce il pulsante resta disabilitato: il browser sta lasciando la pagina.
      this.externalLoginService.link(this.provider().id, password).subscribe({ error: (error: unknown) => this.fail(error) });
    }
  }

  private fail(error: unknown): void {
    this.sending.set(false);
    this.alert.set({ type: 'danger', key: toErrorKey(error) });
  }
}
