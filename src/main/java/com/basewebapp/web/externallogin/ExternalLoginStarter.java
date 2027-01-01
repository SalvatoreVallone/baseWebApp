package com.basewebapp.web.externallogin;

import com.basewebapp.domain.ExternalLoginAttempt;
import com.basewebapp.domain.ExternalLoginAttempt.Purpose;
import com.basewebapp.security.ExternalLoginProviders;
import com.basewebapp.service.externallogin.ExternalAuthorization;
import com.basewebapp.service.externallogin.ExternalLoginAttempts;
import com.basewebapp.service.externallogin.ExternalLoginException;
import com.basewebapp.service.externallogin.ExternalLoginException.Reason;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.PkceParameterNames;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.stereotype.Component;

/**
 * Avvia un accesso o un collegamento con un provider esterno (B13): prepara l'indirizzo del provider, registra il tentativo e
 * manda il cookie. Nessun parametro della richiesta decide dove si torna.
 */
@Component
public class ExternalLoginStarter {

    private final ExternalLoginProviders providers;

    private final ExternalLoginAttempts attempts;

    private final DefaultOAuth2AuthorizationRequestResolver authorizationRequestResolver;

    public ExternalLoginStarter(ExternalLoginProviders providers, ExternalLoginAttempts attempts) {
        this.providers = providers;
        this.attempts = attempts;
        this.authorizationRequestResolver = new DefaultOAuth2AuthorizationRequestResolver(providers::find);
        // Chi ha più account sceglie ogni volta: senza, il provider riuserebbe quello già aperto.
        this.authorizationRequestResolver.setAuthorizationRequestCustomizer(authorizationRequest ->
            authorizationRequest.additionalParameters(parameters -> parameters.put("prompt", "select_account"))
        );
    }

    /**
     * Avvia l'accesso di una persona non ancora riconosciuta.
     *
     * @param provider identificatore del provider
     * @param rememberMe vero se vuole restare collegata
     * @param langKey lingua della pagina, {@code null} se sconosciuta
     * @param request la richiesta, da cui si ricavano protocollo e dominio del ritorno
     * @param response la risposta, che riceve il cookie
     * @return l'indirizzo del provider a cui la pagina deve andare
     * @throws ExternalLoginException se il provider non esiste o è spento
     */
    public String startSignIn(
        String provider,
        boolean rememberMe,
        String langKey,
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        return start(provider, Purpose.SIGN_IN, null, rememberMe, langKey, request, response);
    }

    /**
     * Avvia il collegamento di un account a un utente già entrato, che ha appena riscritto la password.
     *
     * @param provider identificatore del provider
     * @param userId id dell'utente
     * @param request la richiesta, da cui si ricavano protocollo e dominio del ritorno
     * @param response la risposta, che riceve il cookie
     * @return l'indirizzo del provider a cui la pagina deve andare
     * @throws ExternalLoginException se il provider non esiste o è spento
     */
    public String startLink(String provider, Long userId, HttpServletRequest request, HttpServletResponse response) {
        return start(provider, Purpose.LINK, userId, false, null, request, response);
    }

    /**
     * Parte comune ai due avvii.
     *
     * @param provider identificatore del provider
     * @param purpose che cosa chiede la persona
     * @param userId l'utente a cui collegare l'account, {@code null} per un accesso
     * @param rememberMe vero se la persona vuole restare collegata
     * @param langKey lingua della pagina, {@code null} se sconosciuta
     * @param request la richiesta
     * @param response la risposta
     * @return l'indirizzo del provider
     * @throws ExternalLoginException se il provider non esiste o è spento, o se il dominio della richiesta è troppo lungo
     */
    private String start(
        String provider,
        Purpose purpose,
        Long userId,
        boolean rememberMe,
        String langKey,
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        if (!providers.isActive(provider)) {
            throw new ExternalLoginException(Reason.UNKNOWN_PROVIDER);
        }
        OAuth2AuthorizationRequest authorizationRequest = authorizationRequestResolver.resolve(request, provider);
        String redirectUri = authorizationRequest.getRedirectUri();
        if (redirectUri.length() > ExternalLoginAttempt.REDIRECT_URI_MAX_LENGTH) {
            throw new ExternalLoginException(Reason.FAILED);
        }
        var authorization = new ExternalAuthorization(
            provider,
            authorizationRequest.getState(),
            authorizationRequest.getAttribute(OidcParameterNames.NONCE),
            authorizationRequest.getAttribute(PkceParameterNames.CODE_VERIFIER),
            redirectUri
        );
        ExternalLoginCookie.write(request, response, attempts.createTicket(authorization, purpose, userId, rememberMe, langKey));
        return authorizationRequest.getAuthorizationRequestUri();
    }
}
