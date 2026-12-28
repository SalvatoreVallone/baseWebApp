package com.basewebapp.security.access;

/**
 * Punto di estensione con cui la base e le webapp che la usano dichiarano i propri permessi (B9b).
 *
 * <p>Un permesso è di {@code ROLE_ADMIN} e dei ruoli amministratore appena dichiarato, e di nessun altro finché un
 * amministratore non lo assegna. Da solo non protegge nulla: serve una regola che lo richieda, in un
 * {@code ApiAuthorizationCustomizer} o in {@code @PreAuthorize}. Codice duplicato o malformato: l'app non si avvia.</p>
 *
 * <pre>{@code
 * @Bean
 * PermissionContributor invoicePermissions() {
 *     return registry -> registry.area("invoices").permission("read").permission("write");
 * }
 * }</pre>
 */
@FunctionalInterface
public interface PermissionContributor {
    /**
     * Aggiunge i permessi al catalogo. Chiamato una sola volta, all'avvio.
     *
     * @param registry il registro da riempire
     */
    void contribute(PermissionRegistry registry);
}
