package com.basewebapp.security;

import com.basewebapp.config.ApplicationProperties;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Rate limit dei tentativi di autenticazione falliti, per client (hardening B2b).
 *
 * <p>Conta i tentativi <em>falliti</em> in una finestra temporale a lunghezza fissa: superata la
 * soglia, il client resta bloccato fino alla scadenza della finestra. Un'autenticazione riuscita
 * azzera il contatore, così un utente legittimo non viene mai penalizzato dai propri accessi.</p>
 *
 * <p><strong>Limiti noti</strong> (volutamente accettati, vedi {@code docs/sicurezza.md}):</p>
 * <ul>
 *   <li>Stato <strong>in memoria</strong>: il conteggio è per-istanza e si perde al restart. Con più
 *       istanze dietro load balancer la soglia effettiva si moltiplica: in quello scenario va
 *       applicato un rate limit anche al reverse proxy o uno store condiviso.</li>
 *   <li>La chiave è l'<strong>indirizzo del client</strong>: client dietro lo stesso NAT condividono
 *       la soglia, e dietro reverse proxy serve {@code server.forward-headers-strategy} perché
 *       l'indirizzo visto non sia quello del proxy.</li>
 *   <li>Il tetto {@code max-tracked-clients} protegge l'heap, ma sotto flood di chiavi diverse può
 *       far evacuare anticipatamente finestre attive.</li>
 * </ul>
 */
@Service
public class LoginRateLimiter {

    private static final String PATHS_PROPERTY = "application.security.login-rate-limit.paths";

    private final ApplicationProperties.Security.LoginRateLimit config;

    private final ApplicationProperties.Security.AccountRateLimit accountConfig;

    private final RequestWindows windows;

    // @Autowired esplicito: la classe ha due costruttori (l'altro inietta il Clock nei test) e
    // senza annotazione Spring non saprebbe quale usare.
    @Autowired
    public LoginRateLimiter(ApplicationProperties applicationProperties) {
        this(applicationProperties, Clock.systemUTC());
    }

    LoginRateLimiter(ApplicationProperties applicationProperties, Clock clock) {
        this.config = applicationProperties.getSecurity().getLoginRateLimit();
        this.accountConfig = applicationProperties.getSecurity().getAccountRateLimit();
        this.windows = new RequestWindows(clock);
        RateLimitPaths.validate(PATHS_PROPERTY, config.getPaths());
    }

    /**
     * Se il rate limit è attivo.
     *
     * @return vero se è attivo; se è spento nessun tentativo si conta e nessun client si blocca
     */
    public boolean isEnabled() {
        return config.isEnabled();
    }

    /**
     * I percorsi (metodo POST) da sottoporre a rate limit. Quelli di {@link AccountRateLimiter} sono esclusi, anche
     * se quel limite è spento (B11): il reset della password risponde sempre {@code 200} e azzererebbe il
     * conteggio dei login falliti.
     *
     * @return i percorsi configurati, vuoto se non ce ne sono
     */
    public List<String> protectedPaths() {
        List<String> accountPaths = RateLimitPaths.orEmpty(accountConfig.getPaths());
        return RateLimitPaths.orEmpty(config.getPaths())
            .stream()
            .filter(path -> !accountPaths.contains(path))
            .toList();
    }

    /**
     * Quanto il client deve attendere prima di poter ritentare.
     *
     * @param clientId chiave del client (tipicamente il suo indirizzo IP)
     * @return {@link Optional#empty()} se la richiesta è consentita, altrimenti il tempo residuo
     *         della finestra da esporre come {@code Retry-After}
     */
    public Optional<Duration> retryAfter(String clientId) {
        return config.isEnabled() ? windows.retryAfter(clientId, config.getMaxAttempts(), config.getWindow()) : Optional.empty();
    }

    /**
     * Registra un tentativo di autenticazione fallito per il client. Il primo, o il primo dopo la scadenza,
     * apre una finestra nuova; i successivi non la prolungano. Se il rate limit è spento non fa nulla.
     *
     * @param clientId chiave del client, la stessa di {@link #retryAfter}
     */
    public void recordFailure(String clientId) {
        if (config.isEnabled()) {
            windows.increment(clientId, config.getWindow(), config.getMaxTrackedClients());
        }
    }

    /**
     * Azzera il conteggio del client, dopo un'autenticazione riuscita.
     *
     * @param clientId chiave del client, la stessa di {@link #retryAfter}
     */
    public void reset(String clientId) {
        windows.reset(clientId);
    }

    /**
     * Numero di client attualmente tracciati (diagnostica e test).
     *
     * @return il numero, comprese le finestre scadute e non ancora rimosse
     */
    int trackedClients() {
        return windows.size();
    }
}
