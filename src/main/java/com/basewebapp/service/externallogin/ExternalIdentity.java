package com.basewebapp.service.externallogin;

/**
 * La persona come la descrive un token d'identità già verificato (B13).
 *
 * @param provider identificatore del provider
 * @param subject identificatore stabile della persona presso il provider
 * @param email email, {@code null} se non c'è
 * @param emailVerified vero solo se il provider dichiara di averla verificata
 * @param firstName nome, {@code null} se non c'è
 * @param lastName cognome, {@code null} se non c'è
 */
public record ExternalIdentity(String provider, String subject, String email, boolean emailVerified, String firstName, String lastName) {
    /** Solo il provider: i dati della persona nei log non devono comparire. */
    @Override
    public String toString() {
        return "ExternalIdentity[provider=" + provider + "]";
    }
}
