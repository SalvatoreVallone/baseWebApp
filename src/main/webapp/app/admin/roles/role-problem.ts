import { HttpErrorResponse } from '@angular/common/http';

/** Un errore da mostrare con `{{ key | translate: params }}`, che tratta i nomi nei parametri come testo (B9b). */
export interface RoleProblem {
  key: string;
  params: Record<string, unknown>;
}

const TRANSLATED_STATUSES = [400, 401, 403, 404, 405, 429, 500, 503];

/** Il testo per i campi scritti a mano che l'API rifiuta: lunghezza e nome vuoto li ferma già la pagina, restano i caratteri. */
function invalidTextKey(fieldErrors: unknown): string | undefined {
  const fields = Array.isArray(fieldErrors) ? (fieldErrors as { field?: unknown }[]).map(({ field }) => field) : [];
  if (fields.includes('name')) {
    return fields.includes('description') ? 'roles.invalidCharacters.both' : 'roles.invalidCharacters.name';
  }
  return fields.includes('description') ? 'roles.invalidCharacters.description' : undefined;
}

/** Il messaggio di un errore dell'API, o uno generico se la risposta non ne ha uno proprio. */
export function toRoleProblem({ status, error }: HttpErrorResponse): RoleProblem {
  const body = error as { message?: unknown; params?: unknown; fieldErrors?: unknown } | null | undefined;
  if (typeof body?.message === 'string' && body.message.startsWith('error.')) {
    const textKey = body.message === 'error.validation' ? invalidTextKey(body.fieldErrors) : undefined;
    if (textKey) {
      return { key: textKey, params: {} };
    }
    // `params` può essere il testo di un errore di JHipster, che qui non serve.
    return { key: body.message, params: typeof body.params === 'object' ? { ...body.params } : {} };
  }
  if (status === 0) {
    return { key: 'error.server.not.reachable', params: {} };
  }
  return { key: `error.http.${TRANSLATED_STATUSES.includes(status) ? status : 500}`, params: {} };
}
