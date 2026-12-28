import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { SKIP_ERROR_ALERT } from 'app/core/interceptor/error-handler.interceptor';

import { IRoleChange } from './role.model';
import { RoleService } from './role.service';
import { sampleRoles } from './role.test-samples';

describe('RoleService (B9b)', () => {
  let service: RoleService;
  let httpMock: HttpTestingController;
  const change: IRoleChange = {
    name: 'Clerk',
    description: null,
    parentCode: 'ROLE_ADMIN',
    permissions: [],
    confirmAdministrator: false,
    confirmCascade: false,
  };

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    service = TestBed.inject(RoleService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('should read roles and permissions, leaving the errors to the caller', () => {
    const next = vi.fn();
    service.query().subscribe(next);
    service.permissions().subscribe(next);

    const { request } = httpMock.expectOne({ method: 'GET', url: 'api/v1/roles' });
    expect(request.context.get(SKIP_ERROR_ALERT)).toBe(true);
    httpMock.expectOne({ method: 'GET', url: 'api/v1/permissions' }).flush([]);

    expect(next).toHaveBeenCalledWith([]);
  });

  it('should read the codes of the authorities', () => {
    const next = vi.fn();
    service.assignableCodes().subscribe(next);

    httpMock.expectOne({ method: 'GET', url: 'api/authorities' }).flush([{ name: 'ROLE_ADMIN' }, { name: 'ROLE_OLD' }]);

    expect(next).toHaveBeenCalledWith(['ROLE_ADMIN', 'ROLE_OLD']);
  });

  it('should create and update a role', () => {
    service.create(change).subscribe();
    service.update('ROLE_C_1', { ...change, version: 7 }).subscribe();

    expect(httpMock.expectOne({ method: 'POST', url: 'api/v1/roles' }).request.body).toEqual(change);
    const update = httpMock.expectOne({ method: 'PUT', url: 'api/v1/roles/ROLE_C_1' });
    expect(update.request.body.version).toBe(7);
    update.flush(sampleRoles[3]);
  });

  it.each([true, false])('should say on deletion if the role can be removed from its users (%s)', removeFromUsers => {
    service.delete('ROLE_C_1', removeFromUsers).subscribe();

    httpMock.expectOne({ method: 'DELETE', url: `api/v1/roles/ROLE_C_1?removeFromUsers=${removeFromUsers}` }).flush(null);
  });
});
