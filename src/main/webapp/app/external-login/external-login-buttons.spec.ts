import { Mock, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { TranslateService, provideTranslateService } from '@ngx-translate/core';
import { NEVER, of, throwError } from 'rxjs';

import ExternalLoginButtons from './external-login-buttons';
import { EXTERNAL_LOGIN_PROVIDERS } from './external-login.model';
import { ExternalLoginService } from './external-login.service';

describe('ExternalLoginButtons', () => {
  let fixture: ComponentFixture<ExternalLoginButtons>;
  let service: { providers: Mock; signIn: Mock };

  const page = (): HTMLElement => fixture.nativeElement as HTMLElement;
  const button = (): HTMLButtonElement | null => page().querySelector('button');
  const error = (): Element | null => page().querySelector('[role="alert"]');

  function open(): void {
    fixture = TestBed.createComponent(ExternalLoginButtons);
    fixture.detectChanges();
  }

  beforeEach(() => {
    service = { providers: vi.fn(() => of(EXTERNAL_LOGIN_PROVIDERS)), signIn: vi.fn(() => NEVER) };
    TestBed.configureTestingModule({
      providers: [provideTranslateService(), { provide: ExternalLoginService, useValue: service }],
    });
    const translateService = TestBed.inject(TranslateService);
    translateService.setTranslation('it', {
      externalLogin: { button: { google: 'Accedi con Google' }, startFailed: '{{ provider }} non disponibile' },
      'error.http.429': 'Troppe richieste',
    });
    translateService.use('it');
  });

  it('should show nothing without active providers', () => {
    service.providers.mockReturnValue(of([]));

    open();

    expect(page().children).toHaveLength(0);
  });

  it('should show a button with an accessible name and a local, decorative logo', () => {
    open();

    expect(button()?.textContent.trim()).toBe('Accedi con Google');
    expect(button()?.type).toBe('button');
    expect(page().querySelector('img')?.getAttribute('src')).toBe('content/images/google-g.png');
    expect(page().querySelector('img')?.getAttribute('alt')).toBe('');
  });

  it.each([true, false])('should start once, with remember me %s and the language of the page', rememberMe => {
    open();
    fixture.componentRef.setInput('rememberMe', rememberMe);

    button()?.click();
    fixture.componentInstance.start(EXTERNAL_LOGIN_PROVIDERS[0]);
    fixture.detectChanges();

    expect(service.signIn).toHaveBeenCalledExactlyOnceWith('google', rememberMe, 'it');
    expect(button()?.disabled).toBe(true);
  });

  it('should be usable again when the person comes back from the provider', () => {
    open();
    button()?.click();

    window.dispatchEvent(new Event('pageshow'));
    fixture.detectChanges();

    expect(button()?.disabled).toBe(false);
  });

  it.each([
    [429, 'Troppe richieste'],
    [404, 'Google non disponibile'],
    [0, 'Google non disponibile'],
  ])('should explain the error %s and let the person try again', (status, expected) => {
    service.signIn.mockReturnValue(throwError(() => new HttpErrorResponse({ status })));
    open();

    button()?.click();
    fixture.detectChanges();

    expect(error()?.textContent).toBe(expected);
    expect(document.activeElement).toBe(error());
    expect(button()?.disabled).toBe(false);
  });
});
