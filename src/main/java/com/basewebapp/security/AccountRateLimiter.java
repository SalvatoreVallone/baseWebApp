package com.basewebapp.security;

import com.basewebapp.config.ApplicationProperties;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Rate limit di registrazione, reset e cambio della password (B11) e della creazione delegata degli utenti (B9c),
 * per client: frena l'invio di email a raffica, i tentativi sulla password attuale e la ricerca di login ed email
 * già usati.
 *
 * <p>Conta <em>ogni</em> richiesta, anche riuscita: il reset risponde sempre {@code 200} e un conteggio dei
 * soli fallimenti non scatterebbe mai. Il conteggio è separato da quello di {@link LoginRateLimiter}: chi
 * supera questo limite può ancora accedere. Ha gli stessi limiti noti (memoria per istanza, stesso indirizzo
 * dietro un NAT), vedi {@code docs/sicurezza.md} §4.1.</p>
 */
@Service
public class AccountRateLimiter {

    private static final String PATHS_PROPERTY = "application.security.account-rate-limit.paths";

    private final ApplicationProperties.Security.AccountRateLimit config;

    private final RequestWindows windows;

    // @Autowired esplicito: l'altro costruttore inietta il Clock nei test.
    @Autowired
    public AccountRateLimiter(ApplicationProperties applicationProperties) {
        this(applicationProperties, Clock.systemUTC());
    }

    AccountRateLimiter(ApplicationProperties applicationProperties, Clock clock) {
        this.config = applicationProperties.getSecurity().getAccountRateLimit();
        this.windows = new RequestWindows(clock);
        RateLimitPaths.validate(PATHS_PROPERTY, config.getPaths());
    }

    /**
     * I percorsi (metodo POST) da sottoporre a rate limit.
     *
     * @return una copia dei percorsi configurati, vuota se non ce ne sono o se il limite è spento
     */
    public List<String> protectedPaths() {
        return config.isEnabled() ? List.copyOf(RateLimitPaths.orEmpty(config.getPaths())) : List.of();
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
