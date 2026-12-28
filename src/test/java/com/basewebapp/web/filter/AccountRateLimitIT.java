package com.basewebapp.web.filter;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.basewebapp.IntegrationTest;
import com.basewebapp.domain.User;
import com.basewebapp.repository.UserRepository;
import com.basewebapp.service.UserService;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.net.URI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Integration test del rate limit di registrazione, reset e cambio password (B11), con il reset anche fra i
 * percorsi del login, come consigliava la documentazione. Ogni test usa un indirizzo suo: i conteggi restano in memoria.
 */
@AutoConfigureMockMvc
@IntegrationTest
@TestPropertySource(
    properties = {
        "application.security.account-rate-limit.enabled=true",
        "application.security.account-rate-limit.max-requests=" + AccountRateLimitIT.MAX_REQUESTS,
        "application.security.login-rate-limit.max-attempts=" + AccountRateLimitIT.MAX_REQUESTS,
        "application.security.login-rate-limit.paths=/api/authenticate,/api/account/reset-password/init",
        "application.security.password-reset-interval=0",
    }
)
class AccountRateLimitIT {

    static final int MAX_REQUESTS = 4;

    private static final String LOGIN = "account-rate-limit";

    private static final String EMAIL = LOGIN + "@example.com";

    private static final String RESET_INIT = "/api/account/reset-password/init";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private JavaMailSender javaMailSender;

    @BeforeEach
    void setup() {
        when(javaMailSender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage((Session) null));
        User user = new User();
        user.setLogin(LOGIN);
        user.setEmail(EMAIL);
        user.setPassword(passwordEncoder.encode("password"));
        user.setActivated(true);
        userRepository.saveAndFlush(user);
    }

    @AfterEach
    void cleanup() {
        userService.deleteUser(LOGIN);
    }

    @Test
    void shouldLimitSuccessfulRequestsToo() throws Exception {
        String client = "203.0.113.1";
        for (int i = 0; i < MAX_REQUESTS; i++) {
            send(RESET_INIT, EMAIL, client).andExpect(status().isOk());
        }
        verify(javaMailSender, times(MAX_REQUESTS)).send(any(MimeMessage.class));

        expectTooManyRequests(send(RESET_INIT, EMAIL, client), RESET_INIT);
        verify(javaMailSender, times(MAX_REQUESTS)).send(any(MimeMessage.class));

        login("password", client).andExpect(status().isOk());
        send(RESET_INIT, EMAIL, "203.0.113.2").andExpect(status().isOk());
    }

    @Test
    void shouldCountEveryPathTogether() throws Exception {
        String client = "203.0.113.3";
        send(RESET_INIT, "nobody@example.com", client).andExpect(status().isOk());
        send("/api/register", "{}", client).andExpect(status().isBadRequest());
        send("/api/account/reset-password/finish", "{}", client).andExpect(status().isBadRequest());
        send("/api/account/change-password", "{}", client).andExpect(status().isUnauthorized());

        String registration = "{\"login\":\"rate-limited\",\"email\":\"rate-limited@example.com\",\"password\":\"password\"}";
        expectTooManyRequests(send("/api/register", registration, client), "/api/register");
        expectTooManyRequests(send(RESET_INIT, EMAIL, client), RESET_INIT);
        expectTooManyRequests(send("/api/account/reset-password/finish", "{}", client), "/api/account/reset-password/finish");
        expectTooManyRequests(send("/api/account/change-password", "{}", client), "/api/account/change-password");
        // La forma codificata raggiunge lo stesso endpoint: non deve aggirare il limite.
        expectTooManyRequests(send("/api/%72egister", registration, client), "/api/register");

        verify(javaMailSender, never()).send(any(MimeMessage.class));
        login("password", client).andExpect(status().isOk());
    }

    /** B9c: ogni creazione può mandare un'email e dice se un login è già usato. */
    @Test
    void shouldLimitTheDelegatedCreationOfUsers() throws Exception {
        String client = "203.0.113.5";
        for (int i = 0; i < MAX_REQUESTS; i++) {
            send("/api/v1/managed-users", "{}", client).andExpect(status().isUnauthorized());
        }

        expectTooManyRequests(send("/api/v1/managed-users", "{}", client), "/api/v1/managed-users");
    }

    /** Prima, ogni reset (sempre 200) azzerava i login falliti e il blocco non scattava mai. */
    @Test
    void shouldStillLimitTheLoginAlternatedWithTheReset() throws Exception {
        String client = "203.0.113.4";
        for (int i = 0; i < MAX_REQUESTS; i++) {
            login("wrong password", client).andExpect(status().isUnauthorized());
            send(RESET_INIT, "nobody@example.com", client).andExpect(status().isOk());
        }

        login("wrong password", client).andExpect(status().isTooManyRequests());
    }

    private ResultActions login(String password, String client) throws Exception {
        return send("/api/authenticate", "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(LOGIN, password), client);
    }

    private ResultActions send(String path, String body, String client) throws Exception {
        return mockMvc.perform(
            post(URI.create(path))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .with(request -> {
                    request.setRemoteAddr(client);
                    return request;
                })
        );
    }

    private static void expectTooManyRequests(ResultActions result, String path) throws Exception {
        result
            .andExpect(status().isTooManyRequests())
            .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.message").value("error.http.429"))
            .andExpect(jsonPath("$.path").value(path));
    }
}
