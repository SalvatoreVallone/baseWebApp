package com.basewebapp.web.rest.vm;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Esito positivo di un accesso, o collegamento da confermare (B13). I campi che non riguardano l'esito mancano.
 *
 * @param outcome che cosa è successo
 * @param idToken il token dell'app, solo dopo un accesso
 * @param rememberMe se la persona vuole restare collegata, solo dopo un accesso
 * @param provider il provider da collegare, solo per un collegamento
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ExternalLoginCompletionVM(Outcome outcome, @JsonProperty("id_token") String idToken, Boolean rememberMe, String provider) {
    /** Che cosa è successo. */
    public enum Outcome {
        /** La persona è entrata. */
        SIGNED_IN,
        /** Nulla è ancora collegato: lo deve confermare l'utente che ha avviato il collegamento. */
        LINK_PENDING,
    }

    /** Senza il token. */
    @Override
    public String toString() {
        return "ExternalLoginCompletionVM[outcome=" + outcome + ", provider=" + provider + "]";
    }
}
