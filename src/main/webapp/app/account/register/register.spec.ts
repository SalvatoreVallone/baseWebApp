import { beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed, inject } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';

import { TranslateService, provideTranslateService } from '@ngx-translate/core';
import { NEVER, Observable, of, throwError } from 'rxjs';

import { ProfileInfo } from 'app/layouts/profiles/profile-info.model';
import { ProfileService } from 'app/layouts/profiles/profile.service';
import { EMAIL_ALREADY_USED_TYPE, LOGIN_ALREADY_USED_TYPE } from 'app/shared/jhipster/error.constants';

import Register from './register';
import { RegisterService } from './register.service';

describe('Register', () => {
  let fixture: ComponentFixture<Register>;
  let comp: Register;

  const getProfileInfo = vi.fn<() => Observable<ProfileInfo>>();

  beforeEach(() => {
    getProfileInfo.mockReturnValue(NEVER);
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        { provide: ProfileService, useValue: { getProfileInfo } },
        {
          provide: ActivatedRoute,
          useValue: {},
        },
      ],
    });
  });

  beforeEach(() => {
    fixture = TestBed.createComponent(Register);
    comp = fixture.componentInstance;
  });

  it('should ensure the two passwords entered match', () => {
    comp.registerForm.patchValue({
      password: 'password',
      confirmPassword: 'non-matching',
    });

    comp.register();

    expect(comp.doNotMatch()).toBe(true);
  });

  it('should update success to true after creating an account', inject(
    [RegisterService, TranslateService],
    (service: RegisterService, mockTranslateService: TranslateService) => {
      vi.spyOn(service, 'save').mockReturnValue(of({}));
      vi.spyOn(mockTranslateService, 'getCurrentLang').mockReturnValue('en');
      comp.registerForm.patchValue({
        password: 'password',
        confirmPassword: 'password',
      });

      comp.register();

      expect(service.save).toHaveBeenCalledWith({
        email: '',
        password: 'password',
        login: '',
        langKey: 'en',
      });
      expect(comp.success()).toBe(true);
      expect(comp.errorUserExists()).toBe(false);
      expect(comp.errorEmailExists()).toBe(false);
      expect(comp.error()).toBe(false);
    },
  ));

  it('should notify of user existence upon 400/login already in use', inject([RegisterService], (service: RegisterService) => {
    const err = { status: 400, error: { type: LOGIN_ALREADY_USED_TYPE } };
    vi.spyOn(service, 'save').mockReturnValue(throwError(() => err));
    comp.registerForm.patchValue({
      password: 'password',
      confirmPassword: 'password',
    });

    comp.register();

    expect(comp.errorUserExists()).toBe(true);
    expect(comp.errorEmailExists()).toBe(false);
    expect(comp.error()).toBe(false);
  }));

  it('should notify of email existence upon 400/email address already in use', inject([RegisterService], (service: RegisterService) => {
    const err = { status: 400, error: { type: EMAIL_ALREADY_USED_TYPE } };
    vi.spyOn(service, 'save').mockReturnValue(throwError(() => err));
    comp.registerForm.patchValue({
      password: 'password',
      confirmPassword: 'password',
    });

    comp.register();

    expect(comp.errorEmailExists()).toBe(true);
    expect(comp.errorUserExists()).toBe(false);
    expect(comp.error()).toBe(false);
  }));

  it('should notify of generic error', inject([RegisterService], (service: RegisterService) => {
    const err = { status: 503 };
    vi.spyOn(service, 'save').mockReturnValue(throwError(() => err));
    comp.registerForm.patchValue({
      password: 'password',
      confirmPassword: 'password',
    });

    comp.register();

    expect(comp.errorUserExists()).toBe(false);
    expect(comp.errorEmailExists()).toBe(false);
    expect(comp.error()).toBe(true);
    expect(comp.rateLimited()).toBe(false);
  }));

  it('should notify of the rate limit instead of the generic error, until the next attempt', () => {
    const save = vi.spyOn(TestBed.inject(RegisterService), 'save');
    save.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 429 })));

    comp.register();
    fixture.detectChanges();

    expect(comp.rateLimited()).toBe(true);
    expect(comp.error()).toBe(false);
    expect(fixture.nativeElement.querySelector('[data-cy="rateLimited"]')).not.toBeNull();

    save.mockReturnValueOnce(of({}));
    comp.register();

    expect(comp.rateLimited()).toBe(false);
  });

  it.each(['password', 'confirmPassword'] as const)('should limit %s to 72 bytes', field => {
    const control = comp.registerForm.controls[field];

    control.setValue('a'.repeat(72));
    expect(control.valid).toBe(true);
    control.setValue('è'.repeat(40));
    expect(control.hasError('maxlength')).toBe(true);
  });

  describe('default accounts hint (B10)', () => {
    const hint = '[jhiTranslate="global.messages.info.authenticated.suffix"]';
    const signIn = '[data-cy="signIn"]';

    const render = (profileInfo: Observable<ProfileInfo>): HTMLElement => {
      getProfileInfo.mockReturnValue(profileInfo);
      fixture.detectChanges();
      return fixture.nativeElement as HTMLElement;
    };

    it.each([
      ['in production', of({ activeProfiles: ['prod'], inProduction: true })],
      ['before the profile is known', NEVER],
      ['when the server does not tell the profile', of({})],
    ])('should show only the sign in link %s', (_, profileInfo) => {
      const page = render(profileInfo);

      expect(page.querySelector(hint)).toBeNull();
      expect(page.querySelector(signIn)).not.toBeNull();
    });

    it('should show the default accounts outside production', () => {
      const page = render(of({ activeProfiles: ['dev'], inProduction: false }));

      expect(page.querySelector(hint)).not.toBeNull();
      expect(page.querySelector(signIn)).toBeNull();
    });
  });
});
