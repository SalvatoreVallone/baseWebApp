package com.basewebapp.web.externallogin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.basewebapp.IntegrationTest;
import com.basewebapp.domain.Authority;
import com.basewebapp.domain.User;
import com.basewebapp.repository.ExternalLoginAttemptRepository;
import com.basewebapp.repository.UserExternalIdentityRepository;
import com.basewebapp.repository.UserRepository;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.service.UserService;
import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jwt.JWTClaimsSet;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.http.Cookie;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.UriComponentsBuilder;

/** Parte comune agli IT dell'accesso con un provider esterno (B13): Google acceso, con il {@link FakeOidcProvider}. */
@AutoConfigureMockMvc
@IntegrationTest
@Import(FakeOidcProviderConfiguration.class)
@TestPropertySource(
    properties = {
        "application.security.external-login.google.client-id=" + FakeOidcProvider.CLIENT_ID,
        "application.security.external-login.google.client-secret=" + FakeOidcProvider.CLIENT_SECRET,
        "application.security.external-login.rate-limit.enabled=false",
        "jhipster.security.authentication.jwt.token-validity-in-seconds-for-remember-me=2592000",
        "spring.datasource.hikari.maximum-pool-size=8",
    }
)
abstract class AbstractExternalLoginIT {

    static final String PASSWORD = "external-password";

    static final String EMAIL_DOMAIN = "@external.example";

    static final String API = "/api/v1/external-login";

    static final String IDENTITIES = "/api/v1/external-identities";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    UserRepository userRepository;

    @Autowired
    UserService userService;

    @Autowired
    UserExternalIdentityRepository identityRepository;

    @Autowired
    ExternalLoginAttemptRepository attemptRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private MeterRegistry meterRegistry;

    @Autowired
    TransactionTemplate transactionTemplate;

    final FakeOidcProvider provider = FakeOidcProvider.INSTANCE;

    /** Una modifica diretta, confermata subito: il pool ha l'auto-commit spento. */
    void sql(String statement, Object... arguments) {
        transactionTemplate.executeWithoutResult(status -> jdbcTemplate.update(statement, arguments));
    }

    @BeforeEach
    @AfterEach
    void clean() {
        provider.reset();
        attemptRepository.deleteAllInBatch();
        jdbcTemplate
            .queryForList("select login from jhi_user where email like ?", String.class, "%" + EMAIL_DOMAIN)
            .forEach(userService::deleteUser);
    }

    /** Un browser: conserva il cookie fra una richiesta e l'altra. */
    final class Browser {

        private final MockMvc target;

        Cookie cookie;

        Browser() {
            this(mockMvc);
        }

        Browser(MockMvc target) {
            this.target = target;
        }

        /** Lo stesso browser, con le richieste che arrivano a un'altra istanza. */
        Browser movedTo(MockMvc otherInstance) {
            Browser moved = new Browser(otherInstance);
            moved.cookie = cookie;
            return moved;
        }

        String start() throws Exception {
            return start("{}");
        }

        String start(String body) throws Exception {
            return authorizationUrl(send(json(post(API + "/google/start"), body)));
        }

        String startLink(String token, String password) throws Exception {
            return authorizationUrl(link(token, password));
        }

        MockHttpServletResponse link(String token, String password) throws Exception {
            return send(
                json(post(IDENTITIES + "/google/link"), passwordBody(password)).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            );
        }

        private String authorizationUrl(MockHttpServletResponse response) throws Exception {
            assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
            return JsonPath.read(response.getContentAsString(), "$.authorizationUrl");
        }

        /** La persona sceglie l'account e il provider la rimanda all'app. */
        MockHttpServletResponse comeBack(String authorizationUrl, JWTClaimsSet person) throws Exception {
            return comeBack(Map.of("code", provider.authorize(authorizationUrl, person), "state", state(authorizationUrl)));
        }

        MockHttpServletResponse comeBack(Map<String, String> parameters) throws Exception {
            var uri = UriComponentsBuilder.fromPath(API + "/google/callback");
            parameters.forEach(uri::queryParam);
            MockHttpServletResponse response = send(get(URI.create(uri.encode().toUriString())));
            assertThat(response.getStatus()).isEqualTo(302);
            assertThat(response.getHeader(HttpHeaders.LOCATION)).isEqualTo("/login/external");
            assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).isNull();
            return response;
        }

        MockHttpServletResponse complete() throws Exception {
            return send(json(post(API + "/complete"), "{}"));
        }

        /** L'utente entrato con questo token conferma il collegamento; senza token, nessuno è entrato. */
        MockHttpServletResponse completeLink(String token) throws Exception {
            MockHttpServletRequestBuilder request = json(post(IDENTITIES + "/link/complete"), "{}");
            return send(token == null ? request : request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
        }

        /** Tutto il giro, dal pulsante all'esito. */
        MockHttpServletResponse signIn(JWTClaimsSet person) throws Exception {
            comeBack(start(), person);
            return complete();
        }

        MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
            if (cookie != null) {
                request.cookie(cookie);
            }
            MockHttpServletResponse response = target.perform(request).andReturn().getResponse();
            Stream.of(response.getCookies())
                .filter(received -> received.getName().equals(ExternalLoginCookie.PLAIN_NAME))
                .forEach(received -> cookie = received.getMaxAge() == 0 ? null : new Cookie(received.getName(), received.getValue()));
            return response;
        }
    }

    static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    static String passwordBody(String password) {
        return "{\"password\":\"" + password + "\"}";
    }

    static String state(String authorizationUrl) {
        return parameters(authorizationUrl).get("state");
    }

    static Map<String, String> parameters(String authorizationUrl) {
        return FakeOidcProvider.parameters(URI.create(authorizationUrl).getRawQuery());
    }

    static JWTClaimsSet person(String subject) {
        return new JWTClaimsSet.Builder().subject(subject).build();
    }

    static JWTClaimsSet person(String subject, String email) {
        return new JWTClaimsSet.Builder(person(subject))
            .claim("email", email)
            .claim("email_verified", true)
            .claim("given_name", "Ada")
            .claim("family_name", "Lovelace")
            .build();
    }

    User createUser(String login, String... authorities) {
        User user = new User();
        user.setLogin(login);
        user.setEmail(login + EMAIL_DOMAIN);
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setActivated(true);
        Set<Authority> roles = Stream.of(authorities.length == 0 ? new String[] { AuthoritiesConstants.USER } : authorities)
            .map(name -> new Authority().name(name))
            .collect(Collectors.toSet());
        user.setAuthorities(roles);
        return userRepository.saveAndFlush(user);
    }

    /** Un utente con l'identità già collegata, passando da tutto il flusso. */
    User createLinkedUser(String login, String subject) throws Exception {
        User user = createUser(login);
        Browser browser = new Browser();
        String token = loginWithPassword(login);
        browser.comeBack(browser.startLink(token, PASSWORD), person(subject));
        MockHttpServletResponse response = browser.completeLink(token);
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        return user;
    }

    String loginWithPassword(String login) throws Exception {
        String body = "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(login, PASSWORD);
        MockHttpServletResponse response = mockMvc
            .perform(json(post("/api/authenticate"), body))
            .andReturn()
            .getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        return idToken(response);
    }

    static String idToken(MockHttpServletResponse response) throws Exception {
        return JsonPath.read(response.getContentAsString(), "$.id_token");
    }

    /** Il login dell'utente di un token, chiesto all'app. */
    String currentLogin(String token) throws Exception {
        MockHttpServletResponse response = mockMvc
            .perform(get("/api/account").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andReturn()
            .getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        return JsonPath.read(response.getContentAsString(), "$.login");
    }

    static void assertSignedIn(MockHttpServletResponse response) throws Exception {
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        assertThat(JsonPath.<String>read(response.getContentAsString(), "$.outcome")).isEqualTo("SIGNED_IN");
    }

    static void assertLinkPending(MockHttpServletResponse response) throws Exception {
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        assertThat(response.getContentAsString()).isEqualTo("{\"outcome\":\"LINK_PENDING\",\"provider\":\"google\"}");
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).isNull();
    }

    static void assertProblem(MockHttpServletResponse response, int status, String message) throws Exception {
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(status);
        assertThat(response.getContentType()).startsWith(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        assertThat(JsonPath.<String>read(response.getContentAsString(), "$.message")).isEqualTo(message);
        assertThat(JsonPath.<String>read(response.getContentAsString(), "$.type")).endsWith("/external-login");
        assertThat(response.getContentAsString()).doesNotContain("id_token");
    }

    /** Aspetta che una transazione del database sia ferma su un lock di un'altra. */
    void awaitBlockedTransaction() {
        String waiting = "select count(*) from pg_stat_activity where datname = current_database() and wait_event_type = 'Lock'";
        await()
            .atMost(Duration.ofSeconds(10))
            .until(() -> jdbcTemplate.queryForObject(waiting, Integer.class) > 0);
    }

    List<String> usersWithEmail(String email) {
        return jdbcTemplate.queryForList("select login from jhi_user where lower(email) = lower(?)", String.class, email);
    }

    int countUsers() {
        return jdbcTemplate.queryForObject("select count(*) from jhi_user", Integer.class);
    }

    double counted(String outcome) {
        Counter counter = meterRegistry
            .find("security.authentication.external-logins")
            .tag("provider", "google")
            .tag("outcome", outcome)
            .counter();
        return counter == null ? 0 : counter.count();
    }
}
