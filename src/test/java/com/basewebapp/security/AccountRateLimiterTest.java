package com.basewebapp.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.basewebapp.config.ApplicationProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Import;
import org.springframework.web.util.pattern.PatternParseException;

/** Unit test dell'{@link AccountRateLimiter} e dei percorsi configurati (B11), con l'orologio fermo o spostato a mano. */
class AccountRateLimiterTest {

    private static final String CLIENT = "203.0.113.7";

    private static final Instant START = Instant.parse("2026-12-28T10:00:00Z");

    private ApplicationProperties applicationProperties;

    private ApplicationProperties.Security.AccountRateLimit config;

    @BeforeEach
    void setup() {
        applicationProperties = new ApplicationProperties();
        config = applicationProperties.getSecurity().getAccountRateLimit();
    }

    @Test
    void shouldAllowTenRequestsEveryTenMinutesByDefault() {
        AccountRateLimiter rateLimiter = new AccountRateLimiter(applicationProperties, Clock.fixed(START, ZoneOffset.UTC));

        for (int i = 0; i < 10; i++) {
            assertThat(rateLimiter.countRequest(CLIENT)).isEmpty();
        }

        assertThat(rateLimiter.countRequest(CLIENT)).hasValue(Duration.ofMinutes(10));
        assertThat(rateLimiter.countRequest("198.51.100.4")).as("un altro client").isEmpty();
    }

    @Test
    void shouldNotExtendTheWaitWithTheRejectedRequests() {
        config.setMaxRequests(1);
        TickingClock clock = new TickingClock();
        AccountRateLimiter rateLimiter = new AccountRateLimiter(applicationProperties, clock);
        rateLimiter.countRequest(CLIENT);

        clock.now = START.plus(Duration.ofMinutes(9));
        assertThat(rateLimiter.countRequest(CLIENT)).hasValue(Duration.ofMinutes(1));

        clock.now = START.plus(Duration.ofMinutes(10));
        assertThat(rateLimiter.countRequest(CLIENT)).isEmpty();
    }

    @Test
    void shouldNotLetParallelRequestsBeyondTheThreshold() {
        AccountRateLimiter rateLimiter = new AccountRateLimiter(applicationProperties, Clock.fixed(START, ZoneOffset.UTC));

        long allowed = IntStream.range(0, 500)
            .parallel()
            .filter(i -> rateLimiter.countRequest(CLIENT).isEmpty())
            .count();

        assertThat(allowed).isEqualTo(10);
    }

    @Test
    void shouldNotCountNorProtectWhenDisabled() {
        config.setEnabled(false);
        config.setMaxRequests(1);
        AccountRateLimiter rateLimiter = new AccountRateLimiter(applicationProperties, Clock.fixed(START, ZoneOffset.UTC));

        assertThat(rateLimiter.countRequest(CLIENT)).isEmpty();
        assertThat(rateLimiter.countRequest(CLIENT)).isEmpty();
        assertThat(rateLimiter.protectedPaths()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({ "login-rate-limit,api/other", "account-rate-limit,api/other", "login-rate-limit,/api/{a", "account-rate-limit,/api/{a" })
    void shouldNotStartWithAnInvalidPath(String limit, String path) {
        String property = "application.security." + limit + ".paths";

        new ApplicationContextRunner()
            .withUserConfiguration(RateLimiters.class)
            .withPropertyValues(property + "=/api/authenticate," + path)
            .run(context ->
                assertThat(context)
                    .getFailure()
                    .hasStackTraceContaining("Invalid path '" + path + "' in " + property)
                    // Con questa causa Spring Boot mostra solo il motivo, senza la proprietà.
                    .satisfies(failure -> assertThat(ExceptionUtils.indexOfType(failure, PatternParseException.class)).isNegative())
            );
    }

    @Test
    void shouldRejectAnEmptyPath() {
        config.setPaths(Arrays.asList("/api/register", null));

        assertThatThrownBy(() -> new AccountRateLimiter(applicationProperties))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Empty path in application.security.account-rate-limit.paths");
    }

    @Test
    void shouldAcceptAMissingListOfPaths() {
        config.setPaths(null);
        applicationProperties.getSecurity().getLoginRateLimit().setPaths(null);

        assertThat(new AccountRateLimiter(applicationProperties).protectedPaths()).isEmpty();
        assertThat(new LoginRateLimiter(applicationProperties).protectedPaths()).isEmpty();
    }

    /** Un percorso in entrambi gli elenchi segue solo il limite nuovo, anche se è spento. */
    @Test
    void shouldExcludeTheAccountPathsFromTheLoginLimit() {
        config.setEnabled(false);
        applicationProperties.getSecurity().getLoginRateLimit().setPaths(List.of("/api/authenticate", "/api/account/reset-password/init"));

        assertThat(new LoginRateLimiter(applicationProperties).protectedPaths()).containsExactly("/api/authenticate");
    }

    @EnableConfigurationProperties(ApplicationProperties.class)
    @Import({ LoginRateLimiter.class, AccountRateLimiter.class })
    static class RateLimiters {}

    /** Orologio da spostare a mano. */
    private static final class TickingClock extends Clock {

        private Instant now = START;

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
