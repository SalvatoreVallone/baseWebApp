package com.basewebapp.web.filter;

import com.basewebapp.management.SecurityMetersService;
import com.basewebapp.security.AccountRateLimiter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Optional;

/**
 * Applica l'{@link AccountRateLimiter} a registrazione, reset e cambio della password (B11) e alla creazione
 * delegata degli utenti (B9c).
 *
 * <p>Ogni {@code POST} ai percorsi di {@code application.security.account-rate-limit.paths} conta, qualunque sia
 * l'esito. Oltre la soglia risponde {@code 429} come {@link LoginRateLimitFilter}, senza invocare il resto della
 * catena: nessun confronto BCrypt e nessuna email.</p>
 */
public class AccountRateLimitFilter extends AbstractRateLimitFilter {

    private final AccountRateLimiter accountRateLimiter;

    public AccountRateLimitFilter(AccountRateLimiter accountRateLimiter, SecurityMetersService securityMetersService) {
        super(securityMetersService);
        this.accountRateLimiter = accountRateLimiter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException
    {
        Optional<String> protectedPath = protectedPath(request, accountRateLimiter.protectedPaths());
        if (protectedPath.isPresent()) {
            String clientId = clientId(request);
            Optional<Duration> retryAfter = accountRateLimiter.countRequest(clientId);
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
