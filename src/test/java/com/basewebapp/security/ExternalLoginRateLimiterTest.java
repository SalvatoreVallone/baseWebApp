package com.basewebapp.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.basewebapp.config.ApplicationProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Unit test dell'{@link ExternalLoginRateLimiter} (B13), con l'orologio fermo. */
class ExternalLoginRateLimiterTest {

    private static final String CLIENT = "203.0.113.7";

    private final ApplicationProperties applicationProperties = new ApplicationProperties();

    private final ApplicationProperties.Security.ExternalLogin.RateLimit config = applicationProperties
        .getSecurity()
        .getExternalLogin()
        .getRateLimit();

    private ExternalLoginRateLimiter rateLimiter() {
        return new ExternalLoginRateLimiter(applicationProperties, Clock.fixed(Instant.parse("2027-01-01T10:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void shouldAllowThirtyStartsEveryTenMinutesByDefault() {
        ExternalLoginRateLimiter rateLimiter = rateLimiter();

        long allowed = IntStream.range(0, 500)
            .parallel()
            .filter(i -> rateLimiter.countRequest(CLIENT).isEmpty())
            .count();

        assertThat(allowed).isEqualTo(30);
        assertThat(rateLimiter.countRequest(CLIENT)).hasValue(Duration.ofMinutes(10));
        assertThat(rateLimiter.countRequest("198.51.100.4")).as("un altro client").isEmpty();
        assertThat(rateLimiter.protectedPaths()).containsExactly(ExternalLoginRateLimiter.START_PATH);
    }

    @Test
    void shouldNotCountNorProtectWhenDisabled() {
        config.setEnabled(false);
        config.setMaxRequests(0);

        assertThat(rateLimiter().countRequest(CLIENT)).isEmpty();
        assertThat(rateLimiter().protectedPaths()).isEmpty();
    }
}
