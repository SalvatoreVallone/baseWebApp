package com.basewebapp.web.filter;

import com.basewebapp.management.SecurityMetersService;
import com.basewebapp.security.LoginRateLimiter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.List;

/**
 * Applica il {@link LoginRateLimiter} agli endpoint di autenticazione (hardening B2b).
 *
 * <p>Oltre la soglia risponde <strong>429 Too Many Requests</strong> con header
 * {@code Retry-After} e corpo {@code application/problem+json} (RFC 7807, coerente con
 * {@code docs/convenzioni-api.md} §2), senza invocare il resto della catena. Sotto soglia lascia
 * passare la richiesta e classifica l'esito: risposta 2xx → contatore azzerato, qualunque altro
 * esito → tentativo fallito.</p>
 *
 * <p>Protegge solo le richieste <strong>POST</strong> ai percorsi configurati
 * ({@code application.security.login-rate-limit.paths}): il {@code GET /api/authenticate}, che
 * verifica solo la sessione corrente, non è interessato. Il confronto usa lo stesso matcher della
 * security chain, sul percorso decodificato: con la URI grezza {@code /api/%61uthenticate} farebbe il
 * login senza essere contato.</p>
 */
public class LoginRateLimitFilter extends AbstractRateLimitFilter {

    private final LoginRateLimiter loginRateLimiter;

    public LoginRateLimitFilter(LoginRateLimiter loginRateLimiter, SecurityMetersService securityMetersService) {
        super(securityMetersService);
        this.loginRateLimiter = loginRateLimiter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException
    {
        List<String> paths = loginRateLimiter.isEnabled() ? loginRateLimiter.protectedPaths() : List.of();
        String protectedPath = protectedPath(request, paths).orElse(null);
        if (protectedPath == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientId = clientId(request);
        Duration retryAfter = loginRateLimiter.retryAfter(clientId).orElse(null);
        if (retryAfter != null) {
            reject(response, clientId, protectedPath, retryAfter, "Too many authentication attempts, please try again later.");
            return;
        }

        try {
            filterChain.doFilter(request, response);
        } catch (IOException | ServletException | RuntimeException e) {
            // Una richiesta che fa esplodere la catena non è un'autenticazione riuscita.
            loginRateLimiter.recordFailure(clientId);
            throw e;
        }

        if (isSuccessful(response)) {
            loginRateLimiter.reset(clientId);
        } else {
            loginRateLimiter.recordFailure(clientId);
        }
    }

    /**
     * Vero per uno status 2xx. Confronto sulla classe di status: accetta anche codici non standard.
     *
     * @param response la risposta, già scritta dal resto della catena
     * @return vero se l'autenticazione è riuscita
     */
    private boolean isSuccessful(HttpServletResponse response) {
        return response.getStatus() / 100 == 2;
    }
}
