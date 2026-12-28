import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';
import { AfterViewInit, Component, ElementRef, OnInit, inject, signal, viewChild } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { TranslatePipe } from '@ngx-translate/core';

import { passwordMaxBytes } from 'app/account/password/password-max-bytes.validator';
import PasswordStrengthBar from 'app/account/password/password-strength-bar/password-strength-bar';
import { TranslateDirective } from 'app/shared/language';

import { PasswordResetFinishService } from './password-reset-finish.service';

/** B11: il backend risponde 429 quando un client supera il limite di richieste. */
const TOO_MANY_REQUESTS: number = HttpStatusCode.TooManyRequests;

@Component({
  selector: 'jhi-password-reset-finish',
  imports: [TranslateDirective, TranslatePipe, RouterLink, ReactiveFormsModule, PasswordStrengthBar],
  templateUrl: './password-reset-finish.html',
})
export default class PasswordResetFinish implements OnInit, AfterViewInit {
  readonly newPassword = viewChild<ElementRef>('newPassword');

  readonly initialized = signal(false);
  readonly doNotMatch = signal(false);
  readonly error = signal(false);
  /** B11: il backend ha respinto la richiesta per il limite di richieste (429). */
  readonly rateLimited = signal(false);
  readonly success = signal(false);
  readonly key = signal('');

  passwordForm = new FormGroup({
    newPassword: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(4), passwordMaxBytes],
    }),
    confirmPassword: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(4), passwordMaxBytes],
    }),
  });

  private readonly passwordResetFinishService = inject(PasswordResetFinishService);
  private readonly route = inject(ActivatedRoute);

  ngOnInit(): void {
    this.route.queryParams.subscribe(params => {
      if (params.key) {
        this.key.set(params.key);
      }
      this.initialized.set(true);
    });
  }

  ngAfterViewInit(): void {
    this.newPassword()?.nativeElement.focus();
  }

  finishReset(): void {
    this.doNotMatch.set(false);
    this.error.set(false);
    this.rateLimited.set(false);

    const { newPassword, confirmPassword } = this.passwordForm.getRawValue();

    if (newPassword === confirmPassword) {
      this.passwordResetFinishService.save(this.key(), newPassword).subscribe({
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
