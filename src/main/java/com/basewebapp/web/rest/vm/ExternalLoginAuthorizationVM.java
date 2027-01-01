package com.basewebapp.web.rest.vm;

/**
 * Dove deve andare la pagina per accedere con un provider esterno (B13).
 *
 * @param authorizationUrl indirizzo del provider
 */
public record ExternalLoginAuthorizationVM(String authorizationUrl) {
    /** Senza l'indirizzo, che contiene {@code state} e {@code nonce}. */
    @Override
    public String toString() {
        return "ExternalLoginAuthorizationVM[]";
    }
}
