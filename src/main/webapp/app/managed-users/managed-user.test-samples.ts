import dayjs from 'dayjs/esm';

import { AssignableRole, IManagedUser } from './managed-user.model';

export const aManagedUser = (user: Partial<IManagedUser> & { login: string }): IManagedUser => ({
  firstName: null,
  lastName: null,
  email: `${user.login}@example.org`,
  activated: true,
  langKey: 'en',
  createdDate: dayjs('2026-01-02T03:04:05Z'),
  roles: ['ROLE_C_3'],
  ...user,
});

/** I ruoli sotto quello di chi usa la pagina (`ROLE_C_1`, che non è nell'elenco), nell'ordine in cui li dà il backend. */
export const sampleAssignableRoles: AssignableRole[] = [
  { code: 'ROLE_C_3', name: 'Waiter', description: null, parentCode: 'ROLE_C_2', administrator: false },
  { code: 'ROLE_C_2', name: 'Head waiter', description: 'Runs the dining room', parentCode: 'ROLE_C_1', administrator: false },
];
