package com.basewebapp.service;

import java.io.Serial;
import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

/** Modifica dei ruoli o della loro assegnazione rifiutata dalle regole dell'albero (B9b). */
public class RoleException extends RuntimeException {

    /** Il motivo del rifiuto, che il livello web traduce in stato HTTP e chiave del messaggio. */
    public enum Reason {
        /** Il ruolo indicato non esiste. */
        NOT_FOUND,
        /** Si vuole assegnare a un utente un ruolo che non esiste. */
        NOT_ASSIGNABLE,
        /** Chi ha {@code users.manage} vuole assegnare un ruolo che non sta sotto uno dei propri (B9c). */
        NOT_BELOW,
        /** I ruoli scelti stanno sotto ruoli diversi di chi gestisce, che poi non gestirebbe più l'utente (B9c). */
        NOT_TOGETHER,
        /** {@code ROLE_ADMIN} e {@code ROLE_USER} non si modificano né si eliminano. */
        SYSTEM,
        /** Un altro ruolo ha lo stesso nome, senza distinzione fra maiuscole e minuscole. */
        NAME_EXISTS,
        /** Il padre non esiste o non fa parte dell'albero. */
        PARENT_NOT_FOUND,
        /** Il padre è il ruolo stesso o uno che gli sta sotto. */
        CYCLE,
        /** Un permesso non esiste nel catalogo. */
        PERMISSION_UNKNOWN,
        /** Un permesso manca al padre. */
        PERMISSION_NOT_IN_PARENT,
        /** Il ruolo diventerebbe amministratore e manca la conferma. */
        ADMINISTRATOR_NOT_CONFIRMED,
        /** Altri ruoli perderebbero dei permessi e manca la conferma. */
        CASCADE_NOT_CONFIRMED,
        /** Il ruolo ne ha altri sotto. */
        HAS_CHILDREN,
        /** Il ruolo è assegnato a degli utenti e manca la conferma. */
        ASSIGNED,
    }

    @Serial
    private static final long serialVersionUID = 1L;

    private final Reason reason;

    private final HashMap<String, Serializable> params;

    public RoleException(Reason reason, String message) {
        this(reason, message, Map.of());
    }

    public RoleException(Reason reason, String message, Map<String, ? extends Serializable> params) {
        super(message);
        this.reason = reason;
        this.params = new HashMap<>(params);
    }

    public Reason getReason() {
        return reason;
    }

    /**
     * I dati da mostrare nel messaggio, per esempio il numero di utenti.
     *
     * @return una copia, vuota se il motivo dice già tutto
     */
    public Map<String, Serializable> getParams() {
        return Map.copyOf(params);
    }
}
