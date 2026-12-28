import { IPermission, IRole } from './role.model';

export const aPermission = (code: string): IPermission => ({
  code,
  area: code.split('.')[0],
  areaKey: `permissionArea.${code.split('.')[0]}`,
  labelKey: `permission.${code}.label`,
  descriptionKey: `permission.${code}.description`,
});

export const aRole = (role: Partial<IRole> & { code: string }): IRole => ({
  name: role.code,
  description: null,
  parentCode: null,
  system: false,
  administrator: false,
  permissions: [],
  unknownPermissions: [],
  userCount: 0,
  version: 0,
  ...role,
});

export const sampleCatalog = ['invoices.read', 'invoices.write', 'menus.edit'].map(aPermission);

/** Admin → Manager → Clerk, più `ROLE_USER` fuori dall'albero, nell'ordine in cui li dà il backend. */
export const sampleRoles: IRole[] = [
  aRole({
    code: 'ROLE_ADMIN',
    name: 'Administrator',
    system: true,
    administrator: true,
    permissions: ['invoices.read', 'invoices.write', 'menus.edit'],
  }),
  aRole({ code: 'ROLE_USER', name: 'User', system: true, userCount: 4 }),
  aRole({ code: 'ROLE_C_2', name: 'Clerk', parentCode: 'ROLE_C_1', permissions: ['invoices.read'], userCount: 3 }),
  aRole({ code: 'ROLE_C_1', name: 'Manager', parentCode: 'ROLE_ADMIN', permissions: ['invoices.read', 'invoices.write'], version: 7 }),
];
