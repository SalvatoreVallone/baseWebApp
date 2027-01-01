import { Mock, afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpErrorResponse } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { SKIP_ERROR_ALERT } from 'app/core/interceptor/error-handler.interceptor';

import { EXTERNAL_LOGIN_PROVIDERS } from './external-login.model';
import { ExternalLoginService, LEAVE_APP, externalLoginErrorKey } from './external-login.service';

const GOOGLE_URL = 'https://accounts.google.com/o/oauth2/v2/auth?state=fake';

describe('ExternalLoginService', () => {
  let service: ExternalLoginService;
  let httpMock: HttpTestingController;
  let leaveApp: Mock;

  /** La richiesta attesa, di cui nessun errore finisce negli avvisi globali. */
  function expectRequest(method: string, url: string): TestRequest {
    const request = httpMock.expectOne({ method, url });
    expect(request.request.context.get(SKIP_ERROR_ALERT)).toBe(true);
    return request;
  }

  beforeEach(() => {
    leaveApp = vi.fn();
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting(), { provide: LEAVE_APP, useValue: leaveApp }] });
    service = TestBed.inject(ExternalLoginService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it.each([
    [[], []],
    [[{ id: 'google' }], EXTERNAL_LOGIN_PROVIDERS],
    [[{ id: 'unknown' }], []],
  ])('should turn the active providers %j into the ones to show', (active, expected) => {
    const next = vi.fn();
    service.providers().subscribe(next);

    expectRequest('GET', 'api/v1/external-login/providers').flush(active);

    expect(next).toHaveBeenCalledExactlyOnceWith(expected);
  });

  it('should have no providers when the list is not available', () => {
    const next = vi.fn();
    service.providers().subscribe(next);

    expectRequest('GET', 'api/v1/external-login/providers').flush(null, { status: 503, statusText: 'Unavailable' });

    expect(next).toHaveBeenCalledExactlyOnceWith([]);
  });

  it('should start a sign-in and go to the provider', () => {
    service.signIn('google', true, 'it').subscribe();

    const request = expectRequest('POST', 'api/v1/external-login/google/start');
    request.flush({ authorizationUrl: GOOGLE_URL });

    expect(request.request.body).toEqual({ rememberMe: true, langKey: 'it' });
    expect(leaveApp).toHaveBeenCalledExactlyOnceWith(GOOGLE_URL);
  });

  it.each(['http://accounts.google.com/', 'javascript:alert(1)', 'data:text/html,x', '/login', '//accounts.google.com', '', undefined])(
    'should not go to %s',
    authorizationUrl => {
      const error = vi.fn();
      service.signIn('google', false, 'en').subscribe({ error });
      service.link('google', 'fake-password').subscribe({ error });

      expectRequest('POST', 'api/v1/external-login/google/start').flush({ authorizationUrl });
      expectRequest('POST', 'api/v1/external-identities/google/link').flush({ authorizationUrl });

      expect(leaveApp).not.toHaveBeenCalled();
      expect(error).toHaveBeenCalledTimes(2);
    },
  );

  it('should ask for the outcome with a JSON body', () => {
    const completion = { outcome: 'SIGNED_IN', id_token: 'fake-token', rememberMe: false };
    const next = vi.fn();
    service.complete().subscribe(next);

    const request = expectRequest('POST', 'api/v1/external-login/complete');
    request.flush(completion);

    expect(request.request.body).toEqual({});
    expect(next).toHaveBeenCalledExactlyOnceWith(completion);
  });

  it('should read the linked accounts', () => {
    const next = vi.fn();
    service.identities().subscribe(next);

    expectRequest('GET', 'api/v1/external-identities').flush({
      linkAllowed: true,
      identities: [{ provider: 'google', linkedAt: '2027-01-01T10:00:00Z' }],
    });

    const { linkAllowed, identities } = next.mock.calls[0][0];
    expect(linkAllowed).toBe(true);
    expect(identities[0].linkedAt.toISOString()).toBe('2027-01-01T10:00:00.000Z');
  });

  it('should start a link with the password in the body', () => {
    service.link('google', 'fake-password').subscribe();

    const request = expectRequest('POST', 'api/v1/external-identities/google/link');
    request.flush({ authorizationUrl: GOOGLE_URL });

    expect(request.request.body).toEqual({ password: 'fake-password' });
    expect(leaveApp).toHaveBeenCalledExactlyOnceWith(GOOGLE_URL);
  });

  it('should announce a completed link only once', () => {
    service.completeLink().subscribe();

    const request = expectRequest('POST', 'api/v1/external-identities/link/complete');
    request.flush({ provider: 'google', linkedAt: '2027-01-01T10:00:00Z' });

    expect(request.request.body).toEqual({});
    expect(service.takeLinkedProvider()).toBe('google');
    expect(service.takeLinkedProvider()).toBeNull();
  });

  it('should unlink with the password in the body', () => {
    service.unlink('google', 'fake-password').subscribe();

    const request = expectRequest('POST', 'api/v1/external-identities/google/unlink');
    request.flush(null, { status: 204, statusText: 'No Content' });

    expect(request.request.body).toEqual({ password: 'fake-password' });
  });

  it.each([
    [new HttpErrorResponse({ status: 400, error: { message: 'error.externalLoginExpired' } }), 'error.externalLoginExpired'],
    [new HttpErrorResponse({ status: 500, error: { message: 'error.http.500' } }), undefined],
    [new HttpErrorResponse({ status: 0 }), undefined],
    [new Error('error.externalLoginExpired'), undefined],
  ])('should use only the expected messages', (error, expected) => {
    expect(externalLoginErrorKey(error)).toBe(expected);
  });
});
