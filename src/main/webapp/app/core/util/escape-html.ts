const ENTITIES: Record<string, string> = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };

/**
 * Prepara i parametri di una traduzione mostrata come HTML (gli avvisi di `AlertService`): i nomi scritti da un utente
 * restano testo (B9b). Con `{{ }}` e la pipe `translate` non serve, perché Angular fa già l'escape.
 */
export function escapeHtmlParams(params: Record<string, unknown> | undefined): Record<string, unknown> | undefined {
  return params && Object.fromEntries(Object.entries(params).map(([name, value]) => [name, escapeValue(value)]));
}

function escapeValue(value: unknown): unknown {
  if (Array.isArray(value)) {
    return value.map(escapeValue);
  }
  return typeof value === 'string' ? value.replaceAll(/[&<>"']/g, character => ENTITIES[character]) : value;
}
