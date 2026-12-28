import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';
import { AfterViewInit, Component, ElementRef, OnInit, inject, signal, viewChild } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { ProfileService } from 'app/layouts/profiles/profile.service';
import { EMAIL_ALREADY_USED_TYPE, LOGIN_ALREADY_USED_TYPE } from 'app/shared/jhipster/error.constants';
import { TranslateDirective } from 'app/shared/language';
import { passwordMaxBytes } from '../password/password-max-bytes.validator';
import PasswordStrengthBar from '../password/password-strength-bar/password-strength-bar';

import { RegisterService } from './register.service';

/** B11: il backend risponde 429 quando un client supera il limite di richieste. */
const TOO_MANY_REQUESTS: number = HttpStatusCode.TooManyRequests;

@Component({
  selector: 'jhi-register',
  imports: [TranslateDirective, TranslatePipe, RouterLink, ReactiveFormsModule, PasswordStrengthBar],
  templateUrl: './register.html',
})
export default class Register implements OnInit, AfterViewInit {
  readonly login = viewChild.required<ElementRef>('login');

  readonly doNotMatch = signal(false);
  readonly error = signal(false);
  readonly errorEmailExists = signal(false);
  readonly errorUserExists = signal(false);
  /** B11: il backend ha respinto la richiesta per il limite di richieste (429). */
  readonly rateLimited = signal(false);
  readonly success = signal(false);
  /** B10: gli account predefiniti si suggeriscono solo fuori produzione; finché il profilo non è noto vale produzione. */
  readonly inProduction = signal(true);

  registerForm = new FormGroup({
    login: new FormControl('', {
      nonNullable: true,
      validators: [
        Validators.required,
        Validators.minLength(1),
        Validators.maxLength(50),
        Validators.pattern('^[a-zA-Z0-9!$&*+=?^_`{|}~.-]+@[a-zA-Z0-9-]+(?:\\.[a-zA-Z0-9-]+)*$|^[_.@A-Za-z0-9-]+$'),
      ],
    }),
    email: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(5), Validators.maxLength(254), Validators.email],
    }),
    password: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(4), passwordMaxBytes],
    }),
    confirmPassword: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(4), passwordMaxBytes],
    }),
  });

  private readonly translateService = inject(TranslateService);
  private readonly registerService = inject(RegisterService);
  private readonly profileService = inject(ProfileService);

  ngOnInit(): void {
    this.profileService.getProfileInfo().subscribe(({ inProduction }) => this.inProduction.set(inProduction ?? true));
  }

  ngAfterViewInit(): void {
    this.login().nativeElement.focus();
  }

  register(): void {
    this.doNotMatch.set(false);
    this.error.set(false);
    this.errorEmailExists.set(false);
    this.errorUserExists.set(false);
    this.rateLimited.set(false);

    const { password, confirmPassword } = this.registerForm.getRawValue();
    if (password === confirmPassword) {
      const { login, email } = this.registerForm.getRawValue();
      this.registerService
        .save({ login, email, password, langKey: this.translateService.getCurrentLang() ?? 'en' })
        .subscribe({ next: () => this.success.set(true), error: response => this.processError(response) });
    } else {
      this.doNotMatch.set(true);
    }
  }

  private processError(response: HttpErrorResponse): void {
    if (response.status === 400 && response.error.type === LOGIN_ALREADY_USED_TYPE) {
      this.errorUserExists.set(true);
    } else if (response.status === 400 && response.error.type === EMAIL_ALREADY_USED_TYPE) {
      this.errorEmailExists.set(true);
    } else if (response.status === TOO_MANY_REQUESTS) {
      this.rateLimited.set(true);
    } else {
      this.error.set(true);
    }
  }
}
