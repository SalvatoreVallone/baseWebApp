package com.basewebapp.web.filter;

import com.basewebapp.management.SecurityMetersService;
import com.basewebapp.security.LoginRateLimiter;
import com.basewebapp.web.rest.errors.ErrorConstants;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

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
public class LoginRateLimitFilter extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(LoginRateLimitFilter.class);

    private static final String UNKNOWN_CLIENT = "unknown";

    private final LoginRateLimiter loginRateLimiter;

    private final SecurityMetersService securityMetersService;

    public LoginRateLimitFilter(LoginRateLimiter loginRateLimiter, SecurityMetersService securityMetersService) {
        this.loginRateLimiter = loginRateLimiter;
        this.securityMetersService = securityMetersService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException
    {
        String protectedPath = protectedPath(request).orElse(null);
        if (protectedPath == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientId = clientId(request);
        Duration retryAfter = loginRateLimiter.retryAfter(clientId).orElse(null);
        if (retryAfter != null) {
            securityMetersService.trackLoginRateLimited();
            LOG.warn("Rate limit di autenticazione superato dal client {} su {}: richiesta rifiutata", clientId, protectedPath);
            rejectWithTooManyRequests(response, protectedPath, retryAfter);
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

    /**
     * Il percorso configurato che questa richiesta colpisce, se protetto dal rate limit.
     *
     * @param request la richiesta in arrivo
     * @return il percorso; vuoto se non è protetto, se il metodo non è POST o se il rate limit è spento
     */
    private Optional<String> protectedPath(HttpServletRequest request) {
        if (!loginRateLimiter.isEnabled() || !HttpMethod.POST.matches(request.getMethod())) {
            return Optional.empty();
        }
        PathPatternRequestMatcher.Builder matchers = PathPatternRequestMatcher.withDefaults();
        return loginRateLimiter
            .protectedPaths()
            .stream()
            .filter(path -> matchers.matcher(path).matches(request))
            .findFirst();
    }

    /**
     * Chiave del client: l'indirizzo remoto della richiesta. Dietro reverse proxy va configurato
     * {@code server.forward-headers-strategy}, altrimenti tutti i client condividono l'indirizzo
     * del proxy (vedi {@code docs/sicurezza.md}).
     *
     * @param request la richiesta in arrivo
     * @return l'indirizzo, o {@code unknown} se manca: quei client condividono la soglia
     */
    private String clientId(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        return remoteAddr == null || remoteAddr.isBlank() ? UNKNOWN_CLIENT : remoteAddr;
    }

    /**
     * Scrive il {@code 429} con {@code Retry-After} e il corpo RFC 7807.
     *
     * @param response la risposta, non ancora iniziata
     * @param path il percorso configurato, non quello inviato dal client
     * @param retryAfter tempo che manca alla fine del blocco
     * @throws IOException se la risposta non si può scrivere, per esempio perché il client ha chiuso la connessione
     */
    private void rejectWithTooManyRequests(HttpServletResponse response, String path, Duration retryAfter) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(retryAfterSeconds(retryAfter)));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        // Corpo costruito a mano con soli valori noti (nessun input utente): niente da escapare.
        response.getWriter().write(
            """
            {"type":"%s","title":"Too Many Requests","status":%d,\
            "detail":"Too many authentication attempts, please try again later.","path":"%s"}""".formatted(
                ErrorConstants.TOO_MANY_REQUESTS_TYPE,
                HttpStatus.TOO_MANY_REQUESTS.value(),
                path
            )
        );
    }

    /**
     * {@code Retry-After} è in secondi interi: si arrotonda per eccesso, con un minimo di 1.
     *
     * @param retryAfter tempo che manca alla fine del blocco
     * @return i secondi da scrivere nell'header
     */
    private long retryAfterSeconds(Duration retryAfter) {
        return Math.max(1, (retryAfter.toMillis() + 999) / 1000);
    }
}
