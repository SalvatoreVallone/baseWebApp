package com.basewebapp.web.filter;

import static org.assertj.core.api.Assertions.assertThat;

import com.basewebapp.config.ApplicationProperties;
import com.basewebapp.config.SecurityConfiguration;
import com.basewebapp.config.SecurityJwtConfiguration;
import com.basewebapp.config.WebConfigurer;
import com.basewebapp.management.SecurityMetersService;
import com.basewebapp.security.LoginRateLimiter;
import com.basewebapp.web.rest.AuthenticateController;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.tomcat.autoconfigure.servlet.TomcatServletWebServerAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.test.context.TestPropertySource;
import tech.jhipster.config.JHipsterProperties;

/**
 * Forward headers dietro reverse proxy (B4, AC3): server Tomcat reale su porta casuale con
 * {@code server.forward-headers-strategy=native}, come in {@code application-prod.yml}.
 *
 * <p>Le richieste partono dal loopback, che per Tomcat è un proxy fidato di default: il test simula
 * un reverse proxy sulla stessa macchina. Contesto "a fette" come
 * {@code AuthenticationIntegrationTest} (niente database): gira anche senza Docker.</p>
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "jhipster.security.authentication.jwt.base64-secret=fd54a45s65fds737b9aafcb3412e07ed99b267f33413274720ddbb7f6c5e64e9f14075f2d7ed041592f0b7657baf8",
        "server.forward-headers-strategy=native",
        "application.security.login-rate-limit.enabled=true",
        "application.security.login-rate-limit.max-attempts=" + ForwardedHeadersIT.MAX_ATTEMPTS,
        "application.security.login-rate-limit.window=5m",
    },
    classes = {
        JHipsterProperties.class,
        ApplicationProperties.class,
        WebConfigurer.class,
        SecurityConfiguration.class,
        SecurityJwtConfiguration.class,
        SecurityMetersService.class,
        LoginRateLimiter.class,
        AuthenticateController.class,
        ForwardedHeadersIT.TestBeansConfiguration.class,
    }
)
@ImportAutoConfiguration({
    TomcatServletWebServerAutoConfiguration.class,
    DispatcherServletAutoConfiguration.class,
    WebMvcAutoConfiguration.class,
    HttpMessageConvertersAutoConfiguration.class,
    JacksonAutoConfiguration.class,
    SecurityAutoConfiguration.class,
    SecurityFilterAutoConfiguration.class,
    ServletWebSecurityAutoConfiguration.class,
})
class ForwardedHeadersIT {

    static final int MAX_ATTEMPTS = 2;

    private static final String FAILED_LOGIN = "{\"username\":\"brute-force-victim\",\"password\":\"wrong password\"}";

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Test
    void shouldRateLimitByForwardedClientAddressFromTrustedProxy() throws Exception {
        for (int i = 0; i < MAX_ATTEMPTS; i++) {
            assertThat(failedLogin(port, "203.0.113.10").statusCode()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
        }

        HttpResponse<String> limited = failedLogin(port, "203.0.113.10");
        assertThat(limited.statusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(limited.headers().firstValue(HttpHeaders.RETRY_AFTER)).isPresent();

        // Un altro client dietro lo stesso proxy non è penalizzato: la chiave è l'IP inoltrato.
        assertThat(failedLogin(port, "203.0.113.20").statusCode()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
    }

    @Test
    void shouldSendHstsWhenTrustedProxyForwardsHttps() throws Exception {
        HttpResponse<String> overHttps = send(port, "203.0.113.30", "https");
        assertThat(overHttps.headers().firstValue("Strict-Transport-Security")).hasValue("max-age=31536000 ; includeSubDomains");

        HttpResponse<String> overHttp = send(port, "203.0.113.31", null);
        assertThat(overHttp.headers().firstValue("Strict-Transport-Security")).isEmpty();
    }

    /** Proxy fidati che escludono il loopback: gli header inoltrati dal client vanno ignorati. */
    @Nested
    @TestPropertySource(properties = "server.tomcat.remoteip.internal-proxies=10.0.0.0/8")
    class UntrustedProxy {

        @LocalServerPort
        private int nestedPort;

        @Test
        void shouldIgnoreForwardedForFromUntrustedPeer() throws Exception {
            // Ogni tentativo inventa un X-Forwarded-For diverso: la chiave resta l'indirizzo reale.
            for (int i = 0; i < MAX_ATTEMPTS; i++) {
                assertThat(failedLogin(nestedPort, "198.51.100." + i).statusCode()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
            }

            assertThat(failedLogin(nestedPort, "198.51.100.99").statusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        }

        @Test
        void shouldIgnoreForwardedProtoFromUntrustedPeer() throws Exception {
            HttpResponse<String> response = HTTP.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + nestedPort + "/api/authenticate"))
                    .header("X-Forwarded-Proto", "https")
                    .GET()
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );
            assertThat(response.headers().firstValue("Strict-Transport-Security")).isEmpty();
        }
    }

    private static HttpResponse<String> failedLogin(int port, String forwardedFor) throws IOException, InterruptedException {
        return send(port, forwardedFor, null);
    }

    private static HttpResponse<String> send(int port, String forwardedFor, String forwardedProto)
        throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/authenticate"))
            .header(HttpHeaders.CONTENT_TYPE, "application/json")
            .header("X-Forwarded-For", forwardedFor)
            .POST(HttpRequest.BodyPublishers.ofString(FAILED_LOGIN));
        if (forwardedProto != null) {
            request.header("X-Forwarded-Proto", forwardedProto);
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Collaboratori minimi senza database e senza actuator. */
    @Configuration(proxyBeanMethods = false)
    static class TestBeansConfiguration {

        /** Nessun utente: ogni login fallisce con credenziali errate (401). */
        @Bean
        UserDetailsService userDetailsService() {
            return new InMemoryUserDetailsManager();
        }

        /** Richiesto da {@link SecurityMetersService}. */
        @Bean
        MeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }
    }
}
