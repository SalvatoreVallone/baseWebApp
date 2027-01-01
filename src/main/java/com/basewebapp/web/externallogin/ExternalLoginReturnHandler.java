package com.basewebapp.web.externallogin;

import com.basewebapp.security.ExternalLoginProviders;
import com.basewebapp.service.externallogin.ExternalIdentity;
import com.basewebapp.service.externallogin.ExternalLoginOutcome;
import com.basewebapp.service.externallogin.ExternalLoginService;
import com.basewebapp.service.externallogin.ReturningAttempt;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

/**
 * Chiude il ritorno dal provider (B13): registra l'esito nel tentativo e porta sempre alla stessa pagina, senza parametri.
 * L'esito la pagina lo chiede dopo, con il cookie: nell'indirizzo non resta nulla da copiare o da falsificare.
 */
public class ExternalLoginReturnHandler implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

    /** La pagina del frontend che ritira l'esito. */
    public static final String RETURN_PAGE = "/login/external";

    /** I codici d'errore dello standard; nell'indirizzo di ritorno chiunque può scriverne un altro. */
    private static final Pattern ERROR_CODE = Pattern.compile("[a-z_]{1,50}");

    private final ExternalLoginService externalLoginService;

    private final ExternalLoginProviders providers;

    private final RedirectStrategy redirectStrategy = new DefaultRedirectStrategy();

    public ExternalLoginReturnHandler(ExternalLoginService externalLoginService, ExternalLoginProviders providers) {
        this.externalLoginService = externalLoginService;
        this.providers = providers;
    }

    @Override
    public void onAuthenticationSuccess(
        HttpServletRequest request,
        HttpServletResponse response,
        Authentication authentication
    ) throws IOException {
        ReturningAttempt attempt = AttemptAuthorizationRequestRepository.attemptOf(request).orElseThrow();
        externalLoginService.confirm(attempt, toIdentity(attempt, (OidcUser) authentication.getPrincipal()));
        redirectStrategy.sendRedirect(request, response, RETURN_PAGE);
    }

    @Override
    public void onAuthenticationFailure(
        HttpServletRequest request,
        HttpServletResponse response,
        AuthenticationException exception
    ) throws IOException {
        Optional<ReturningAttempt> attempt = AttemptAuthorizationRequestRepository.attemptOf(request);
        if (attempt.isPresent()) {
            externalLoginService.fail(attempt.orElseThrow(), outcome(request), errorCode(exception));
        } else {
            String provider = AttemptAuthorizationRequestRepository.providerOf(request);
            if (providers.isActive(provider)) {
                externalLoginService.expire(provider);
            }
        }
        redirectStrategy.sendRedirect(request, response, RETURN_PAGE);
    }

    /**
     * Legge la persona dal token d'identità.
     *
     * @param attempt il tentativo, che dice il provider
     * @param user il contenuto del token, già verificato
     * @return l'identità
     */
    private static ExternalIdentity toIdentity(ReturningAttempt attempt, OidcUser user) {
        return new ExternalIdentity(
            attempt.authorization().provider(),
            user.getSubject(),
            user.getEmail(),
            Boolean.TRUE.equals(user.getEmailVerified()),
            user.getGivenName(),
            user.getFamilyName()
        );
    }

    /**
     * Distingue chi ha annullato da un errore.
     *
     * @param request la richiesta di ritorno
     * @return l'esito da registrare
     */
    private static ExternalLoginOutcome outcome(HttpServletRequest request) {
        return OAuth2ErrorCodes.ACCESS_DENIED.equals(request.getParameter(OAuth2ParameterNames.ERROR))
            ? ExternalLoginOutcome.CANCELLED
            : ExternalLoginOutcome.FAILED;
    }

    /**
     * Il codice da scrivere nel log. Il messaggio dell'eccezione no: per un token non valido contiene i dati della persona.
     *
     * @param exception l'errore di Spring Security
     * @return il codice, {@code unknown} se manca o non ha la forma di un codice
     */
    private static String errorCode(AuthenticationException exception) {
        return Optional.of(exception)
            .filter(OAuth2AuthenticationException.class::isInstance)
            .map(error -> ((OAuth2AuthenticationException) error).getError().getErrorCode())
            .filter(code -> ERROR_CODE.matcher(code).matches())
            .orElse("unknown");
    }
}
