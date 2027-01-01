package com.basewebapp.web.externallogin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.basewebapp.domain.ExternalLoginAttempt;
import com.basewebapp.security.AuthoritiesConstants;
import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Accesso con un provider esterno, dal pulsante al token dell'app (B13): AC3–AC8, AC10, AC11, AC13, AC16.
 */
class ExternalLoginFlowIT extends AbstractExternalLoginIT {

    private static final String SUBJECT = "1029384756";

    @Autowired
    private DataSource dataSource;

    /** AC3. */
    @Test
    void shouldListTheProviderWithoutCredentials() throws Exception {
        MockHttpServletResponse response = mockMvc
            .perform(get(API + "/providers"))
            .andReturn()
            .getResponse();

        assertThat(response.getContentAsString()).isEqualTo("[{\"id\":\"google\"}]");
        // Un token scaduto allegato dal frontend non blocca l'accesso.
        for (var request : List.of(get(API + "/providers"), json(post(API + "/google/start"), "{}"), json(post(API + "/complete"), "{}"))) {
            int status = mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer old")).andReturn().getResponse().getStatus();
            assertThat(status).isNotEqualTo(401);
        }
    }

    /** AC4. */
    @Test
    void shouldStartWithStateNoncePkceAndACookie() throws Exception {
        MockHttpServletResponse response = mockMvc
            .perform(json(post(API + "/google/start"), "{}"))
            .andReturn()
            .getResponse();

        String cookie = response.getHeader(HttpHeaders.SET_COOKIE);
        assertThat(cookie).contains("HttpOnly", "SameSite=Lax", "Path=/;", "Max-Age=600").doesNotContain("Secure", "Domain");
        String ticket = response.getCookie("external-login").getValue();
        // 32 byte in Base64 senza riempimento.
        assertThat(ticket).hasSize(43);
        ExternalLoginAttempt attempt = attemptRepository.findAll().getFirst();
        assertThat(attempt.getTicketHash()).hasSize(64).isNotEqualTo(ticket);
        assertThat(attempt.getExpiresAt()).isCloseTo(Instant.now().plus(Duration.ofMinutes(10)), within(30, ChronoUnit.SECONDS));
        assertThat(jdbcTemplate.queryForList("select * from external_login_attempt").toString()).doesNotContain(ticket);

        String url = JsonPath.read(response.getContentAsString(), "$.authorizationUrl");
        assertThat(url).startsWith("https://accounts.google.com/o/oauth2/v2/auth?");
        assertThat(parameters(url))
            .containsEntry("response_type", "code")
            .containsEntry("client_id", FakeOidcProvider.CLIENT_ID)
            .containsEntry("state", attempt.getState())
            .containsEntry("code_challenge_method", "S256")
            .containsEntry("prompt", "select_account")
            .containsEntry("redirect_uri", "http://localhost/api/v1/external-login/google/callback")
            .containsKeys("nonce", "code_challenge");
        assertThat(parameters(url).get("scope").split(" ")).containsExactlyInAnyOrder("openid", "email", "profile");
        // Al provider va solo l'impronta del nonce e del verificatore.
        assertThat(url).doesNotContain(attempt.getNonce(), attempt.getCodeVerifier(), FakeOidcProvider.CLIENT_SECRET);
    }

    /** AC5. */
    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void shouldSignInALinkedUser(boolean rememberMe) throws Exception {
        createLinkedUser("external-linked", SUBJECT);
        double signedIn = counted("signed-in");
        Browser browser = new Browser();
        MockHttpServletResponse callback = browser.comeBack(
            browser.start("{\"rememberMe\":" + rememberMe + ",\"langKey\":\"it\"}"),
            person(SUBJECT)
        );
        Cookie cookie = browser.cookie;
        MockHttpServletResponse response = browser.complete();

        assertSignedIn(response);
        String token = idToken(response);
        assertThat(currentLogin(token)).isEqualTo("external-linked");
        var claims = SignedJWT.parse(token).getJWTClaimsSet();
        assertThat(Duration.between(claims.getIssueTime().toInstant(), claims.getExpirationTime().toInstant())).isEqualTo(
            rememberMe ? Duration.ofDays(30) : Duration.ofHours(24)
        );
        assertThat(claims.getStringClaim("auth")).isEqualTo(AuthoritiesConstants.USER);
        assertThat(response.getContentAsString())
            .contains("\"rememberMe\":" + rememberMe)
            .doesNotContain("provider");
        assertThat(cookie.getValue()).isNotEqualTo(token);
        assertThat(callback.getContentAsString()).isEmpty();
        // Il cookie viene tolto, e con lui ogni traccia del tentativo.
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).contains("external-login=;", "Max-Age=0", "HttpOnly", "Path=/");
        assertThat(attemptRepository.count()).isZero();
        assertThat(counted("signed-in")).isEqualTo(signedIn + 1);
    }

    /** Il ritorno ha gli stessi header della catena principale, tranne Referrer-Policy, e non apre sessioni. */
    @Test
    void shouldSendTheSecurityHeadersOnTheReturn() throws Exception {
        Browser browser = new Browser();
        MockHttpServletResponse callback = browser.comeBack(browser.start(), person(SUBJECT));
        MockHttpServletResponse main = mockMvc
            .perform(get(API + "/providers"))
            .andReturn()
            .getResponse();

        for (String name : List.of(
            "Content-Security-Policy",
            "X-Frame-Options",
            "Permissions-Policy",
            "X-Content-Type-Options",
            "Cache-Control"
        )) {
            assertThat(callback.getHeader(name)).as(name).isNotBlank().isEqualTo(main.getHeader(name));
        }
        assertThat(callback.getHeader("Referrer-Policy")).isEqualTo("no-referrer");
        assertThat(main.getHeader("Referrer-Policy")).isEqualTo("strict-origin-when-cross-origin");
    }

    /** AC6: senza cookie, con quello di un altro tentativo, con un altro {@code state}, scaduto. */
    @Test
    void shouldRefuseAReturnThatDoesNotBelongToTheBrowser() throws Exception {
        Browser victim = new Browser();
        String victimUrl = victim.start();
        Browser attacker = new Browser();
        String attackerUrl = attacker.start();
        String attackerCode = provider.authorize(attackerUrl, person("attacker"));
        double expired = counted("expired");

        Browser withoutCookie = new Browser();
        withoutCookie.comeBack(Map.of("code", attackerCode, "state", state(attackerUrl)));
        assertProblem(withoutCookie.complete(), 400, "error.externalLoginExpired");

        victim.comeBack(Map.of("code", attackerCode, "state", state(attackerUrl)));
        victim.comeBack(Map.of("code", attackerCode, "state", "made-up"));
        victim.comeBack(Map.of("code", attackerCode));
        victim.comeBack(Map.of("state", state(victimUrl)));
        MockHttpServletResponse early = victim.complete();
        assertProblem(early, 400, "error.externalLoginExpired");
        assertThat(early.getHeader(HttpHeaders.SET_COOKIE)).isNull();
        assertThat(provider.requests()).isZero();
        assertThat(counted("expired")).isEqualTo(expired + 5);

        // Il tentativo della vittima è ancora buono.
        victim.comeBack(victimUrl, person(SUBJECT, "ada" + EMAIL_DOMAIN));
        assertSignedIn(victim.complete());
    }

    /** AC6: il database non riceve mai un {@code state} che l'app non può aver generato. */
    @ParameterizedTest
    @MethodSource("foreignStates")
    void shouldTreatAForeignStateAsMissing(String foreign) throws Exception {
        Browser browser = new Browser();
        String url = browser.start();
        double expired = counted("expired");

        browser.comeBack(Map.of("code", "code", "state", foreign));

        assertThat(counted("expired")).isEqualTo(expired + 1);
        assertThat(provider.requests()).isZero();
        browser.comeBack(url, person(SUBJECT, "ada" + EMAIL_DOMAIN));
        assertSignedIn(browser.complete());
    }

    static Stream<String> foreignStates() {
        return Stream.of("\u0000", "state\u0000", "\uD83D\uDE00", "state with spaces", "a'b", "a".repeat(101), "a".repeat(5000), " ");
    }

    /** AC6. */
    @Test
    void shouldRefuseAnExpiredAttempt() throws Exception {
        Browser late = new Browser();
        String url = late.start();
        expireAttempts();
        late.comeBack(url, person(SUBJECT));
        assertProblem(late.complete(), 400, "error.externalLoginExpired");
        assertThat(provider.requests()).isZero();

        Browser slowPage = new Browser();
        slowPage.comeBack(slowPage.start(), person(SUBJECT));
        assertThat(attemptRepository.findAll())
            .singleElement()
            .satisfies(attempt ->
                assertThat(attempt.getExpiresAt()).isCloseTo(Instant.now().plus(Duration.ofMinutes(2)), within(30, ChronoUnit.SECONDS))
            );
        expireAttempts();
        assertProblem(slowPage.complete(), 400, "error.externalLoginExpired");
        assertThat(attemptRepository.count()).isZero();
    }

    /** Il provider del percorso deve essere quello del tentativo. */
    @Test
    void shouldRefuseTheReturnOfAnotherProvider() throws Exception {
        Browser browser = new Browser();
        String url = browser.start();
        String code = provider.authorize(url, person(SUBJECT));
        MockHttpServletResponse unknown = browser.send(
            get(API + "/apple/callback")
                .param("code", code)
                .param("state", state(url))
        );
        assertThat(unknown.getStatus()).isEqualTo(302);

        sql("update external_login_attempt set provider = 'apple'");
        browser.comeBack(Map.of("code", code, "state", state(url)));
        assertProblem(browser.complete(), 400, "error.externalLoginExpired");
        assertThat(provider.requests()).isZero();
    }

    /** Una riga senza nonce o verificatore non si usa: Spring Security salterebbe il controllo senza errore. */
    @ParameterizedTest
    @ValueSource(strings = { "nonce", "code_verifier" })
    void shouldRefuseAnIncompleteAttempt(String column) throws Exception {
        Browser browser = new Browser();
        String url = browser.start();
        sql("update external_login_attempt set " + column + " = null");

        browser.comeBack(url, person(SUBJECT, "ada" + EMAIL_DOMAIN));

        assertProblem(browser.complete(), 400, "error.externalLoginExpired");
        assertThat(provider.requests()).isZero();
    }

    /** AC7. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("wrongClaims")
    void shouldRefuseATokenWithWrongClaims(String name, UnaryOperator<JWTClaimsSet.Builder> change) throws Exception {
        provider.changeClaims(change);

        expectFailure();
    }

    static Stream<Arguments> wrongClaims() {
        return Stream.of(
            claims("issuer", claims -> claims.issuer("https://accounts.example.com")),
            claims("issuer not a URL", claims -> claims.issuer("not a url")),
            claims("issuer missing", claims -> claims.issuer(null)),
            claims("audience", claims -> claims.audience("another-client")),
            claims("audience missing", claims -> claims.audience((String) null)),
            claims("authorized party", claims -> claims.claim("azp", "another-client")),
            claims("more audiences without authorized party", claims ->
                claims.audience(List.of(FakeOidcProvider.CLIENT_ID, "another-client"))
            ),
            claims("expired", claims -> claims.issueTime(minutesAgo(70)).expirationTime(minutesAgo(5))),
            claims("expiration missing", claims -> claims.expirationTime(null)),
            claims("expiration before issue", claims -> claims.expirationTime(minutesAgo(70))),
            claims("nonce of another attempt", claims -> claims.claim("nonce", "another-nonce")),
            claims("nonce missing", claims -> claims.claim("nonce", null)),
            claims("subject missing", claims -> claims.subject(null)),
            claims("subject blank", claims -> claims.subject(" ")),
            claims("subject too long", claims -> claims.subject("9".repeat(256)))
        );
    }

    /** AC7. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("wrongSignatures")
    void shouldRefuseATokenWithAWrongSignature(String name, FakeOidcProvider.TokenSigner signer) throws Exception {
        provider.signWith(signer);

        expectFailure();
    }

    static Stream<Arguments> wrongSignatures() {
        return Stream.of(
            signature("another key", FakeOidcProvider.INSTANCE::signWithUnknownKey),
            signature("HS256 with the client secret", claims -> {
                SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
                jwt.sign(new MACSigner((FakeOidcProvider.CLIENT_SECRET + "0".repeat(32)).getBytes()));
                return jwt.serialize();
            }),
            signature("none", claims -> new PlainJWT(claims).serialize()),
            signature("not a token", claims -> "not-a-token")
        );
    }

    /** AC11: qualunque risposta illeggibile del provider è un accesso non riuscito, mai un errore dell'app. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("wrongResponses")
    void shouldRefuseAnUnreadableResponse(String name, FakeOidcProvider.TokenEndpoint endpoint) throws Exception {
        provider.answerToken(endpoint);

        expectFailure();
    }

    static Stream<Arguments> wrongResponses() {
        return Stream.of(
            response("id_token missing", 200, "{\"access_token\":\"a\",\"token_type\":\"Bearer\"}"),
            response("id_token null", 200, FakeOidcProvider.tokenResponse("null")),
            response("id_token blank", 200, FakeOidcProvider.tokenResponse("\" \"")),
            response("id_token not a text", 200, FakeOidcProvider.tokenResponse("42")),
            response("empty object", 200, "{}"),
            response("empty", 200, ""),
            response("not JSON", 200, "<html>"),
            response("refused", 400, "{\"error\":\"invalid_grant\"}"),
            response("server error", 503, "unavailable"),
            Arguments.of("connection closed", (FakeOidcProvider.TokenEndpoint) (exchange, idToken) -> exchange.close())
        );
    }

    /** AC8. */
    @Test
    void shouldCompleteOnlyOnceAndSurviveAReload() throws Exception {
        Browser browser = new Browser();
        String url = browser.start();
        String code = provider.authorize(url, person(SUBJECT, "ada" + EMAIL_DOMAIN));
        Map<String, String> parameters = Map.of("code", code, "state", state(url));
        browser.comeBack(parameters);
        // Ricarica dell'indirizzo di ritorno.
        browser.comeBack(parameters);
        assertThat(provider.requests()).isEqualTo(1);
        Cookie cookie = browser.cookie;

        assertSignedIn(browser.complete());

        assertProblem(browser.complete(), 400, "error.externalLoginExpired");
        browser.cookie = cookie;
        assertProblem(browser.complete(), 400, "error.externalLoginExpired");
        browser.comeBack(parameters);
        assertProblem(browser.complete(), 400, "error.externalLoginExpired");
        assertThat(provider.requests()).isEqualTo(1);
    }

    /** AC8. */
    @Test
    void shouldGiveTheTokenToOnlyOneOfTwoParallelRequests() throws Exception {
        for (int i = 0; i < 5; i++) {
            Browser browser = new Browser();
            browser.comeBack(browser.start(), person(SUBJECT, "ada" + EMAIL_DOMAIN));
            Cookie cookie = browser.cookie;
            List<MockHttpServletResponse> responses = inParallel(4, () -> {
                Browser copy = new Browser();
                copy.cookie = cookie;
                return copy.complete();
            });
            assertThat(responses).extracting(MockHttpServletResponse::getStatus).containsExactlyInAnyOrder(200, 400, 400, 400);
        }
    }

    /** Due ritorni insieme con lo stesso codice: uno solo prende il tentativo e chiama il provider. */
    @Test
    void shouldCallTheProviderOnceForTwoParallelReturns() throws Exception {
        Browser browser = new Browser();
        String url = browser.start();
        Map<String, String> parameters = Map.of(
            "code",
            provider.authorize(url, person(SUBJECT, "ada" + EMAIL_DOMAIN)),
            "state",
            state(url)
        );
        Cookie cookie = browser.cookie;

        inParallel(4, () -> {
            Browser copy = new Browser();
            copy.cookie = cookie;
            return copy.comeBack(parameters);
        });

        assertThat(provider.requests()).isEqualTo(1);
        assertSignedIn(browser.complete());
    }

    /** AC10: la destinazione è verificata da {@link Browser#comeBack} e dall'indirizzo di ritorno. */
    @Test
    void shouldIgnoreEveryRequestedDestination() throws Exception {
        String evil = "https://evil.example/";
        MockHttpServletResponse started = mockMvc
            .perform(
                json(post(API + "/google/start"), "{\"next\":\"" + evil + "\",\"redirect\":\"" + evil + "\"}")
                    .queryParam("next", evil)
                    .queryParam("redirect", evil)
                    .queryParam("returnUrl", evil)
                    .queryParam("action", evil)
            )
            .andReturn()
            .getResponse();
        assertThat(started.getContentAsString())
            .contains("redirect_uri=http://localhost/api/v1/external-login/google/callback")
            .doesNotContain("evil");

        Browser browser = new Browser();
        String url = browser.start();
        String code = provider.authorize(url, person(SUBJECT, "ada" + EMAIL_DOMAIN));
        browser.comeBack(Map.of("code", code, "state", state(url), "next", evil, "redirect", evil, "returnUrl", evil, "action", evil));
        assertSignedIn(browser.complete());
    }

    /** AC11. */
    @Test
    void shouldReportACancellation() throws Exception {
        double cancelled = counted("cancelled");
        Browser browser = new Browser();
        browser.comeBack(Map.of("error", "access_denied", "state", state(browser.start())));

        MockHttpServletResponse response = browser.complete();

        assertProblem(response, 400, "error.externalLoginCancelled");
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
        assertThat(provider.requests()).isZero();
        assertThat(counted("cancelled")).isEqualTo(cancelled + 1);
        // Può riprovare subito.
        assertSignedIn(browser.signIn(person(SUBJECT, "ada" + EMAIL_DOMAIN)));
    }

    /** AC11: tempi massimi, e nessuna connessione al database occupata nell'attesa. */
    @Test
    void shouldNotWaitForeverForTheProvider() throws Exception {
        CountDownLatch reached = new CountDownLatch(1);
        CountDownLatch released = new CountDownLatch(1);
        provider.answerToken((exchange, idToken) -> {
            reached.countDown();
            try {
                released.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        Browser browser = new Browser();
        String url = browser.start();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            long start = System.nanoTime();
            Future<MockHttpServletResponse> callback = executor.submit(() -> browser.comeBack(url, person(SUBJECT)));
            assertThat(reached.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(dataSource.unwrap(HikariDataSource.class).getHikariPoolMXBean().getActiveConnections()).isZero();

            callback.get(20, TimeUnit.SECONDS);

            assertThat(Duration.ofNanos(System.nanoTime() - start)).isBetween(Duration.ofSeconds(4), Duration.ofSeconds(9));
        } finally {
            released.countDown();
            executor.shutdownNow();
        }
        assertProblem(browser.complete(), 400, "error.externalLoginFailed");
    }

    /** AC13. */
    @Test
    void shouldGiveTheSameAnswerToEveryIdentityThatCannotSignIn() throws Exception {
        createLinkedUser("external-disabled", "disabled-subject");
        setActivated("external-disabled", false);
        createLinkedUser("external-admin", "admin-subject");
        addRole("external-admin", AuthoritiesConstants.ADMIN);
        createLinkedUser("external-root", "root-subject");
        addRootRole("external-root");
        double deactivated = counted("deactivated");
        double administrator = counted("administrator");

        try {
            List<String> bodies = new ArrayList<>();
            for (String subject : List.of("disabled-subject", "admin-subject", "root-subject", "unknown-subject")) {
                MockHttpServletResponse response = new Browser().signIn(person(subject));
                assertProblem(response, 403, "error.externalLoginNotAllowed");
                bodies.add(response.getContentAsString());
            }
            assertThat(bodies).containsOnly(bodies.getFirst());
            assertThat(counted("deactivated")).isEqualTo(deactivated + 1);
            assertThat(counted("administrator")).isEqualTo(administrator + 2);
        } finally {
            removeRootRole();
        }
    }

    /** AC13: lo stato che conta è quello di quando si emette il token. */
    @Test
    void shouldReadTheUserAgainBeforeIssuingTheToken() throws Exception {
        createLinkedUser("external-changing", SUBJECT);
        Browser browser = new Browser();

        browser.comeBack(browser.start(), person(SUBJECT));
        setActivated("external-changing", false);
        assertProblem(browser.complete(), 403, "error.externalLoginNotAllowed");
        setActivated("external-changing", true);

        browser.comeBack(browser.start(), person(SUBJECT));
        addRole("external-changing", AuthoritiesConstants.ADMIN);
        assertProblem(browser.complete(), 403, "error.externalLoginNotAllowed");
        sql(
            "delete from jhi_user_authority where authority_name = 'ROLE_ADMIN' and user_id = (select id from jhi_user where login = ?)",
            "external-changing"
        );

        browser.comeBack(browser.start(), person(SUBJECT));
        userService.deleteUser("external-changing");
        assertProblem(browser.complete(), 400, "error.externalLoginExpired");
    }

    /** Ogni avvio toglie i tentativi scaduti, e solo quelli. */
    @Test
    void shouldRemoveTheExpiredAttempts() throws Exception {
        new Browser().start();
        new Browser().start();
        expireAttempts();
        Browser current = new Browser();
        String url = current.start();
        new Browser().start();

        assertThat(attemptRepository.count()).isEqualTo(2);
        current.comeBack(url, person(SUBJECT, "ada" + EMAIL_DOMAIN));
        assertSignedIn(current.complete());
    }

    /** Molti avvii insieme, con righe da pulire: nessuno aspetta o fallisce. */
    @Test
    void shouldStartInParallelWhileCleaningUp() throws Exception {
        for (int i = 0; i < 20; i++) {
            new Browser().start();
        }
        expireAttempts();

        inParallel(8, () -> {
            new Browser().start();
            return null;
        });

        assertThat(attemptRepository.count()).isEqualTo(8);
    }

    @Test
    void shouldRejectInvalidRequests() throws Exception {
        assertProblem(
            mockMvc
                .perform(json(post(API + "/apple/start"), "{}"))
                .andReturn()
                .getResponse(),
            404,
            "error.http.404"
        );
        assertAll(
            () -> assertThat(statusOf(json(post(API + "/google/start"), "{\"langKey\":\"" + "x".repeat(11) + "\"}"))).isEqualTo(400),
            // PostgreSQL non accetta il carattere zero.
            () -> assertThat(statusOf(json(post(API + "/google/start"), "{\"langKey\":\"it\\u0000\"}"))).isEqualTo(400),
            // Solo JSON: un modulo inviato da un altro sito non passa.
            () ->
                assertThat(
                    statusOf(
                        post(API + "/complete")
                            .contentType(MediaType.TEXT_PLAIN)
                            .content("{}")
                    )
                ).isEqualTo(415),
            () ->
                assertThat(
                    statusOf(
                        post(API + "/google/start")
                            .contentType(MediaType.TEXT_PLAIN)
                            .content("{}")
                    )
                ).isEqualTo(415),
            () -> assertThat(statusOf(post(API + "/complete").contentType(MediaType.APPLICATION_FORM_URLENCODED))).isEqualTo(415),
            // La catena del ritorno accetta solo GET.
            () -> assertThat(statusOf(json(post(API + "/google/callback"), "{}"))).isEqualTo(401),
            () -> assertThat(attemptRepository.count()).isZero()
        );
    }

    private int statusOf(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse().getStatus();
    }

    private void expectFailure() throws Exception {
        double failed = counted("failed");
        int users = countUsers();
        // Con l'email libera: senza il controllo nascerebbe un utente.
        Browser browser = new Browser();
        browser.comeBack(browser.start(), person(SUBJECT, "ada" + EMAIL_DOMAIN));

        assertProblem(browser.complete(), 400, "error.externalLoginFailed");
        assertThat(provider.requests()).isEqualTo(1);
        assertThat(countUsers()).isEqualTo(users);
        assertThat(identityRepository.count()).isZero();
        assertThat(counted("failed")).isEqualTo(failed + 1);
    }

    private void expireAttempts() {
        sql("update external_login_attempt set expires_at = expires_at - interval '1 day'");
    }

    private void setActivated(String login, boolean activated) {
        sql("update jhi_user set activated = ? where login = ?", activated, login);
    }

    private void addRole(String login, String role) {
        sql("insert into jhi_user_authority (user_id, authority_name) select id, ? from jhi_user where login = ?", role, login);
    }

    /** Un ruolo in radice, diverso da {@code ROLE_ADMIN}, è amministratore (B9b). */
    private void addRootRole(String login) {
        sql("insert into jhi_authority (name) values ('ROLE_C_EXTERNAL')");
        sql("insert into app_role (code, name, system, version) values ('ROLE_C_EXTERNAL', 'External root', false, 0)");
        addRole(login, "ROLE_C_EXTERNAL");
    }

    private void removeRootRole() {
        sql("delete from jhi_user_authority where authority_name = 'ROLE_C_EXTERNAL'");
        sql("delete from app_role where code = 'ROLE_C_EXTERNAL'");
        sql("delete from jhi_authority where name = 'ROLE_C_EXTERNAL'");
    }

    static <T> List<T> inParallel(int times, Callable<T> call) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(times);
        ExecutorService executor = Executors.newFixedThreadPool(times);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                futures.add(
                    executor.submit(() -> {
                        barrier.await(10, TimeUnit.SECONDS);
                        return call.call();
                    })
                );
            }
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    private static Arguments claims(String name, UnaryOperator<JWTClaimsSet.Builder> change) {
        return Arguments.of(name, change);
    }

    private static Arguments signature(String name, FakeOidcProvider.TokenSigner signer) {
        return Arguments.of(name, signer);
    }

    private static Arguments response(String name, int status, String body) {
        return Arguments.of(name, (FakeOidcProvider.TokenEndpoint) (exchange, idToken) -> FakeOidcProvider.respond(exchange, status, body));
    }

    private static Date minutesAgo(int minutes) {
        return Date.from(Instant.now().minus(Duration.ofMinutes(minutes)));
    }
}
