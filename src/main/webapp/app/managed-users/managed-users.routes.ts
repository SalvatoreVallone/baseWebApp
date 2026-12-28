import { Routes } from '@angular/router';

/** Il permesso lo controlla la rotta che le carica, in `app.routes.ts`. */
const managedUsersRoutes: Routes = [
  {
    path: '',
    loadComponent: () => import('./list/managed-users'),
    title: 'userManagement.home.title',
  },
  {
    path: 'new',
    loadComponent: () => import('./update/managed-user-create'),
    title: 'managedUsers.createTitle',
  },
  {
    path: ':login/roles',
    loadComponent: () => import('./update/managed-user-roles'),
    title: 'managedUsers.rolesTitle',
  },
];

export default managedUsersRoutes;
