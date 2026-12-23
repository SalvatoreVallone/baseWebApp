package com.basewebapp.web.rest.errors;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandler;

/**
 * {@code 403} della security chain (B9): header del resource server più il corpo
 * {@code application/problem+json}, come {@link ProblemAuthenticationEntryPoint} per il {@code 401}.
 */
public class ProblemAccessDeniedHandler implements AccessDeniedHandler {

    private final BearerTokenAccessDeniedHandler bearerTokenHandler = new BearerTokenAccessDeniedHandler();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException exception) throws IOException {
        bearerTokenHandler.handle(request, response, exception);
        SecurityProblemWriter.write(request, response, HttpStatus.FORBIDDEN, "Access is denied");
    }
}
