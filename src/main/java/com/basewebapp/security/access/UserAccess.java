package com.basewebapp.security.access;

import java.util.Set;

/** Stato e ruoli di un utente letti dal database, usati per autorizzare le sue richieste (B9). */
public record UserAccess(Long userId, String login, boolean activated, Set<String> authorities) {
    public UserAccess {
        authorities = Set.copyOf(authorities);
    }
}
