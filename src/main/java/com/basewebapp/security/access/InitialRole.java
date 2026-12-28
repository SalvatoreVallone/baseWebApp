package com.basewebapp.security.access;

import com.basewebapp.domain.AppRole;
import java.util.Set;

/**
 * Ruolo che una webapp fornisce già pronto (B9b), dichiarato come bean. Si crea una volta sola: poi l'amministratore lo
 * modifica o lo elimina, e né un riavvio né un aggiornamento lo ripristinano. Sta sempre sotto un altro ruolo: un
 * ruolo amministratore lo crea solo una persona, con una conferma.
 *
 * <pre>{@code
 * @Bean
 * InitialRole staffRole() {
 *     return InitialRole.of("staff", "Staff", "reservations.manage");
 * }
 * }</pre>
 *
 * @param key chiave stabile, che dice se il ruolo è già stato creato: cambiarla ne crea un altro
 * @param name nome mostrato, che l'amministratore può cambiare
 * @param description descrizione mostrata, {@code null} se non c'è
 * @param parentKey chiave del ruolo iniziale padre, {@code null} per metterlo sotto {@code ROLE_ADMIN}
 * @param permissions codici dei permessi, che devono esistere nel catalogo e fra quelli del padre
 */
public record InitialRole(String key, String name, String description, String parentKey, Set<String> permissions) {
    public InitialRole {
        name = AppRole.normalizeText(name);
        description = AppRole.normalizeText(description);
        permissions = Set.copyOf(permissions);
    }

    /**
     * Un ruolo sotto {@code ROLE_ADMIN}, senza descrizione.
     *
     * @param key chiave stabile, per esempio {@code staff}
     * @param name nome mostrato
     * @param permissions codici dei permessi, senza ripetizioni
     * @return il ruolo da dichiarare come bean
     */
    public static InitialRole of(String key, String name, String... permissions) {
        return new InitialRole(key, name, null, null, Set.of(permissions));
    }

    /**
     * Lo stesso ruolo con una descrizione.
     *
     * @param newDescription la descrizione
     * @return una copia
     */
    public InitialRole withDescription(String newDescription) {
        return new InitialRole(key, name, newDescription, parentKey, permissions);
    }

    /**
     * Lo stesso ruolo sotto un altro ruolo iniziale, che può essere dichiarato prima o dopo.
     *
     * @param newParentKey la chiave del padre
     * @return una copia
     */
    public InitialRole withParent(String newParentKey) {
        return new InitialRole(key, name, description, newParentKey, permissions);
    }
}
