package com.basewebapp.web.externallogin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.basewebapp.domain.UserExternalIdentity;
import com.basewebapp.security.AuthoritiesConstants;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Account esterni del proprio profilo (B13): AC18–AC21. */
class ExternalIdentityResourceIT extends AbstractExternalLoginIT {

    private static final String SUBJECT = "1122334455";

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
        MockHttpServletResponse response = browser.complete();

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsString()).isEqualTo("{\"outcome\":\"LINKED\",\"provider\":\"google\"}");
        assertThat(JsonPath.<String>read(identities(token), "$.identities[0].provider")).isEqualTo("google");
        assertThat(JsonPath.<String>read(identities(token), "$.identities[0].linkedAt")).isNotBlank();
        assertThat(identities(token)).doesNotContain(SUBJECT);
        assertThat(usersWithEmail("another" + EMAIL_DOMAIN)).isEmpty();
        assertThat(counted("linked")).isEqualTo(linked + 1);

        assertThat(currentLogin(idToken(new Browser().signIn(person(SUBJECT))))).isEqualTo("external-owner");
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
        assertProblem(browser.complete(), 409, "error.externalIdentityInUse");

        assertThat(identityRepository.findAll()).extracting(UserExternalIdentity::getUserId).containsExactly(ownerId);
        // Chi ne ha già uno non arriva nemmeno dal provider.
        assertProblem(new Browser().link(loginWithPassword("external-owner"), PASSWORD), 409, "error.externalIdentityAlreadyLinked");
        assertThat(attemptRepository.count()).isZero();
    }

    /** Due collegamenti avviati insieme: il secondo che torna viene rifiutato. */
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

        assertThat(first.complete().getStatus()).isEqualTo(200);
        assertProblem(second.complete(), 409, "error.externalIdentityAlreadyLinked");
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

    /** AC21: promosso mentre era dal provider. */
    @Test
    void shouldNotLinkAUserPromotedInTheMeantime() throws Exception {
        createUser("external-promoted");
        Browser browser = new Browser();
        String url = browser.startLink(loginWithPassword("external-promoted"), PASSWORD);
        sql(
            "insert into jhi_user_authority (user_id, authority_name) select id, 'ROLE_ADMIN' from jhi_user where login = ?",
            "external-promoted"
        );

        browser.comeBack(url, person(SUBJECT));

        assertProblem(browser.complete(), 403, "error.externalIdentityAdministrator");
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
