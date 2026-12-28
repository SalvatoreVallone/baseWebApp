import { describe, expect, it } from 'vitest';
import { HttpErrorResponse } from '@angular/common/http';

import english from '../../../i18n/en/error.json';
import italian from '../../../i18n/it/error.json';

import { toRoleProblem } from './role-problem';

describe('toRoleProblem (B9b)', () => {
  it('should keep the message and the data of the API', () => {
    const error = new HttpErrorResponse({ status: 409, error: { message: 'error.roleAssigned', params: { count: 3 } } });

    expect(toRoleProblem(error)).toEqual({ key: 'error.roleAssigned', params: { count: 3 } });
  });

  it.each([
    [0, null, 'error.server.not.reachable'],
    [403, null, 'error.http.403'],
    [418, null, 'error.http.500'],
    [502, '<html>Bad gateway</html>', 'error.http.500'],
    [400, { message: 'error.validation', params: 'role' }, 'error.validation'],
  ])('should fall back to a generic message on status %i', (status, body, key) => {
    expect(toRoleProblem(new HttpErrorResponse({ status, error: body }))).toEqual({ key, params: {} });
  });

  // Le chiavi arrivano dal backend (docs/convenzioni-api.md §2): il controllo i18n non le vede nel codice.
  it.each([
    ['it', italian],
    ['en', english],
  ])('should have a text for every message of the roles API in %s', (_language, texts) => {
    const error: Record<string, unknown> = texts.error;

    for (const key of [
      'roleNotFound',
      'roleSystem',
      'roleNameExists',
      'roleCascadeNotConfirmed',
      'roleHasChildren',
      'roleAssigned',
      'roleAdministratorNotConfirmed',
      'roleParentNotFound',
      'roleCycle',
      'rolePermissionUnknown',
      'rolePermissionNotInParent',
      'lastAdmin',
      'concurrencyFailure',
    ]) {
      expect(error[key], key).toEqual(expect.any(String));
    }
    expect(error.roleHasChildren).toContain('{{ roles }}');
    expect(error.roleCascadeNotConfirmed).toContain('{{ roles }}');
    expect(error.roleAssigned).toContain('{{ count }}');
    expect(error.rolePermissionUnknown).toContain('{{ permissions }}');
    expect(error.rolePermissionNotInParent).toContain('{{ permissions }}');
  });
});
