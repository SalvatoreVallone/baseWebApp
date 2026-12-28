import { HttpErrorResponse } from '@angular/common/http';

/** Un errore da mostrare con `{{ key | translate: params }}`, che tratta i nomi nei parametri come testo (B9b). */
export interface RoleProblem {
  key: string;
  params: Record<string, unknown>;
}

const TRANSLATED_STATUSES = [400, 401, 403, 404, 405, 429, 500, 503];

/** Il messaggio di un errore dell'API, o uno generico se la risposta non ne ha uno proprio. */
export function toRoleProblem({ status, error }: HttpErrorResponse): RoleProblem {
  const body = error as { message?: unknown; params?: unknown } | null | undefined;
  if (typeof body?.message === 'string' && body.message.startsWith('error.')) {
    // `params` può essere il testo di un errore di JHipster, che qui non serve.
    return { key: body.message, params: typeof body.params === 'object' ? { ...body.params } : {} };
  }
  if (status === 0) {
    return { key: 'error.server.not.reachable', params: {} };
  }
  return { key: `error.http.${TRANSLATED_STATUSES.includes(status) ? status : 500}`, params: {} };
}
