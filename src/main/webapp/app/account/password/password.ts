import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';

import { TranslatePipe } from '@ngx-translate/core';

import { AccountService } from 'app/core/auth';
import { TranslateDirective } from 'app/shared/language';

import { passwordMaxBytes } from './password-max-bytes.validator';
import PasswordStrengthBar from './password-strength-bar/password-strength-bar';
import { PasswordService } from './password.service';

/** B11: il backend risponde 429 quando un client supera il limite di richieste. */
const TOO_MANY_REQUESTS: number = HttpStatusCode.TooManyRequests;

@Component({
  selector: 'jhi-password',
  imports: [TranslateDirective, TranslatePipe, ReactiveFormsModule, PasswordStrengthBar],
  templateUrl: './password.html',
})
export default class Password {
  readonly doNotMatch = signal(false);
  readonly error = signal(false);
  /** B11: il backend ha respinto la richiesta per il limite di richieste (429). */
  readonly rateLimited = signal(false);
  readonly success = signal(false);
  readonly account = inject(AccountService).account;
  passwordForm = new FormGroup({
    currentPassword: new FormControl('', { nonNullable: true, validators: Validators.required }),
    newPassword: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(4), passwordMaxBytes],
    }),
    confirmPassword: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(4), passwordMaxBytes],
    }),
  });

  private readonly passwordService = inject(PasswordService);

  changePassword(): void {
    this.error.set(false);
    this.rateLimited.set(false);
    this.success.set(false);
    this.doNotMatch.set(false);

    const { newPassword, confirmPassword, currentPassword } = this.passwordForm.getRawValue();
    if (newPassword === confirmPassword) {
      this.passwordService.save(newPassword, currentPassword).subscribe({
        next: () => this.success.set(true),
        error: (response: HttpErrorResponse) => {
          const tooManyRequests = response.status === TOO_MANY_REQUESTS;
          this.rateLimited.set(tooManyRequests);
          this.error.set(!tooManyRequests);
        },
      });
    } else {
      this.doNotMatch.set(true);
    }
  }
}
