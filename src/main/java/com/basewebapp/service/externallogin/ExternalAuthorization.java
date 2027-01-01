package com.basewebapp.service.externallogin;

import org.springframework.util.StringUtils;

/**
 * I valori di una richiesta di autorizzazione da ritrovare al ritorno (B13).
 *
 * @param provider identificatore del provider
 * @param state lega il ritorno alla partenza
 * @param nonce lega il token d'identità alla partenza
 * @param codeVerifier verificatore PKCE
 * @param redirectUri indirizzo di ritorno, da ripetere uguale quando si chiede il token
 */
public record ExternalAuthorization(String provider, String state, String nonce, String codeVerifier, String redirectUri) {
    /**
     * Dice se ci sono tutti i valori. Senza {@code nonce} Spring Security salterebbe il controllo senza errore: una richiesta
     * incompleta non va mai usata.
     *
     * @return vero se nessuno manca
     */
    public boolean isComplete() {
        return (
            StringUtils.hasText(provider) &&
            StringUtils.hasText(state) &&
            StringUtils.hasText(nonce) &&
            StringUtils.hasText(codeVerifier) &&
            StringUtils.hasText(redirectUri)
        );
    }

    /** Solo il provider: gli altri valori nei log non devono comparire. */
    @Override
    public String toString() {
        return "ExternalAuthorization[provider=" + provider + "]";
    }
}
