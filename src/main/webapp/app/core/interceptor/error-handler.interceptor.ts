import { HttpContextToken, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';

import { tap } from 'rxjs';

import { EventManager, EventWithContent } from 'app/core/util';

/**
 * B4d: richieste il cui errore è gestito dal chiamante senza avvisi (es. la discovery
 * dell'actuator: se fallisce, le pagine admin risultano solo non disponibili).
 */
export const SKIP_ERROR_ALERT = new HttpContextToken<boolean>(() => false);

export const errorHandlerInterceptor: HttpInterceptorFn = (req, next) => {
  const eventManager = inject(EventManager);

  return next(req).pipe(
    tap({
      error(err: HttpErrorResponse) {
        if (req.context.get(SKIP_ERROR_ALERT)) {
          return;
        }
        if (!(err.status === 401 && (err.message === '' || err.url?.includes('api/account')))) {
          eventManager.broadcast(new EventWithContent('baseWebApp.httpError', err));
        }
      },
    }),
  );
};
