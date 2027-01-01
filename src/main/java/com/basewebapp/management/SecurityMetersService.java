package com.basewebapp.management;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;

@Service
public class SecurityMetersService {

    public static final String INVALID_TOKENS_METER_NAME = "security.authentication.invalid-tokens";
    public static final String INVALID_TOKENS_METER_DESCRIPTION =
        "Indicates validation error count of the tokens presented by the clients.";
    public static final String INVALID_TOKENS_METER_BASE_UNIT = "errors";
    public static final String INVALID_TOKENS_METER_CAUSE_DIMENSION = "cause";

    public static final String RATE_LIMITED_LOGINS_METER_NAME = "security.authentication.rate-limited";
    public static final String RATE_LIMITED_LOGINS_METER_DESCRIPTION =
        "Indicates the count of login, registration and password requests rejected by the rate limiters.";
    public static final String RATE_LIMITED_LOGINS_METER_BASE_UNIT = "requests";

    public static final String EXTERNAL_LOGINS_METER_NAME = "security.authentication.external-logins";
    public static final String EXTERNAL_LOGINS_METER_DESCRIPTION = "Indicates the count of sign-ins with an external provider by outcome.";
    public static final String EXTERNAL_LOGINS_METER_BASE_UNIT = "attempts";
    public static final String EXTERNAL_LOGINS_METER_PROVIDER_DIMENSION = "provider";
    public static final String EXTERNAL_LOGINS_METER_OUTCOME_DIMENSION = "outcome";

    private final MeterRegistry registry;

    private final Counter tokenInvalidSignatureCounter;
    private final Counter tokenExpiredCounter;
    private final Counter tokenUnsupportedCounter;
    private final Counter tokenMalformedCounter;
    private final Counter rateLimitedLoginsCounter;

    public SecurityMetersService(MeterRegistry registry) {
        this.registry = registry;
        this.tokenInvalidSignatureCounter = invalidTokensCounterForCauseBuilder("invalid-signature").register(registry);
        this.tokenExpiredCounter = invalidTokensCounterForCauseBuilder("expired").register(registry);
        this.tokenUnsupportedCounter = invalidTokensCounterForCauseBuilder("unsupported").register(registry);
        this.tokenMalformedCounter = invalidTokensCounterForCauseBuilder("malformed").register(registry);
        this.rateLimitedLoginsCounter = Counter.builder(RATE_LIMITED_LOGINS_METER_NAME)
            .baseUnit(RATE_LIMITED_LOGINS_METER_BASE_UNIT)
            .description(RATE_LIMITED_LOGINS_METER_DESCRIPTION)
            .register(registry);
    }

    /**
     * Prepares the counter of the tokens rejected for one cause: same metric, different tag.
     *
     * @param cause the value of the {@code cause} tag.
     * @return the builder of the counter, still to be registered.
     */
    private Counter.Builder invalidTokensCounterForCauseBuilder(String cause) {
        return Counter.builder(INVALID_TOKENS_METER_NAME)
            .baseUnit(INVALID_TOKENS_METER_BASE_UNIT)
            .description(INVALID_TOKENS_METER_DESCRIPTION)
            .tag(INVALID_TOKENS_METER_CAUSE_DIMENSION, cause);
    }

    /** Counts a token whose signature does not match the key: forged, or signed with a previous key. */
    public void trackTokenInvalidSignature() {
        this.tokenInvalidSignatureCounter.increment();
    }

    /** Counts a token with a valid signature but past its expiration. */
    public void trackTokenExpired() {
        this.tokenExpiredCounter.increment();
    }

    /** Counts a token with an algorithm that is not accepted, such as {@code none} or {@code HS256}. */
    public void trackTokenUnsupported() {
        this.tokenUnsupportedCounter.increment();
    }

    /** Counts a text that cannot be read as a token. */
    public void trackTokenMalformed() {
        this.tokenMalformedCounter.increment();
    }

    /** Una richiesta di login (hardening B2b), di registrazione o sulla password (B11) respinta dal rate limit. */
    public void trackLoginRateLimited() {
        this.rateLimitedLoginsCounter.increment();
    }

    /**
     * Un accesso o un collegamento con un provider esterno (B13), contato quando se ne decide l'esito.
     *
     * @param provider identificatore di un provider attivo, mai un testo ricevuto dal client
     * @param outcome l'esito, uno di pochi valori fissi: con la causa precisa di un rifiuto, che la risposta non dice
     */
    public void trackExternalLogin(String provider, String outcome) {
        Counter.builder(EXTERNAL_LOGINS_METER_NAME)
            .baseUnit(EXTERNAL_LOGINS_METER_BASE_UNIT)
            .description(EXTERNAL_LOGINS_METER_DESCRIPTION)
            .tag(EXTERNAL_LOGINS_METER_PROVIDER_DIMENSION, provider)
            .tag(EXTERNAL_LOGINS_METER_OUTCOME_DIMENSION, outcome)
            .register(registry)
            .increment();
    }
}
