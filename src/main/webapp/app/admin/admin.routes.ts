import { Routes } from '@angular/router';

import { managementEndpointsGuard } from './management-endpoints.guard';
/* jhipster-needle-add-admin-module-import - JHipster will add admin modules imports here */

// B4d: le pagine che dipendono da endpoint dell'actuator hanno un guard che, se non sono esposti
// nel deploy, porta a /404 (stessa regola del menu Amministrazione). Health è sempre esposto.
const routes: Routes = [
  {
    path: 'docs',
    loadComponent: () => import('./docs/docs'),
    title: 'global.menu.admin.apidocs',
    canActivate: [managementEndpointsGuard('docs')],
  },
  {
    path: 'configuration',
    loadComponent: () => import('./configuration/configuration'),
    title: 'configuration.title',
    canActivate: [managementEndpointsGuard('configuration')],
  },
  {
    path: 'health',
    loadComponent: () => import('./health/health'),
    title: 'health.title',
  },
  {
    path: 'logs',
    loadComponent: () => import('./logs/logs'),
    title: 'logs.title',
    canActivate: [managementEndpointsGuard('logs')],
  },
  {
    path: 'metrics',
    loadComponent: () => import('./metrics/metrics'),
    title: 'metrics.title',
    canActivate: [managementEndpointsGuard('metrics')],
  },
  // jhipster-needle-add-admin-route - JHipster will add admin routes here
];

export default routes;
