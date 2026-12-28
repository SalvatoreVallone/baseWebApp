import { HttpErrorResponse, HttpInterceptorFn, HttpStatusCode } from '@angular/common/http';
import { inject } from '@angular/core';

import { tap } from 'rxjs';

import { serverApiUrl } from 'app/config';
import { AccountService } from 'app/core/auth';

const FORBIDDEN: number = HttpStatusCode.Forbidden;

/**
 * B9b: i ruoli valgono dalla richiesta successiva, ma l'account nel browser è quello letto all'accesso. Un `403` dell'API
 * dice che può essere vecchio: si rilegge, così menu, rotte e pulsanti tornano allineati senza rifare l'accesso.
 */
export const accessChangedInterceptor: HttpInterceptorFn = (req, next) => {
  const accountService = inject(AccountService);

  return next(req).pipe(
    tap({
      error(err: HttpErrorResponse) {
        const isApi = req.url.startsWith(`${serverApiUrl}api/`) && req.url !== `${serverApiUrl}api/account`;
        if (err.status === FORBIDDEN && isApi && accountService.isAuthenticated()) {
          accountService.refreshAccess();
        }
      },
    }),
  );
};
