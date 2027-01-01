import { Mock, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { provideTranslateService } from '@ngx-translate/core';
import dayjs from 'dayjs/esm';
import { NEVER, of, throwError } from 'rxjs';

import ExternalIdentities from './external-identities';
import { EXTERNAL_LOGIN_PROVIDERS, ExternalIdentity } from './external-login.model';
import { ExternalLoginService } from './external-login.service';

describe('ExternalIdentities', () => {
  let fixture: ComponentFixture<ExternalIdentities>;
  let service: Record<'providers' | 'identities' | 'takeLinkedProvider' | 'link' | 'unlink', Mock>;

  const linked: ExternalIdentity = { provider: 'google', linkedAt: dayjs('2027-01-01T10:00:00Z') };
  const page = (): HTMLElement => fixture.nativeElement as HTMLElement;
  const find = (name: string): HTMLElement | null => page().querySelector(`[data-cy="${name}"]`);
  const input = (): HTMLInputElement | null => page().querySelector('input');
  const button = (): HTMLButtonElement | null => page().querySelector('button');

  function open(identities: ExternalIdentity[], linkAllowed = true): void {
    service.identities.mockReturnValue(of({ linkAllowed, identities }));
    fixture = TestBed.createComponent(ExternalIdentities);
    fixture.detectChanges();
  }

  function send(password: string): void {
    input()!.value = password;
    input()!.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    button()!.click();
    fixture.detectChanges();
  }

  const password = (): string | undefined => input()?.value;

  beforeEach(() => {
    service = {
      providers: vi.fn(() => of(EXTERNAL_LOGIN_PROVIDERS)),
      identities: vi.fn(),
      takeLinkedProvider: vi.fn(() => null),
      link: vi.fn(() => NEVER),
      unlink: vi.fn(() => of(null)),
    };
    TestBed.configureTestingModule({
      providers: [provideTranslateService(), provideRouter([]), { provide: ExternalLoginService, useValue: service }],
    });
  });

  it('should show nothing, and ask for nothing, without active providers', () => {
    service.providers.mockReturnValue(of([]));
    open([]);

    expect(find('externalIdentity-google')).toBeNull();
    expect(service.identities).not.toHaveBeenCalled();
  });

  it('should show nothing when the linked accounts are not available', () => {
    service.identities.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    fixture = TestBed.createComponent(ExternalIdentities);
    fixture.detectChanges();

    expect(find('externalIdentity-google')).toBeNull();
  });

  it('should send the password once to link, without keeping it', () => {
    open([]);
    expect(input()?.autocomplete).toBe('current-password');
    expect(button()?.disabled).toBe(true);

    send('fake-password');

    expect(service.link).toHaveBeenCalledExactlyOnceWith('google', 'fake-password');
    expect(password()).toBe('');
    // Anche con un'altra password: la prima richiesta è ancora in corso.
    send('fake-password');
    expect(service.link).toHaveBeenCalledOnce();
  });

  it('should lead whoever has no password to set one', () => {
    open([]);

    expect(find('externalIdentitySetPassword')?.getAttribute('href')).toBe('/account/reset/request');
  });

  it('should show when the account was linked and unlink it', () => {
    open([linked]);
    expect(find('externalIdentityLinked')?.textContent).toBe('externalLogin.settings.linkedSince');

    send('fake-password');

    expect(service.unlink).toHaveBeenCalledExactlyOnceWith('google', 'fake-password');
    expect(find('externalIdentityAlert')?.textContent).toBe('externalLogin.settings.unlinked');
    expect(find('externalIdentityLinked')).toBeNull();
    expect(button()?.textContent.trim()).toBe('externalLogin.settings.link');
    expect(password()).toBe('');
  });

  it('should announce a link that has just been completed', () => {
    service.takeLinkedProvider.mockReturnValue('google');
    open([linked]);

    expect(find('externalIdentityAlert')?.textContent).toBe('externalLogin.settings.linked');
  });

  it.each([
    [400, 'https://www.jhipster.tech/problem/invalid-password', 'externalLogin.settings.wrongPassword'],
    [429, 'error.http.429', 'error.http.429'],
    [409, 'error.externalIdentityAlreadyLinked', 'error.externalIdentityAlreadyLinked'],
    [403, 'error.externalIdentityAdministrator', 'error.externalIdentityAdministrator'],
    [404, 'error.http.404', 'externalLogin.startFailed'],
  ])('should explain the error %s %s, without keeping the password', (status, message, expected) => {
    const failure = throwError(() => new HttpErrorResponse({ status, error: { message } }));
    service.link.mockReturnValue(failure);
    service.unlink.mockReturnValue(failure);

    for (const identities of [[], [linked]]) {
      open(identities);
      send('wrong-password');

      expect(find('externalIdentityAlert')?.textContent).toBe(expected);
      expect(password()).toBe('');
      expect(find('externalIdentityLinked') !== null).toBe(identities.length > 0);
    }
  });

  it('should tell administrators that they can use only the password', () => {
    open([], false);

    expect(find('externalIdentityAdministrator')).not.toBeNull();
    expect(button()).toBeNull();
  });

  it('should let administrators unlink an account linked before', () => {
    open([linked], false);

    expect(find('externalIdentityAdministrator')).not.toBeNull();
    expect(button()?.textContent.trim()).toBe('externalLogin.settings.unlink');

    send('fake-password');

    expect(find('externalIdentityAlert')?.textContent).toBe('externalLogin.settings.unlinked');
    expect(button()).toBeNull();
  });
});
