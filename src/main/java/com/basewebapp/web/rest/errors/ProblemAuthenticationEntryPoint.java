package com.basewebapp.web.rest.errors;

import com.basewebapp.security.access.UserAccessUnavailableException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;

/**
 * Risposta della security chain a una richiesta non autenticata (B9): il {@code 401} con
 * {@code WWW-Authenticate} del resource server più il corpo {@code application/problem+json}.
 *
 * <p>Se lo stato dell'utente non è leggibile risponde {@code 503}: la richiesta non passa, ma il token
 * può essere ancora valido e il client non deve buttarlo come farebbe con un {@code 401}.</p>
 */
public class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final Logger LOG = LoggerFactory.getLogger(ProblemAuthenticationEntryPoint.class);

    private final BearerTokenAuthenticationEntryPoint bearerTokenEntryPoint = new BearerTokenAuthenticationEntryPoint();

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException exception) throws IOException {
        if (exception instanceof UserAccessUnavailableException) {
            // Una riga per richiesta, senza stack trace: con il database spento riempirebbe i log.
            LOG.error(
                "Authenticated request rejected, user access could not be read: {}",
                NestedExceptionUtils.getMostSpecificCause(exception).toString()
            );
            response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
            SecurityProblemWriter.write(request, response, HttpStatus.SERVICE_UNAVAILABLE, "The service is temporarily unavailable");
            return;
        }
        bearerTokenEntryPoint.commence(request, response, exception);
        // Lo stato lo decide il resource server: per esempio 400 per un header Authorization malformato.
        HttpStatus status = HttpStatus.valueOf(response.getStatus());
        SecurityProblemWriter.write(request, response, status, "Authentication is missing or no longer valid");
    }
}
