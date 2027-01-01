import { Mock, afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { provideTranslateService } from '@ngx-translate/core';

import { Account, AccountService, StateStorageService } from 'app/core/auth';
import { authExpiredInterceptor } from 'app/core/interceptor/auth-expired.interceptor';
import { authInterceptor } from 'app/core/interceptor/auth.interceptor';
import { EventManager } from 'app/core/util';

import ExternalLoginReturn from './external-login-return';
import { ExternalLoginService } from './external-login.service';

const ACCOUNT_URL = 'api/account';
const COMPLETE_URL = 'api/v1/external-login/complete';
const LINK_URL = 'api/v1/external-identities/link/complete';

describe('ExternalLoginReturn', () => {
  let fixture: ComponentFixture<ExternalLoginReturn>;
  let httpMock: HttpTestingController;
  let storage: StateStorageService;
  let navigateByUrl: Mock;
  let broadcast: Mock;

  const ann = { login: 'ann', authorities: ['ROLE_USER'] } as Account;
  const bob = { login: 'bob', authorities: ['ROLE_USER'] } as Account;
  const page = (): HTMLElement => fixture.nativeElement as HTMLElement;
  const error = (): string | null => fixture.componentInstance.errorKey();

  /** Apre la pagina: l'account attuale si legge prima di chiedere l'esito. */
  function open(current: Account | null): void {
    fixture = TestBed.createComponent(ExternalLoginReturn);
    fixture.detectChanges();
    httpMock.expectNone(COMPLETE_URL);
    httpMock.expectOne(ACCOUNT_URL).flush(current, current ? {} : { status: 401, statusText: 'Unauthorized' });
  }

  function reject(url: string, status: number, message?: string): void {
    httpMock.expectOne(url).flush({ message }, { status, statusText: 'Rejected' });
    fixture.detectChanges();
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor, authExpiredInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    httpMock = TestBed.inject(HttpTestingController);
    storage = TestBed.inject(StateStorageService);
    navigateByUrl = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    broadcast = vi.spyOn(TestBed.inject(EventManager), 'broadcast');
  });

  afterEach(() => {
    httpMock.verify();
    expect(broadcast).not.toHaveBeenCalled();
    sessionStorage.clear();
    localStorage.clear();
  });

  describe('sign-in', () => {
    it.each([
      [false, sessionStorage, localStorage],
      [true, localStorage, sessionStorage],
    ])('should store the token with remember me %s, read the account and go home', (rememberMe, used, unused) => {
      open(null);
      httpMock.expectOne(COMPLETE_URL).flush({ outcome: 'SIGNED_IN', id_token: 'fake-token', rememberMe });

      const account = httpMock.expectOne(ACCOUNT_URL);
      expect(account.request.headers.get('Authorization')).toBe('Bearer fake-token');
      expect(navigateByUrl).not.toHaveBeenCalled();
      account.flush(ann);

      expect(Object.values(used)).toContain('"fake-token"');
      expect(Object.values(unused)).not.toContain('"fake-token"');
      expect(TestBed.inject(AccountService).account()).toEqual(ann);
      expect(navigateByUrl).toHaveBeenCalledExactlyOnceWith('/', { replaceUrl: true });
    });

    it.each([
      ['/account/password?from=mail', '/account/password?from=mail'],
      // Salvata dall'uscita forzata su questa pagina: tornarci non farebbe nulla.
      ['/login/external', '/'],
    ])('should go to the requested page %s', (requested, expected) => {
      storage.storeUrl(requested);
      open(null);
      httpMock.expectOne(COMPLETE_URL).flush({ outcome: 'SIGNED_IN', id_token: 'fake-token', rememberMe: false });
      httpMock.expectOne(ACCOUNT_URL).flush(ann);

      expect(navigateByUrl).toHaveBeenCalledExactlyOnceWith(expected, { replaceUrl: true });
      expect(storage.getUrl()).toBeNull();
    });

    it('should replace a user who was already signed in', () => {
      storage.storeAuthenticationToken('old-token', true);
      open(bob);
      httpMock.expectOne(COMPLETE_URL).flush({ outcome: 'SIGNED_IN', id_token: 'fake-token', rememberMe: false });
      httpMock.expectOne(ACCOUNT_URL).flush(ann);

      expect(storage.getAuthenticationToken()).toBe('fake-token');
      expect(TestBed.inject(AccountService).account()).toEqual(ann);
    });

    it('should not stay half signed in when the account is not available', () => {
      open(null);
      httpMock.expectOne(COMPLETE_URL).flush({ outcome: 'SIGNED_IN', id_token: 'fake-token', rememberMe: false });
      httpMock.expectOne(ACCOUNT_URL).flush(null, { status: 503, statusText: 'Unavailable' });

      expect(storage.getAuthenticationToken()).toBeNull();
      expect(error()).toBe('error.externalLoginFailed');
      expect(navigateByUrl).not.toHaveBeenCalled();
    });
  });

  describe('link', () => {
    it('should confirm with the token of the current user and go back to the settings', () => {
      storage.storeAuthenticationToken('ann-token', false);
      open(ann);
      httpMock.expectOne(COMPLETE_URL).flush({ outcome: 'LINK_PENDING', provider: 'google' });

      const confirmation = httpMock.expectOne(LINK_URL);
      expect(confirmation.request.headers.get('Authorization')).toBe('Bearer ann-token');
      confirmation.flush({ provider: 'google', linkedAt: '2027-01-01T10:00:00Z' });

      expect(navigateByUrl).toHaveBeenCalledExactlyOnceWith('/account/settings', { replaceUrl: true });
      expect(TestBed.inject(ExternalLoginService).takeLinkedProvider()).toBe('google');
      expect(storage.getAuthenticationToken()).toBe('ann-token');
    });

    it('should not confirm when nobody is signed in', () => {
      open(null);
      httpMock.expectOne(COMPLETE_URL).flush({ outcome: 'LINK_PENDING', provider: 'google' });
      fixture.detectChanges();

      httpMock.expectNone(LINK_URL);
      expect(error()).toBe('error.externalLoginExpired');
      expect(page().querySelector('[data-cy="backToLogin"]')).not.toBeNull();
    });

    it.each([
      [400, 'error.externalLoginExpired'],
      [403, 'error.externalIdentityAdministrator'],
      [409, 'error.externalIdentityInUse'],
    ])('should explain the error %s %s and lead back to the settings', (status, message) => {
      open(bob);
      httpMock.expectOne(COMPLETE_URL).flush({ outcome: 'LINK_PENDING', provider: 'google' });

      reject(LINK_URL, status, message);

      expect(error()).toBe(message);
      expect(page().querySelector('[data-cy="backToSettings"]')?.getAttribute('href')).toBe('/account/settings');
      expect(TestBed.inject(ExternalLoginService).takeLinkedProvider()).toBeNull();
      expect(navigateByUrl).not.toHaveBeenCalled();
    });
  });

  describe('errors', () => {
    it.each([
      [400, 'error.externalLoginExpired', 'error.externalLoginExpired'],
      [400, 'error.externalLoginCancelled', 'error.externalLoginCancelled'],
      [403, 'error.externalLoginNotAllowed', 'error.externalLoginNotAllowed'],
      [500, 'error.http.500', 'error.externalLoginFailed'],
      [0, undefined, 'error.externalLoginFailed'],
    ])('should explain the error %s %s in the page', (status, message, expected) => {
      storage.storeUrl('/account/password');
      open(null);
      if (status === 0) {
        httpMock.expectOne(COMPLETE_URL).error(new ProgressEvent('error'));
        fixture.detectChanges();
      } else {
        reject(COMPLETE_URL, status, message);
      }

      expect(page().querySelector('[role="alert"]')?.textContent).toBe(expected);
      expect(page().querySelector('[data-cy="backToLogin"]')?.getAttribute('href')).toBe('/login');
      expect(navigateByUrl).not.toHaveBeenCalled();
      // Chi prosegue con la password arriva ancora alla pagina richiesta.
      expect(storage.getUrl()).toBe('/account/password');
    });
  });

  it('should announce the wait', () => {
    open(null);

    expect(page().querySelector('[role="status"]')?.textContent).toBe('externalLogin.return.wait');
    httpMock.expectOne(COMPLETE_URL);
  });
});
