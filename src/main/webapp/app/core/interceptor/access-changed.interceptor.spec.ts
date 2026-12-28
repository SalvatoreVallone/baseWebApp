import { type Mock, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { AccountService } from 'app/core/auth';

import { accessChangedInterceptor } from './access-changed.interceptor';

describe('accessChangedInterceptor (B9b)', () => {
  let refreshAccess: Mock;
  let isAuthenticated: boolean;

  beforeEach(() => {
    refreshAccess = vi.fn();
    isAuthenticated = true;
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([accessChangedInterceptor])),
        provideHttpClientTesting(),
        { provide: AccountService, useValue: { refreshAccess, isAuthenticated: () => isAuthenticated } },
      ],
    });
  });

  function respond(url: string, status: number): void {
    TestBed.inject(HttpClient).get(url).subscribe({ error: vi.fn() });
    TestBed.inject(HttpTestingController).expectOne(url).flush(null, { status, statusText: 'Refused' });
  }

  it('should read the access again when the API refuses a request', () => {
    respond('api/v1/invoices', 403);

    expect(refreshAccess).toHaveBeenCalledOnce();
  });

  it.each([
    ['api/v1/invoices', 409],
    ['api/account', 403],
    ['management/health', 403],
  ])('should not do it for %s with status %i', (url, status) => {
    respond(url, status);

    expect(refreshAccess).not.toHaveBeenCalled();
  });

  it('should not do it for an anonymous visitor', () => {
    isAuthenticated = false;
    respond('api/v1/invoices', 403);

    expect(refreshAccess).not.toHaveBeenCalled();
  });
});
