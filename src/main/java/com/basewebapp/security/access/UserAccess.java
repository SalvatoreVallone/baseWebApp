package com.basewebapp.security.access;

import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

/**
 * Stato, ruoli e permessi di un utente letti dal database, usati per autorizzare le sue richieste (B9). Chi ha un ruolo
 * in radice ha qui anche {@code ROLE_ADMIN} e tutti i permessi del catalogo (B9b).
 */
public record UserAccess(Long userId, String login, boolean activated, Set<String> roles, Set<String> permissions) {
    public UserAccess {
        roles = Set.copyOf(roles);
        permissions = Set.copyOf(permissions);
    }

    /**
     * Le authority di Spring Security per le richieste dell'utente.
     *
     * @return ruoli e permessi insieme, in ordine alfabetico e non modificabili
     */
    public Set<String> authorities() {
        Set<String> authorities = new TreeSet<>(roles);
        authorities.addAll(permissions);
        return Collections.unmodifiableSet(authorities);
    }
}
