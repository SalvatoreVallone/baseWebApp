package com.basewebapp.web.filter;

import com.basewebapp.management.SecurityMetersService;
import com.basewebapp.web.rest.errors.ErrorConstants;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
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
 * Parte comune ai filtri di rate limit: quale percorso è protetto, chi è il client e la risposta {@code 429}.
 * Che cosa si conta lo decide la sottoclasse.
 */
abstract class AbstractRateLimitFilter extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(AbstractRateLimitFilter.class);

    private static final String UNKNOWN_CLIENT = "unknown";

    private final SecurityMetersService securityMetersService;

    AbstractRateLimitFilter(SecurityMetersService securityMetersService) {
        this.securityMetersService = securityMetersService;
    }

    /**
     * Il percorso configurato che questa richiesta colpisce, confrontato decodificato.
     *
     * @param request la richiesta in arrivo
     * @param paths i percorsi protetti
     * @return il percorso; vuoto se non è fra quelli protetti o se il metodo non è POST
     */
    protected Optional<String> protectedPath(HttpServletRequest request, List<String> paths) {
        if (!HttpMethod.POST.matches(request.getMethod())) {
            return Optional.empty();
        }
        PathPatternRequestMatcher.Builder matchers = PathPatternRequestMatcher.withDefaults();
        return paths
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
    protected String clientId(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        return remoteAddr == null || remoteAddr.isBlank() ? UNKNOWN_CLIENT : remoteAddr;
    }

    /**
     * Respinge la richiesta: metrica, log e {@code 429} con {@code Retry-After} e corpo RFC 7807.
     *
     * @param response la risposta, non ancora iniziata
     * @param clientId chiave del client, per il log
     * @param path il percorso configurato, non quello inviato dal client
     * @param retryAfter tempo che manca alla fine del blocco
     * @param detail spiegazione per il client, un testo fisso
     * @throws IOException se la risposta non si può scrivere, per esempio perché il client ha chiuso la connessione
     */
    protected void reject(
        HttpServletResponse response,
        String clientId,
        String path,
        Duration retryAfter,
        String detail
    ) throws IOException {
        securityMetersService.trackLoginRateLimited();
        LOG.warn("Rate limit exceeded by client {} on {}: request rejected", clientId, path);
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(retryAfterSeconds(retryAfter)));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        // Corpo costruito a mano con soli valori noti (nessun input utente): niente da escapare.
        response.getWriter().write(
            """
            {"type":"%s","title":"Too Many Requests","status":%d,\
            "detail":"%s","path":"%s","message":"error.http.429"}""".formatted(
                ErrorConstants.TOO_MANY_REQUESTS_TYPE,
                HttpStatus.TOO_MANY_REQUESTS.value(),
                detail,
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
    private static long retryAfterSeconds(Duration retryAfter) {
        return Math.max(1, (retryAfter.toMillis() + 999) / 1000);
    }
}
