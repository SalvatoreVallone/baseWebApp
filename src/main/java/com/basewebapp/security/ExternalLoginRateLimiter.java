package com.basewebapp.security;

import com.basewebapp.config.ApplicationProperties;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Rate limit degli avvii di un accesso con un provider esterno (B13), per client: ogni avvio scrive una riga nel database
 * anche per un anonimo.
 *
 * <p>Il conteggio è solo suo. In quello di {@link LoginRateLimiter} un avvio riuscito azzererebbe i login falliti; in quello
 * di {@link AccountRateLimiter} toglierebbe tentativi a registrazione e password. Ha gli stessi limiti noti (memoria per
 * istanza, stesso indirizzo dietro un NAT), vedi {@code docs/sicurezza.md} §4.1.</p>
 */
@Service
public class ExternalLoginRateLimiter {

    /** Il percorso degli avvii (metodo POST), per qualunque provider. */
    public static final String START_PATH = "/api/v1/external-login/*/start";

    private final ApplicationProperties.Security.ExternalLogin.RateLimit config;

    private final RequestWindows windows;

    // @Autowired esplicito: l'altro costruttore inietta il Clock nei test.
    @Autowired
    public ExternalLoginRateLimiter(ApplicationProperties applicationProperties) {
        this(applicationProperties, Clock.systemUTC());
    }

    ExternalLoginRateLimiter(ApplicationProperties applicationProperties, Clock clock) {
        this.config = applicationProperties.getSecurity().getExternalLogin().getRateLimit();
        this.windows = new RequestWindows(clock);
    }

    /**
     * I percorsi (metodo POST) da sottoporre a rate limit.
     *
     * @return il solo {@link #START_PATH}, vuoto se il limite è spento
     */
    public List<String> protectedPaths() {
        return config.isEnabled() ? List.of(START_PATH) : List.of();
    }

    /**
     * Conta la richiesta e dice se va respinta. Conteggio e controllo sono un'operazione sola: molte richieste
     * insieme non superano la soglia. Quelle respinte si contano ma non prolungano l'attesa.
     *
     * @param clientId chiave del client (tipicamente il suo indirizzo IP)
     * @return vuoto se la richiesta è consentita, altrimenti il tempo da esporre come {@code Retry-After}
     */
    public Optional<Duration> countRequest(String clientId) {
        if (!config.isEnabled()) {
            return Optional.empty();
        }
        int count = windows.increment(clientId, config.getWindow(), config.getMaxTrackedClients());
        return count <= config.getMaxRequests()
            ? Optional.empty()
            : windows.retryAfter(clientId, config.getMaxRequests(), config.getWindow());
    }
}
