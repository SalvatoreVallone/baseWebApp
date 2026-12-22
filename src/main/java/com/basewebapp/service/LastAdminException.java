package com.basewebapp.service;

import java.io.Serial;

/** Modifica rifiutata perché lascerebbe l'applicazione senza amministratori attivi (B9). */
public class LastAdminException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public LastAdminException() {
        super("At least one active administrator is required");
    }
}
