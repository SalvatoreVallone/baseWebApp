package com.basewebapp.security.access;

/**
 * Permesso definito dal codice, che protegge una funzione dell'app (B9b). Il codice {@code area.azione} è anche
 * l'authority di Spring Security: {@code hasAuthority('invoices.read')}.
 */
public record Permission(String area, String action) {
    /**
     * Il codice del permesso, salvato nei ruoli e usato come authority.
     *
     * @return area e azione separate da un punto, per esempio {@code invoices.read}
     */
    public String code() {
        return area + "." + action;
    }
}
