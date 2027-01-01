package com.basewebapp.security;

import com.basewebapp.config.ApplicationProperties;
import java.util.List;
import java.util.Optional;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.IdTokenClaimNames;
import org.springframework.util.StringUtils;

/**
 * Definizione di Google come provider esterno (B13). Gli endpoint sono quelli pubblicati da Google
 * ({@code https://accounts.google.com/.well-known/openid-configuration}, letti il 2027-01-01) e non si configurano: leggerli
 * all'avvio fermerebbe l'app con Google irraggiungibile, e un deploy non deve poterli cambiare.
 */
public final class GoogleClientRegistration {

    public static final String PROVIDER = "google";

    /** Il ritorno dal provider; {@code baseUrl} si ricava dalla richiesta, come vista dietro il proxy. */
    private static final String REDIRECT_URI = "{baseUrl}/api/v1/external-login/{registrationId}/callback";

    private static final String PROPERTY_PREFIX = "application.security.external-login.google.";

    private GoogleClientRegistration() {}

    /**
     * Costruisce la definizione dalle credenziali. Se possono nascere utenti nuovi chiede anche email e nome; altrimenti basta
     * il {@code sub}, che c'è con il solo {@code openid}.
     *
     * @param config la configurazione dell'accesso esterno
     * @return la definizione, vuota se non c'è nessuna delle due credenziali
     * @throws IllegalStateException se ce n'è una sola, o se {@code sign-up} non è valido: l'app non parte
     */
    public static Optional<ClientRegistration> from(ApplicationProperties.Security.ExternalLogin config) {
        String clientId = config.getGoogle().getClientId();
        String clientSecret = config.getGoogle().getClientSecret();
        boolean hasClientId = StringUtils.hasText(clientId);
        boolean hasClientSecret = StringUtils.hasText(clientSecret);
        if (!hasClientId && !hasClientSecret) {
            return Optional.empty();
        }
        if (!hasClientId) {
            throw missing("GOOGLE_LOGIN_CLIENT_ID", "client-id");
        }
        if (!hasClientSecret) {
            throw missing("GOOGLE_LOGIN_CLIENT_SECRET", "client-secret");
        }
        List<String> scopes = config.allowsSignUp() ? List.of("openid", "email", "profile") : List.of("openid");
        return Optional.of(
            ClientRegistration.withRegistrationId(PROVIDER)
                .clientName("Google")
                .clientId(clientId.strip())
                .clientSecret(clientSecret.strip())
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri(REDIRECT_URI)
                .scope(scopes)
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .tokenUri("https://oauth2.googleapis.com/token")
                .jwkSetUri("https://www.googleapis.com/oauth2/v3/certs")
                .issuerUri("https://accounts.google.com")
                // Niente userInfoUri: bastano i dati del token d'identità.
                .userNameAttributeName(IdTokenClaimNames.SUB)
                .build()
        );
    }

    /**
     * L'errore di una credenziale mancante.
     *
     * @param variable variabile d'ambiente da impostare
     * @param property ultima parte del nome della proprietà
     * @return l'eccezione, senza il valore dell'altra credenziale
     */
    private static IllegalStateException missing(String variable, String property) {
        return new IllegalStateException(
            "Sign-in with Google needs both credentials: " + variable + " (" + PROPERTY_PREFIX + property + ") is missing"
        );
    }
}
