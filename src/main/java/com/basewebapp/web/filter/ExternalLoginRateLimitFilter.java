package com.basewebapp.web.filter;

import com.basewebapp.management.SecurityMetersService;
import com.basewebapp.security.ExternalLoginRateLimiter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Optional;

/**
 * Applica l'{@link ExternalLoginRateLimiter} agli avvii di un accesso con un provider esterno (B13). Oltre la soglia risponde
 * {@code 429} come {@link AccountRateLimitFilter}, senza scrivere nel database.
 */
public class ExternalLoginRateLimitFilter extends AbstractRateLimitFilter {

    private final ExternalLoginRateLimiter externalLoginRateLimiter;

    public ExternalLoginRateLimitFilter(ExternalLoginRateLimiter externalLoginRateLimiter, SecurityMetersService securityMetersService) {
        super(securityMetersService);
        this.externalLoginRateLimiter = externalLoginRateLimiter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException
    {
        Optional<String> protectedPath = protectedPath(request, externalLoginRateLimiter.protectedPaths());
        if (protectedPath.isPresent()) {
            String clientId = clientId(request);
            Optional<Duration> retryAfter = externalLoginRateLimiter.countRequest(clientId);
            if (retryAfter.isPresent()) {
                reject(
                    response,
                    clientId,
                    protectedPath.orElseThrow(),
                    retryAfter.orElseThrow(),
                    "Too many requests, please try again later."
                );
                return;
            }
        }
        filterChain.doFilter(request, response);
    }
}
