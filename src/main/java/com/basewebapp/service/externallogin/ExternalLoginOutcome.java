package com.basewebapp.service.externallogin;

import com.basewebapp.domain.ExternalLoginAttempt.Status;
import java.util.Locale;

/**
 * Com'è finito un accesso o un collegamento (B13), con la causa precisa di un rifiuto: la vedono solo log e metriche. A chi
 * accede arriva lo {@linkplain #status stato}, uguale per ogni identità che non può entrare.
 */
public enum ExternalLoginOutcome {
    /** Entrata, con un utente attivo. */
    SIGNED_IN,
    /** Identità collegata al proprio utente. */
    LINKED,
    /** Annullato nella pagina del provider. */
    CANCELLED,
    /** Nessuna risposta valida dal provider. */
    FAILED,
    /** Ritorno senza un tentativo valido. */
    EXPIRED,
    /** Identità sconosciuta, e non si creano utenti. */
    NOT_LINKED,
    /** L'utente è disattivato o non esiste più. */
    DEACTIVATED,
    /** L'utente è amministratore. */
    ADMINISTRATOR,
    /** Nessun utente creato: email assente, non verificata, non valida o già usata. */
    EMAIL_NOT_USABLE,
    /** Collegamento: l'identità è di un altro utente. */
    IN_USE,
    /** Collegamento: l'utente ha già un'identità di quel provider. */
    ALREADY_LINKED,
    /** Collegamento: lo ha avviato un altro utente, nello stesso browser. */
    OTHER_USER;

    /**
     * Lo stato con cui l'esito aspetta nel tentativo. Gli esiti di un collegamento non ci passano: si decidono alla conferma.
     *
     * @return lo stato
     */
    public Status status() {
        return switch (this) {
            case SIGNED_IN -> Status.SIGNED_IN;
            case CANCELLED -> Status.CANCELLED;
            case FAILED, EXPIRED -> Status.FAILED;
            default -> Status.NOT_ALLOWED;
        };
    }

    /**
     * L'esito come si scrive in log e metriche.
     *
     * @return per esempio {@code not-linked}
     */
    public String tag() {
        return name().toLowerCase(Locale.ENGLISH).replace('_', '-');
    }
}
