import { type Mock, beforeEach, describe, expect, it, vi } from 'vitest';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { provideTranslateService } from '@ngx-translate/core';
import { Observable, of } from 'rxjs';

import { Account } from './account.model';
import { AccountService } from './account.service';
import { userRouteAccessService } from './user-route-access.service';

describe('userRouteAccessService with permissions (B9b)', () => {
  let navigate: Mock;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideTranslateService(), provideHttpClientTesting(), provideRouter([])] });
    navigate = vi.fn();
    vi.spyOn(TestBed.inject(Router), 'navigate').mockImplementation(navigate);
    vi.spyOn(console, 'error').mockReturnValue();
  });

  function canOpen(account: Partial<Account>, data: Record<string, string[]>): boolean {
    const accountService = TestBed.inject(AccountService);
    accountService.authenticate(account as Account);
    vi.spyOn(accountService, 'identity').mockReturnValue(of(account as Account));
    const answer = vi.fn();
    const result = TestBed.runInInjectionContext(() => userRouteAccessService({ data } as any, { url: '/invoices' } as any));
    (result as Observable<boolean>).subscribe(answer);
    return answer.mock.calls[0][0] as boolean;
  }

  it('should open a route to who has one of its permissions', () => {
    expect(canOpen({ authorities: [], permissions: ['invoices.read'] }, { permissions: ['invoices.write', 'invoices.read'] })).toBe(true);
  });

  it('should send who does not have them to the access denied page', () => {
    expect(canOpen({ authorities: ['ROLE_USER'], permissions: ['menus.edit'] }, { permissions: ['invoices.read'] })).toBe(false);
    expect(navigate).toHaveBeenCalledWith(['accessdenied']);
  });

  it('should need both when a route has authorities and permissions', () => {
    const data = { authorities: ['ROLE_ADMIN'], permissions: ['invoices.read'] };

    expect(canOpen({ authorities: ['ROLE_USER'], permissions: ['invoices.read'] }, data)).toBe(false);
    expect(canOpen({ authorities: ['ROLE_ADMIN'], permissions: [] }, data)).toBe(false);
    expect(canOpen({ authorities: ['ROLE_ADMIN'], permissions: ['invoices.read'] }, data)).toBe(true);
  });
});
