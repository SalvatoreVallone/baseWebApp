import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { SKIP_ERROR_ALERT } from 'app/core/interceptor/error-handler.interceptor';

import { INewManagedUser } from './managed-user.model';
import { ManagedUserService, toManagedUserProblem } from './managed-user.service';

describe('Managed user service (B9c)', () => {
  let service: ManagedUserService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ManagedUserService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
  });

  it('should read a page of users with their dates', () => {
    const next = vi.fn();
    service.query({ page: 1, size: 20, sort: ['login,asc'] }).subscribe(next);

    const request = http.expectOne('api/v1/managed-users?page=1&size=20&sort=login,asc');
    expect(request.request.context.get(SKIP_ERROR_ALERT)).toBe(true);
    request.flush([{ login: 'ann', createdDate: '2026-01-02T03:04:05Z' }], { headers: { 'X-Total-Count': '21' } });
    const response = next.mock.calls[0][0];
    expect(response.headers.get('X-Total-Count')).toBe('21');
    expect(response.body[0].createdDate.toISOString()).toBe('2026-01-02T03:04:05.000Z');
  });

  it('should escape the login in the address', () => {
    const user: INewManagedUser = { login: 'a', firstName: null, lastName: null, email: 'a@b.it', langKey: 'it', roles: ['ROLE_C_3'] };
    service.find('a/b?c').subscribe();
    service.replaceRoles('a/b', ['ROLE_C_3']).subscribe();
    service.deactivate('a/b').subscribe();
    service.create(user).subscribe();
    service.assignableRoles().subscribe();

    expect(http.expectOne('api/v1/managed-users/a%2Fb%3Fc').request.method).toBe('GET');
    expect(http.expectOne('api/v1/managed-users/a%2Fb/roles').request.body).toEqual({ roles: ['ROLE_C_3'] });
    expect(http.expectOne('api/v1/managed-users/a%2Fb/deactivate').request.method).toBe('POST');
    expect(http.expectOne('api/v1/managed-users').request.body).toEqual(user);
    expect(http.expectOne('api/v1/managed-users/roles/assignable').request.method).toBe('GET');
  });

  it('should explain the errors in the words of this page', () => {
    const problem = (status: number, message: string): string =>
      toManagedUserProblem(new HttpErrorResponse({ status, error: { message } })).key;

    expect(problem(404, 'error.http.404')).toBe('managedUsers.notFound');
    const fieldErrors = [{ objectName: 'managedUserCreation', field: 'lastName', message: 'must match' }];
    expect(toManagedUserProblem(new HttpErrorResponse({ status: 400, error: { message: 'error.validation', fieldErrors } })).key).toBe(
      'managedUsers.invalidCharacters',
    );
    expect(problem(403, 'error.roleNotAssignable')).toBe('error.roleNotAssignable');
  });
});
