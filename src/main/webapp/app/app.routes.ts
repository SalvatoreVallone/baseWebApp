import { Routes } from '@angular/router';

import { MANAGE_USERS_PERMISSION } from 'app/admin/roles/role.model';
import { userRouteAccessService } from 'app/core/auth';
import { Authority } from 'app/shared/jhipster/constants';

import { errorRoute } from './layouts/error/error.route';

const routes: Routes = [
  {
    path: '',
    loadComponent: () => import('./home/home'),
    title: 'home.title',
  },
  {
    path: '',
    loadComponent: () => import('./layouts/navbar/navbar'),
    outlet: 'navbar',
  },
  {
    path: 'admin',
    data: {
      authorities: [Authority.ADMIN],
    },
    canActivate: [userRouteAccessService],
    loadChildren: () => import('./admin/admin.routes'),
  },
  {
    path: 'account',
    loadChildren: () => import('./account/account.route'),
  },
  {
    // B13: prima di `login`, che ne è un prefisso.
    path: 'login/external',
    loadComponent: () => import('./external-login/external-login-return'),
    title: 'externalLogin.return.pageTitle',
  },
  {
    path: 'login',
    loadComponent: () => import('./login/login'),
    title: 'login.title',
  },
  {
    // B9c: prima del ramo delle entità, che è riservato agli amministratori.
    path: 'managed-users',
    data: {
      permissions: [MANAGE_USERS_PERMISSION],
    },
    canActivate: [userRouteAccessService],
    loadChildren: () => import('./managed-users/managed-users.routes'),
  },
  {
    // B7: le pagine delle entità generate sono riservate agli admin, come i loro CRUD in /api.
    // canActivate e non canMatch: un canMatch su path '' verrebbe valutato per ogni URL che arriva
    // fin qui, comprese le rotte di errore (redirect a login per l'anonimo, loop su accessdenied).
    // Effetto collaterale: per abbinare le rotte figlie il router scarica il chunk delle entità prima
    // della guard, anche per un non admin (il codice del client non è un segreto: i dati restano
    // protetti dalle API).
    path: '',
    data: {
      authorities: [Authority.ADMIN],
    },
    canActivate: [userRouteAccessService],
    loadChildren: () => import('./entities/entity.routes'),
  },
  ...errorRoute,
];

export default routes;
