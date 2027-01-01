package com.basewebapp.service.externallogin;

import com.basewebapp.domain.AppRole;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;
import org.apache.commons.lang3.RandomStringUtils;
import org.hibernate.validator.internal.constraintvalidators.bv.EmailValidator;

/**
 * I dati di un utente che nasce dal primo accesso con un provider esterno (B13), portati alla forma che il database accetta.
 *
 * @param login login generato, diverso a ogni chiamata
 * @param email email verificata dal provider, in minuscolo
 * @param firstName nome, {@code null} se non c'è
 * @param lastName cognome, {@code null} se non c'è
 */
record NewUserProfile(String login, String email, String firstName, String lastName) {
    private static final int LOGIN_PREFIX_MAX_LENGTH = 40;

    private static final int LOGIN_SUFFIX_LENGTH = 6;

    private static final int NAME_MAX_LENGTH = 50;

    private static final int EMAIL_MIN_LENGTH = 5;

    private static final int EMAIL_MAX_LENGTH = 254;

    private static final String DEFAULT_LOGIN_PREFIX = "user";

    private static final String LOGIN_SUFFIX_CHARACTERS = "abcdefghijklmnopqrstuvwxyz0123456789";

    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * Ricava i dati dall'identità.
     *
     * @param identity l'identità già verificata
     * @return i dati, vuoto se l'email manca, non è verificata o non è valida per l'app
     */
    static Optional<NewUserProfile> of(ExternalIdentity identity) {
        String email = identity.email();
        if (!identity.emailVerified() || email == null || email.length() < EMAIL_MIN_LENGTH || email.length() > EMAIL_MAX_LENGTH) {
            return Optional.empty();
        }
        if (!new EmailValidator().isValid(email, null)) {
            return Optional.empty();
        }
        return Optional.of(
            new NewUserProfile(
                generateLogin(email),
                email.toLowerCase(Locale.ENGLISH),
                cleanName(identity.firstName()),
                cleanName(identity.lastName())
            )
        );
    }

    /**
     * Un login leggibile e quasi certamente libero: la parte dell'email prima della chiocciola, senza accenti né caratteri non
     * ammessi, e una coda casuale.
     *
     * @param email l'email della persona
     * @return il login, al massimo 47 caratteri
     */
    private static String generateLogin(String email) {
        String localPart = email.substring(0, email.lastIndexOf('@'));
        String allowed = Normalizer.normalize(localPart, Normalizer.Form.NFD).toLowerCase(Locale.ENGLISH).replaceAll("[^a-z0-9._-]", "");
        String prefix = allowed.isEmpty()
            ? DEFAULT_LOGIN_PREFIX
            : allowed.substring(0, Math.min(allowed.length(), LOGIN_PREFIX_MAX_LENGTH));
        return (
            prefix + '-' + RandomStringUtils.random(LOGIN_SUFFIX_LENGTH, 0, 0, false, false, LOGIN_SUFFIX_CHARACTERS.toCharArray(), RANDOM)
        );
    }

    /**
     * Pulisce un nome scritto dalla persona: una riga, senza caratteri di controllo, di lunghezza accettata.
     *
     * @param name il nome ricevuto, {@code null} se non c'è
     * @return il nome, {@code null} se non resta nulla
     */
    private static String cleanName(String name) {
        if (name == null) {
            return null;
        }
        String clean = AppRole.normalizeText(name).replaceAll("\\p{C}", "");
        int end = Math.min(clean.length(), NAME_MAX_LENGTH);
        if (end < clean.length() && Character.isHighSurrogate(clean.charAt(end - 1))) {
            // Mezzo carattere, per esempio di un'emoji: il database lo rifiuterebbe.
            end--;
        }
        clean = clean.substring(0, end).strip();
        return clean.isEmpty() ? null : clean;
    }

    /** Senza i dati della persona, che nei log non devono comparire. */
    @Override
    public String toString() {
        return "NewUserProfile[login=" + login + "]";
    }
}
