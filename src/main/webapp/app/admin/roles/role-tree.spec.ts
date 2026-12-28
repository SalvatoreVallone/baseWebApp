import { describe, expect, it } from 'vitest';

import { buildRoleBranches, buildRoleTree, flattenRoleTree, possibleParents } from './role-tree';
import { aRole, sampleRoles } from './role.test-samples';

describe('role tree (B9b)', () => {
  const levels = (levelsOf: { role: { code: string }; depth: number }[]): [string, number][] =>
    levelsOf.map(({ role, depth }) => [role.code, depth]);

  it('should put each role below its parent and leave ROLE_USER out', () => {
    expect(levels(flattenRoleTree(buildRoleTree(sampleRoles)))).toEqual([
      ['ROLE_ADMIN', 0],
      ['ROLE_C_1', 1],
      ['ROLE_C_2', 2],
    ]);
  });

  it('should put ROLE_ADMIN before the other administrator roles', () => {
    const roles = [aRole({ code: 'ROLE_C_9', administrator: true }), ...sampleRoles];

    expect(buildRoleTree(roles).map(({ role }) => role.code)).toEqual(['ROLE_ADMIN', 'ROLE_C_9']);
  });

  it('should not offer a role, or one below it, as its own parent', () => {
    expect(levels(possibleParents(sampleRoles, 'ROLE_C_1'))).toEqual([['ROLE_ADMIN', 0]]);
    expect(possibleParents(sampleRoles)).toHaveLength(3);
  });

  it('should start from the roles whose parent is not in the list (B9c)', () => {
    const roles = sampleRoles.filter(({ code }) => code !== 'ROLE_ADMIN');

    expect(levels(flattenRoleTree(buildRoleBranches(roles)))).toEqual([
      ['ROLE_USER', 0],
      ['ROLE_C_1', 0],
      ['ROLE_C_2', 1],
    ]);
  });
});
