package com.basewebapp.web.externallogin;

import com.basewebapp.security.ExternalLoginProviders;
import com.basewebapp.service.externallogin.ExternalAuthorization;
import com.basewebapp.service.externallogin.ExternalLoginAttempts;
import com.basewebapp.service.externallogin.ReturningAttempt;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.core.endpoint.PkceParameterNames;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

/**
 * Ritrova, al ritorno dal provider, la richiesta di autorizzazione salvata alla partenza (B13), al posto della sessione HTTP
 * che Spring Security userebbe. La richiesta ricostruita ha sempre provider, {@code nonce} e verificatore PKCE: senza
 * {@code nonce} Spring Security non lo controllerebbe, senza alcun errore.
 */
public class AttemptAuthorizationRequestRepository implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    /** Il percorso del ritorno; {@code provider} non decide nulla da solo, deve coincidere con quello del tentativo. */
    public static final String CALLBACK_PATH = "/api/v1/external-login/{provider}/callback";

    private static final String ATTEMPT_ATTRIBUTE = AttemptAuthorizationRequestRepository.class.getName() + ".ATTEMPT";

    private static final PathPatternRequestMatcher CALLBACK = PathPatternRequestMatcher.withDefaults().matcher(
        HttpMethod.GET,
        CALLBACK_PATH
    );

    private final ExternalLoginAttempts attempts;

    private final ExternalLoginProviders providers;

    public AttemptAuthorizationRequestRepository(ExternalLoginAttempts attempts, ExternalLoginProviders providers) {
        this.attempts = attempts;
        this.providers = providers;
    }

    /**
     * Il tentativo preso durante questa richiesta.
     *
     * @param request la richiesta di ritorno
     * @return il tentativo, vuoto se il ritorno non ne aveva uno valido
     */
    static Optional<ReturningAttempt> attemptOf(HttpServletRequest request) {
        return Optional.ofNullable((ReturningAttempt) request.getAttribute(ATTEMPT_ATTRIBUTE));
    }

    /**
     * Il provider scritto nel percorso.
     *
     * @param request la richiesta di ritorno
     * @return il testo ricevuto, che può non essere un provider; {@code null} se il percorso è un altro
     */
    static String providerOf(HttpServletRequest request) {
        return CALLBACK.matcher(request).getVariables().get("provider");
    }

    /** Non serve: Spring Security chiede la richiesta solo per consumarla. */
    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        return null;
    }

    /** Non si usa: la partenza è un {@code POST} gestito da {@link ExternalLoginStarter}. */
    @Override
    public void saveAuthorizationRequest(
        OAuth2AuthorizationRequest authorizationRequest,
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        throw new UnsupportedOperationException("The external login starts from ExternalLoginStarter");
    }

    /**
     * {@inheritDoc}
     *
     * <p>Qui il tentativo viene preso: cookie, {@code state} e provider del percorso devono essere i suoi.</p>
     */
    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request, HttpServletResponse response) {
        String provider = providerOf(request);
        ClientRegistration registration = providers.find(provider);
        if (registration == null) {
            return null;
        }
        return ExternalLoginCookie.read(request)
            .flatMap(ticket -> attempts.take(ticket, request.getParameter(OAuth2ParameterNames.STATE), provider))
            .map(attempt -> {
                request.setAttribute(ATTEMPT_ATTRIBUTE, attempt);
                return toAuthorizationRequest(registration, attempt.authorization());
            })
            .orElse(null);
    }

    /**
     * Ricostruisce la richiesta della partenza.
     *
     * @param registration la definizione del provider
     * @param authorization i valori salvati, completi
     * @return la richiesta, con ciò che serve a verificare la risposta
     */
    private static OAuth2AuthorizationRequest toAuthorizationRequest(ClientRegistration registration, ExternalAuthorization authorization) {
        return OAuth2AuthorizationRequest.authorizationCode()
            .clientId(registration.getClientId())
            .authorizationUri(registration.getProviderDetails().getAuthorizationUri())
            .redirectUri(authorization.redirectUri())
            .scopes(registration.getScopes())
            .state(authorization.state())
            .attributes(attributes -> {
                attributes.put(OAuth2ParameterNames.REGISTRATION_ID, authorization.provider());
                attributes.put(OidcParameterNames.NONCE, authorization.nonce());
                attributes.put(PkceParameterNames.CODE_VERIFIER, authorization.codeVerifier());
            })
            .build();
    }
}
