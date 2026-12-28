import { Routes } from '@angular/router';

const routes: Routes = [
  {
    path: 'user-management',
    title: 'userManagement.home.title',
    loadChildren: () => import('./admin/user-management/user-management.routes'),
  },
  // B9b: niente rotta 'authority' (generata da JHipster): i ruoli si gestiscono in /admin/roles.
  // jhipster-needle-add-entity-route - JHipster will add entity modules routes here
];

export default routes;
