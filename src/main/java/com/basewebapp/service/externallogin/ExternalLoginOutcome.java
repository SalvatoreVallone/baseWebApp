package com.basewebapp.service.externallogin;

import com.basewebapp.domain.ExternalLoginAttempt.Purpose;
import com.basewebapp.domain.ExternalLoginAttempt.Status;
import java.util.Locale;

/**
 * Com'è finito un accesso o un collegamento (B13), con la causa precisa di un rifiuto: la vedono solo log e metriche. Alla
 * persona arriva lo {@linkplain #status stato}, uguale per ogni identità che non può entrare.
 */
public enum ExternalLoginOutcome {
    /** Entrata, con un utente attivo. */
    SIGNED_IN(Status.SIGNED_IN),
    /** Identità collegata al proprio utente. */
    LINKED(Status.LINKED),
    /** Annullato nella pagina del provider. */
    CANCELLED(Status.CANCELLED),
    /** Nessuna risposta valida dal provider. */
    FAILED(Status.FAILED),
    /** Ritorno senza un tentativo valido. */
    EXPIRED(Status.FAILED),
    /** Identità sconosciuta, e non si creano utenti. */
    NOT_LINKED(Status.NOT_ALLOWED),
    /** L'utente è disattivato o non esiste più. */
    DEACTIVATED(Status.NOT_ALLOWED),
    /** L'utente è amministratore. */
    ADMINISTRATOR(Status.NOT_ALLOWED),
    /** Nessun utente creato: email assente, non verificata, non valida o già usata. */
    EMAIL_NOT_USABLE(Status.NOT_ALLOWED),
    /** Collegamento: l'identità è di un altro utente. */
    IN_USE(Status.IN_USE),
    /** Collegamento: l'utente ha già un'identità di quel provider. */
    ALREADY_LINKED(Status.ALREADY_LINKED);

    private final Status status;

    ExternalLoginOutcome(Status status) {
        this.status = status;
    }

    /**
     * Lo stato da conservare nel tentativo.
     *
     * @param purpose che cosa aveva chiesto la persona: solo a chi collega si dice che un amministratore non può
     * @return lo stato
     */
    public Status status(Purpose purpose) {
        return this == ADMINISTRATOR && purpose == Purpose.LINK ? Status.ADMINISTRATOR : status;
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
