package com.basewebapp.web.rest.errors;

import com.basewebapp.security.access.UserAccessUnavailableException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import tools.jackson.databind.json.JsonMapper;

/**
 * Risposta della security chain a una richiesta non autenticata (B9): il {@code 401} con
 * {@code WWW-Authenticate} del resource server più il corpo {@code application/problem+json}.
 *
 * <p>Se lo stato dell'utente non è leggibile risponde {@code 503}: la richiesta non passa, ma il token
 * può essere ancora valido e il client non deve buttarlo come farebbe con un {@code 401}.</p>
 */
public class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final Logger LOG = LoggerFactory.getLogger(ProblemAuthenticationEntryPoint.class);

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    private final BearerTokenAuthenticationEntryPoint bearerTokenEntryPoint = new BearerTokenAuthenticationEntryPoint();

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException exception) throws IOException {
        if (exception instanceof UserAccessUnavailableException) {
            LOG.error("Authenticated request rejected: user access could not be read", exception);
            response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
            writeProblem(request, response, HttpStatus.SERVICE_UNAVAILABLE, "The service is temporarily unavailable");
            return;
        }
        bearerTokenEntryPoint.commence(request, response, exception);
        // Lo stato lo decide il resource server: per esempio 400 per un header Authorization malformato.
        HttpStatus status = HttpStatus.valueOf(response.getStatus());
        writeProblem(request, response, status, "Authentication is missing or no longer valid");
    }

    private void writeProblem(
        HttpServletRequest request,
        HttpServletResponse response,
        HttpStatus status,
        String detail
    ) throws IOException {
        Map<String, Object> problem = new LinkedHashMap<>();
        problem.put("type", ErrorConstants.DEFAULT_TYPE.toString());
        problem.put("title", status.getReasonPhrase());
        problem.put("status", status.value());
        problem.put("detail", detail);
        problem.put("path", request.getRequestURI());
        problem.put("message", "error.http." + status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(JSON_MAPPER.writeValueAsString(problem));
    }
}
