package com.basewebapp.web.externallogin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.basewebapp.domain.ExternalLoginAttempt.Purpose;
import com.basewebapp.domain.UserExternalIdentity;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.service.externallogin.ExternalAuthorization;
import com.basewebapp.service.externallogin.ExternalLoginAttempts;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Account esterni del proprio profilo (B13): AC18–AC21, compreso AC18b. */
class ExternalIdentityResourceIT extends AbstractExternalLoginIT {

    private static final String SUBJECT = "1122334455";

    @Autowired
    private ExternalLoginAttempts attempts;

    /** AC18. */
    @Test
    void shouldLinkAnAccountAndSignInWithIt() throws Exception {
        createUser("external-owner");
        String token = loginWithPassword("external-owner");
        assertThat(identities(token)).isEqualTo("{\"linkAllowed\":true,\"identities\":[]}");
        double linked = counted("linked");

        Browser browser = new Browser();
        // L'email dell'account non conta: può essere un'altra.
        browser.comeBack(browser.startLink(token, PASSWORD), person(SUBJECT, "another" + EMAIL_DOMAIN));
        // Nemmeno ripetendo la richiesta si collega o si consuma nulla.
        assertLinkPending(browser.complete());
        assertLinkPending(browser.complete());
        assertThat(identityRepository.count()).isZero();
        Cookie cookie = browser.cookie;
        MockHttpServletResponse response = browser.completeLink(token);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(JsonPath.<String>read(response.getContentAsString(), "$.provider")).isEqualTo("google");
        assertThat(response.getContentAsString()).doesNotContain(SUBJECT);
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).contains("external-login=;", "Max-Age=0");
        assertThat(JsonPath.<String>read(identities(token), "$.identities[0].linkedAt")).isEqualTo(
            JsonPath.read(response.getContentAsString(), "$.linkedAt")
        );
        assertThat(JsonPath.<String>read(identities(token), "$.identities[0].provider")).isEqualTo("google");
        assertThat(JsonPath.<String>read(identities(token), "$.identities[0].linkedAt")).isNotBlank();
        assertThat(identities(token)).doesNotContain(SUBJECT);
        assertThat(usersWithEmail("another" + EMAIL_DOMAIN)).isEmpty();
        assertThat(counted("linked")).isEqualTo(linked + 1);

        assertThat(currentLogin(idToken(new Browser().signIn(person(SUBJECT))))).isEqualTo("external-owner");
        // Una volta sola.
        browser.cookie = cookie;
        assertProblem(browser.completeLink(token), 400, "error.externalLoginExpired");
    }

    /** AC18b: su un computer condiviso, B trova aperto il collegamento di A e sceglie il proprio account. */
    @Test
    void shouldNotLinkWhenAnotherUserContinues() throws Exception {
        createUser("external-owner");
        createUser("external-other");
        String ownerToken = loginWithPassword("external-owner");
        String otherToken = loginWithPassword("external-other");
        double refused = counted("other-user");
        Browser browser = new Browser();

        browser.comeBack(browser.startLink(ownerToken, PASSWORD), person(SUBJECT));
        assertThat(identityRepository.count()).isZero();
        assertLinkPending(browser.complete());
        assertThat(identityRepository.count()).isZero();
        Cookie cookie = browser.cookie;

        MockHttpServletResponse response = browser.completeLink(otherToken);

        assertProblem(response, 400, "error.externalLoginExpired");
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).contains("external-login=;", "Max-Age=0");
        assertThat(identityRepository.count()).isZero();
        assertThat(attemptRepository.count()).isZero();
        assertThat(counted("other-user")).isEqualTo(refused + 1);
        // Stessa risposta di un tentativo che non c'è, e nemmeno A può più concluderlo.
        browser.cookie = cookie;
        MockHttpServletResponse unknown = browser.completeLink(ownerToken);
        assertThat(unknown.getContentAsString()).isEqualTo(response.getContentAsString());
        assertThat(identityRepository.count()).isZero();
    }

    /** AC18b: nessuno è entrato, o un altro entra con un account esterno già suo. */
    @Test
    void shouldNotLinkWhenNobodyIsSignedIn() throws Exception {
        createUser("external-owner");
        Browser browser = new Browser();
        browser.comeBack(browser.startLink(loginWithPassword("external-owner"), PASSWORD), person(SUBJECT));

        assertThat(browser.completeLink(null).getStatus()).isEqualTo(401);

        assertThat(identityRepository.count()).isZero();
        assertProblem(new Browser().signIn(person(SUBJECT)), 403, "error.externalLoginNotAllowed");
    }

    /** La conferma vale solo per un collegamento tornato dal provider, e per poco tempo. */
    @Test
    void shouldConfirmOnlyAPendingLink() throws Exception {
        createUser("external-owner");
        String token = loginWithPassword("external-owner");
        assertProblem(new Browser().completeLink(token), 400, "error.externalLoginExpired");

        // Ancora dal provider: resta valido.
        Browser browser = new Browser();
        String url = browser.startLink(token, PASSWORD);
        assertProblem(browser.completeLink(token), 400, "error.externalLoginExpired");
        assertThat(browser.cookie).isNotNull();
        browser.comeBack(url, person(SUBJECT));
        sql("update external_login_attempt set expires_at = expires_at - interval '1 day'");
        assertProblem(browser.completeLink(token), 400, "error.externalLoginExpired");
        assertThat(attemptRepository.count()).isZero();

        // Un accesso non diventa un collegamento, e resta da ritirare.
        Browser signIn = new Browser();
        signIn.comeBack(signIn.start(), person(SUBJECT, "born" + EMAIL_DOMAIN));
        assertProblem(signIn.completeLink(token), 400, "error.externalLoginExpired");
        assertSignedIn(signIn.complete());
    }

    /** Due conferme insieme: una sola collega. */
    @Test
    void shouldLinkOnceForTwoParallelConfirmations() throws Exception {
        createUser("external-owner");
        String token = loginWithPassword("external-owner");
        Browser browser = new Browser();
        browser.comeBack(browser.startLink(token, PASSWORD), person(SUBJECT));
        Cookie cookie = browser.cookie;

        List<MockHttpServletResponse> responses = ExternalLoginFlowIT.inParallel(3, () -> {
            Browser copy = new Browser();
            copy.cookie = cookie;
            return copy.completeLink(token);
        });

        assertThat(responses).extracting(MockHttpServletResponse::getStatus).containsExactlyInAnyOrder(200, 400, 400);
        assertThat(identityRepository.count()).isEqualTo(1);
    }

    /** Lo stesso account confermato insieme da due utenti: uno lo prende, l'altro riceve un rifiuto e non un errore. */
    @Test
    void shouldGiveAnAccountToOnlyOneOfTwoUsers() throws Exception {
        List<Callable<MockHttpServletResponse>> confirmations = new ArrayList<>();
        for (String login : List.of("external-owner", "external-other")) {
            createUser(login);
            String token = loginWithPassword(login);
            Browser browser = new Browser();
            browser.comeBack(browser.startLink(token, PASSWORD), person(SUBJECT));
            confirmations.add(() -> browser.completeLink(token));
        }
        AtomicInteger next = new AtomicInteger();

        List<MockHttpServletResponse> responses = ExternalLoginFlowIT.inParallel(2, () -> confirmations.get(next.getAndIncrement()).call());

        assertThat(responses).extracting(MockHttpServletResponse::getStatus).containsExactlyInAnyOrder(200, 409);
        assertThat(identityRepository.count()).isEqualTo(1);
    }

    /** Annullato dal provider: la pagina lo sa da {@code complete}, senza conferma. */
    @Test
    void shouldReportACancelledLink() throws Exception {
        createUser("external-owner");
        Browser browser = new Browser();
        String url = browser.startLink(loginWithPassword("external-owner"), PASSWORD);

        browser.comeBack(Map.of("error", "access_denied", "state", state(url)));

        assertProblem(browser.complete(), 400, "error.externalLoginCancelled");
    }

    /** La cancellazione di un utente e un suo avvio, con una riga scaduta da pulire, non si bloccano a vicenda. */
    @Test
    void shouldNotDeadlockWithTheDeletionOfTheUser() throws Exception {
        Long userId = createUser("external-owner").getId();
        String token = loginWithPassword("external-owner");
        new Browser().startLink(token, PASSWORD);
        sql("update external_login_attempt set expires_at = expires_at - interval '1 day'");
        var authorization = new ExternalAuthorization("google", "state", "nonce", "verifier", "http://localhost/callback");

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<String> start = transactionTemplate.execute(status -> {
                jdbcTemplate.queryForList("select id from jhi_user where id = ? for update", userId);
                Future<String> starting = executor.submit(() -> attempts.createTicket(authorization, Purpose.LINK, userId, false, null));
                awaitBlockedTransaction();
                jdbcTemplate.update("delete from jhi_user_authority where user_id = ?", userId);
                jdbcTemplate.update("delete from jhi_user where id = ?", userId);
                return starting;
            });
            // L'utente non c'è più: l'avvio fallisce per questo, e non per un deadlock.
            assertThatThrownBy(() -> start.get(10, TimeUnit.SECONDS)).hasCauseInstanceOf(DataIntegrityViolationException.class);
        } finally {
            executor.shutdownNow();
        }
        assertThat(userRepository.findById(userId)).isEmpty();
        assertThat(attemptRepository.count()).isZero();
    }

    /** AC18. */
    @Test
    void shouldNotStartALinkWithoutThePassword() throws Exception {
        createUser("external-owner");
        String token = loginWithPassword("external-owner");

        MockHttpServletResponse wrong = new Browser().link(token, "wrong");
        assertThat(wrong.getStatus()).isEqualTo(400);
        assertThat(wrong.getHeader(HttpHeaders.SET_COOKIE)).isNull();
        assertThat(new Browser().link(token, "").getStatus()).isEqualTo(400);
        assertThat(new Browser().link(token, "x".repeat(101)).getStatus()).isEqualTo(400);
        assertThat(new Browser().send(json(post(IDENTITIES + "/google/link"), passwordBody(PASSWORD))).getStatus()).isEqualTo(401);

        assertThat(attemptRepository.count()).isZero();
    }

    /** Un avvio di accesso non diventa un collegamento, e viceversa: lo scopo sta nel tentativo. */
    @Test
    void shouldNotLinkWithAnAttemptStartedToSignIn() throws Exception {
        createUser("external-owner");
        Browser browser = new Browser();
        browser.startLink(loginWithPassword("external-owner"), PASSWORD);
        String signInUrl = browser.start();

        browser.comeBack(signInUrl, person(SUBJECT));

        assertProblem(browser.complete(), 403, "error.externalLoginNotAllowed");
        assertThat(identityRepository.count()).isZero();
    }

    /** AC19. */
    @Test
    void shouldNotLinkAnAccountTwice() throws Exception {
        Long ownerId = createLinkedUser("external-owner", SUBJECT).getId();
        createUser("external-other");
        String otherToken = loginWithPassword("external-other");

        Browser browser = new Browser();
        browser.comeBack(browser.startLink(otherToken, PASSWORD), person(SUBJECT));
        assertProblem(browser.completeLink(otherToken), 409, "error.externalIdentityInUse");

        assertThat(identityRepository.findAll()).extracting(UserExternalIdentity::getUserId).containsExactly(ownerId);
        // Chi ne ha già uno non arriva nemmeno dal provider.
        assertProblem(new Browser().link(loginWithPassword("external-owner"), PASSWORD), 409, "error.externalIdentityAlreadyLinked");
        assertThat(attemptRepository.count()).isZero();
    }

    /** Due collegamenti avviati insieme: il secondo confermato viene rifiutato. */
    @Test
    void shouldNotLinkTwoAccountsOfTheSameProvider() throws Exception {
        createUser("external-owner");
        String token = loginWithPassword("external-owner");
        Browser first = new Browser();
        String firstUrl = first.startLink(token, PASSWORD);
        Browser second = new Browser();
        String secondUrl = second.startLink(token, PASSWORD);

        first.comeBack(firstUrl, person(SUBJECT));
        second.comeBack(secondUrl, person("another-subject"));

        assertThat(first.completeLink(token).getStatus()).isEqualTo(200);
        assertProblem(second.completeLink(token), 409, "error.externalIdentityAlreadyLinked");
        assertThat(identityRepository.findAll()).extracting(UserExternalIdentity::getSubject).containsExactly(SUBJECT);
    }

    /** AC20. */
    @Test
    void shouldUnlinkWithThePassword() throws Exception {
        createLinkedUser("external-owner", SUBJECT);
        String token = loginWithPassword("external-owner");

        assertThat(unlink(token, "wrong").getStatus()).isEqualTo(400);
        assertSignedIn(new Browser().signIn(person(SUBJECT)));

        assertThat(unlink(token, PASSWORD).getStatus()).isEqualTo(204);
        assertThat(unlink(token, PASSWORD).getStatus()).isEqualTo(204);

        assertProblem(new Browser().signIn(person(SUBJECT)), 403, "error.externalLoginNotAllowed");
        assertThat(loginWithPassword("external-owner")).isNotBlank();
    }

    /** AC20: chi è nato dal provider non conosce la propria password. */
    @Test
    void shouldNotUnlinkAUserWithoutAKnownPassword() throws Exception {
        String token = idToken(new Browser().signIn(person(SUBJECT, "born" + EMAIL_DOMAIN)));

        assertThat(unlink(token, PASSWORD).getStatus()).isEqualTo(400);

        assertThat(identityRepository.count()).isEqualTo(1);
    }

    /** AC21. */
    @Test
    void shouldNotLinkAnAdministrator() throws Exception {
        createUser("external-admin", AuthoritiesConstants.USER, AuthoritiesConstants.ADMIN);
        String token = loginWithPassword("external-admin");

        assertThat(JsonPath.<Boolean>read(identities(token), "$.linkAllowed")).isFalse();
        assertProblem(new Browser().link(token, PASSWORD), 403, "error.externalIdentityAdministrator");
        // La risposta non dice se la password è giusta.
        assertProblem(new Browser().link(token, "wrong"), 403, "error.externalIdentityAdministrator");
    }

    /** AC21: promosso fra il ritorno e la conferma. */
    @Test
    void shouldNotLinkAUserPromotedInTheMeantime() throws Exception {
        createUser("external-promoted");
        Browser browser = new Browser();
        String token = loginWithPassword("external-promoted");
        browser.comeBack(browser.startLink(token, PASSWORD), person(SUBJECT));
        sql(
            "insert into jhi_user_authority (user_id, authority_name) select id, 'ROLE_ADMIN' from jhi_user where login = ?",
            "external-promoted"
        );

        assertProblem(browser.completeLink(token), 403, "error.externalIdentityAdministrator");
        assertThat(identityRepository.count()).isZero();
    }

    /** Un amministratore promosso dopo il collegamento può togliere l'account. */
    @Test
    void shouldLetAnAdministratorUnlink() throws Exception {
        createLinkedUser("external-promoted", SUBJECT);
        sql(
            "insert into jhi_user_authority (user_id, authority_name) select id, 'ROLE_ADMIN' from jhi_user where login = ?",
            "external-promoted"
        );

        assertThat(unlink(loginWithPassword("external-promoted"), PASSWORD).getStatus()).isEqualTo(204);

        assertThat(identityRepository.count()).isZero();
    }

    @Test
    void shouldNotFindAnUnknownProvider() throws Exception {
        createUser("external-owner");
        String token = loginWithPassword("external-owner");

        for (String action : new String[] { "link", "unlink" }) {
            MockHttpServletRequestBuilder request = json(post(IDENTITIES + "/apple/" + action), passwordBody(PASSWORD));
            assertProblem(send(request, token), 404, "error.http.404");
        }
    }

    private String identities(String token) throws Exception {
        return send(get(IDENTITIES), token).getContentAsString();
    }

    private MockHttpServletResponse unlink(String token, String password) throws Exception {
        return send(json(post(IDENTITIES + "/google/unlink"), passwordBody(password)), token);
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mockMvc
            .perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andReturn()
            .getResponse();
    }
}
