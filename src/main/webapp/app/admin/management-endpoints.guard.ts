import { inject } from '@angular/core';
import { CanActivateFn, Router, UrlTree } from '@angular/router';

import { Observable, catchError, combineLatest, map, of, switchMap } from 'rxjs';

import { AccountService } from 'app/core/auth';
import { ProfileService } from 'app/layouts/profiles/profile.service';

import { AdminPage, ManagementEndpointsService, isAdminPageAvailable } from './management-endpoints.service';

/**
 * Guard delle pagine admin che dipendono dall'actuator (B4d, R4): se gli endpoint della pagina non
 * sono esposti, reindirizza a `/404` senza chiamarli. Per `docs` serve anche il profilo `api-docs`.
 */
export const managementEndpointsGuard =
  (page: AdminPage): CanActivateFn =>
  (): Observable<boolean | UrlTree> => {
    const endpointsService = inject(ManagementEndpointsService);
    const profileService = inject(ProfileService);
    const router = inject(Router);
    // identity() assicura che l'account sia caricato anche se la rotta è aperta digitando l'URL.
    const endpoints$ = inject(AccountService)
      .identity()
      .pipe(switchMap(() => endpointsService.exposedEndpoints()));
    const openApi$ =
      page === 'docs'
        ? profileService.getProfileInfo().pipe(
            map(info => info.openAPIEnabled ?? false),
            catchError(() => of(false)),
          )
        : of(true);
    return combineLatest([endpoints$, openApi$]).pipe(
      map(([endpoints, openApi]) => (openApi && isAdminPageAvailable(page, endpoints)) || router.parseUrl('/404')),
    );
  };
