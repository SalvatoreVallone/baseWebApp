package com.basewebapp.security.access;

import java.io.Serial;
import org.springframework.security.core.AuthenticationException;

/** Stato e ruoli dell'utente non leggibili (database non raggiungibile): la richiesta non passa (B9). */
public class UserAccessUnavailableException extends AuthenticationException {

    @Serial
    private static final long serialVersionUID = 1L;

    public UserAccessUnavailableException(Throwable cause) {
        super("User access could not be read", cause);
    }
}
