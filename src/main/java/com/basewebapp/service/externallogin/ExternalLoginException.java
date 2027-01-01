package com.basewebapp.service.externallogin;

import java.io.Serial;

/** Accesso o collegamento con un provider esterno rifiutato (B13). */
public class ExternalLoginException extends RuntimeException {

    /** Il motivo del rifiuto, che il livello web traduce in stato HTTP e chiave del messaggio. */
    public enum Reason {
        /** Il provider non esiste o è spento. */
        UNKNOWN_PROVIDER("Unknown provider"),
        /** Il tentativo non c'è, è scaduto o è già stato usato. */
        EXPIRED("The attempt is unknown, expired or already used"),
        /** Il collegamento è di un altro utente ed è stato annullato. Chi chiama non deve distinguerlo da {@link #EXPIRED}. */
        OTHER_USER("The attempt is unknown, expired or already used"),
        /** La persona ha annullato nella pagina del provider. */
        CANCELLED("The attempt was cancelled"),
        /** Il provider non ha risposto o la risposta non è valida. */
        FAILED("The provider did not confirm the identity"),
        /** L'identità non può entrare; il motivo preciso sta solo in log e metriche. */
        NOT_ALLOWED("This identity cannot be used to sign in"),
        /** L'identità è già di un altro utente. */
        IN_USE("This identity is linked to another user"),
        /** L'utente ha già un'identità di quel provider. */
        ALREADY_LINKED("The user already has an identity of this provider"),
        /** Un amministratore entra solo con la password. */
        ADMINISTRATOR("An administrator cannot link an external identity");

        private final String message;

        Reason(String message) {
            this.message = message;
        }
    }

    @Serial
    private static final long serialVersionUID = 1L;

    private final Reason reason;

    public ExternalLoginException(Reason reason) {
        super(reason.message);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
