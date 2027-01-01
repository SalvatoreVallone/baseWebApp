package com.basewebapp.web.externallogin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.net.URI;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;

/** Limite degli avvii e sua separazione da quello del login (B13): AC22. Ogni test usa un indirizzo suo. */
@TestPropertySource(
    properties = {
        "application.security.external-login.rate-limit.enabled=true",
        "application.security.account-rate-limit.enabled=true",
        "application.security.account-rate-limit.max-requests=3",
        "application.security.login-rate-limit.max-attempts=5",
    }
)
class ExternalLoginRateLimitIT extends AbstractExternalLoginIT {

    private static final String START = API + "/google/start";

    @Test
    void shouldLimitTheStarts() throws Exception {
        String client = "203.0.113.50";
        for (int i = 0; i < 30; i++) {
            assertThat(send(START, "{}", client).getStatus()).isEqualTo(200);
        }

        MockHttpServletResponse limited = send(START, "{}", client);

        assertThat(limited.getStatus()).isEqualTo(429);
        assertThat(Integer.parseInt(limited.getHeader(HttpHeaders.RETRY_AFTER))).isBetween(1, 600);
        assertThat(limited.getHeader(HttpHeaders.SET_COOKIE)).isNull();
        assertThat(attemptRepository.count()).isEqualTo(30);
        // Né un altro provider né un'altra forma del percorso aggirano il limite.
        assertThat(send(API + "/apple/start", "{}", client).getStatus()).isEqualTo(429);
        assertThat(send(API + "/%67oogle/start", "{}", client).getStatus()).isEqualTo(429);
        assertThat(send(START, "{}", "203.0.113.51").getStatus()).isEqualTo(200);
        assertThat(login(client)).isEqualTo(401);
    }

    /** Un avvio riuscito non azzera i login falliti. */
    @Test
    void shouldNotResetTheFailedLogins() throws Exception {
        String client = "203.0.113.52";
        for (int i = 0; i < 4; i++) {
            assertThat(login(client)).isEqualTo(401);
        }
        assertThat(send(START, "{}", client).getStatus()).isEqualTo(200);

        assertThat(login(client)).isEqualTo(401);
        assertThat(login(client)).isEqualTo(429);
    }

    /** La password chiesta per collegare e scollegare non si può provare all'infinito. */
    @Test
    void shouldLimitThePasswordAttemptsOfTheProfile() throws Exception {
        String client = "203.0.113.53";
        for (String action : new String[] { "link", "unlink", "link" }) {
            assertThat(send(IDENTITIES + "/google/" + action, passwordBody("guess"), client).getStatus()).isEqualTo(401);
        }

        assertThat(send(IDENTITIES + "/google/link", passwordBody("guess"), client).getStatus()).isEqualTo(429);
        assertThat(send(IDENTITIES + "/google/unlink", passwordBody("guess"), client).getStatus()).isEqualTo(429);
    }

    private int login(String client) throws Exception {
        return send("/api/authenticate", "{\"username\":\"external-nobody\",\"password\":\"wrong\"}", client).getStatus();
    }

    private MockHttpServletResponse send(String path, String body, String client) throws Exception {
        return mockMvc
            .perform(
                json(post(URI.create(path)), body).with(request -> {
                    request.setRemoteAddr(client);
                    return request;
                })
            )
            .andReturn()
            .getResponse();
    }
}
