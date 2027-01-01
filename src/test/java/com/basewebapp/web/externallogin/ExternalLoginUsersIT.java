package com.basewebapp.web.externallogin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

import com.basewebapp.config.Constants;
import com.basewebapp.domain.Authority;
import com.basewebapp.domain.User;
import com.basewebapp.security.AuthoritiesConstants;
import com.nimbusds.jwt.JWTClaimsSet;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** Utenti che nascono dal primo accesso con un provider esterno, e loro cancellazione (B13): AC14–AC17. */
class ExternalLoginUsersIT extends AbstractExternalLoginIT {

    private static final String SUBJECT = "5647382910";

    /** AC14. */
    @Test
    void shouldCreateAUserAndFindItAgain() throws Exception {
        Browser browser = new Browser();
        browser.comeBack(browser.start("{\"langKey\":\"it\"}"), person(SUBJECT, "Ada.Lovelace" + EMAIL_DOMAIN));
        String login = currentLogin(idToken(browser.complete()));

        User created = userRepository.findOneWithAuthoritiesByLogin(login).orElseThrow();
        assertThat(login).matches("ada\\.lovelace-[a-z0-9]{6}");
        assertThat(created.getEmail()).isEqualTo("ada.lovelace" + EMAIL_DOMAIN);
        assertThat(created.isActivated()).isTrue();
        assertThat(created.getAuthorities()).extracting(Authority::getName).containsExactly(AuthoritiesConstants.USER);
        assertThat(created.getFirstName()).isEqualTo("Ada");
        assertThat(created.getLastName()).isEqualTo("Lovelace");
        assertThat(created.getLangKey()).isEqualTo("it");
        assertThat(created.getActivationKey()).isNull();

        // Lo stesso account, con un'altra email o con nessuna.
        int users = countUsers();
        assertThat(currentLogin(idToken(new Browser().signIn(person(SUBJECT, "other" + EMAIL_DOMAIN))))).isEqualTo(login);
        assertThat(currentLogin(idToken(new Browser().signIn(person(SUBJECT))))).isEqualTo(login);
        assertThat(countUsers()).isEqualTo(users);
        assertThat(usersWithEmail("other" + EMAIL_DOMAIN)).isEmpty();
    }

    /** AC14: email lunga, con accenti o segni non ammessi in un login, o uguale al login di un altro. */
    @ParameterizedTest
    @ValueSource(
        strings = {
            "a.very.long.local.part.that.fills.every.place.of.the.local.part1",
            "jos\u00e9.n\u00fa\u00f1ez",
            "ada+tag!#$",
            "\u00df\u00f8",
            "external-taken",
        }
    )
    void shouldCreateAValidLoginFromAnyEmail(String localPart) throws Exception {
        createUser("external-taken");
        sql("update jhi_user set email = ? where login = ?", "somebody" + EMAIL_DOMAIN, "external-taken");

        MockHttpServletResponse response = new Browser().signIn(person(SUBJECT, localPart + EMAIL_DOMAIN));

        assertSignedIn(response);
        assertThat(currentLogin(idToken(response)))
            .matches(Constants.LOGIN_REGEX)
            .hasSizeLessThanOrEqualTo(50)
            .isNotEqualTo("external-taken");
    }

    /** I nomi li scrive la persona su Google: quelli non validi per il database non fermano l'accesso. */
    @Test
    void shouldCleanTheNames() throws Exception {
        JWTClaimsSet person = new JWTClaimsSet.Builder(person(SUBJECT, "names" + EMAIL_DOMAIN))
            .claim("given_name", "x".repeat(49) + "\uD83D\uDE00" + "y".repeat(300))
            .claim("family_name", " \u0000\u202e\n ")
            .build();

        String login = currentLogin(idToken(new Browser().signIn(person)));

        User created = userRepository.findOneByLogin(login).orElseThrow();
        assertThat(created.getFirstName()).isEqualTo("x".repeat(49));
        assertThat(created.getLastName()).isNull();
    }

    /** AC15. */
    @ParameterizedTest
    @MethodSource("unusableEmails")
    void shouldNotCreateAUserWithoutAUsableEmail(JWTClaimsSet person) throws Exception {
        createUser("external-owner");
        createUser("external-off");
        sql("update jhi_user set activated = false where login = 'external-off'");
        int users = countUsers();
        double refused = counted("email-not-usable");

        assertProblem(new Browser().signIn(person), 403, "error.externalLoginNotAllowed");

        assertThat(countUsers()).isEqualTo(users);
        assertThat(identityRepository.count()).isZero();
        assertThat(counted("email-not-usable")).isEqualTo(refused + 1);
    }

    static Stream<JWTClaimsSet> unusableEmails() {
        return Stream.of(
            person(SUBJECT),
            new JWTClaimsSet.Builder(person(SUBJECT, "ada" + EMAIL_DOMAIN)).claim("email_verified", false).build(),
            new JWTClaimsSet.Builder(person(SUBJECT, "ada" + EMAIL_DOMAIN)).claim("email_verified", null).build(),
            person(SUBJECT, "External-Owner" + EMAIL_DOMAIN),
            person(SUBJECT, "external-off" + EMAIL_DOMAIN),
            person(SUBJECT, "not an email"),
            person(SUBJECT, "a".repeat(250) + EMAIL_DOMAIN)
        );
    }

    /** AC15. */
    @Test
    void shouldReplaceARegistrationNeverConfirmed() throws Exception {
        createUser("external-pending");
        sql("update jhi_user set activated = false, activation_key = 'pending-key' where login = 'external-pending'");

        String login = currentLogin(idToken(new Browser().signIn(person(SUBJECT, "external-pending" + EMAIL_DOMAIN))));

        assertThat(usersWithEmail("external-pending" + EMAIL_DOMAIN)).containsExactly(login);
        assertThat(login).isNotEqualTo("external-pending");
    }

    /** AC16. */
    @Test
    void shouldCreateOneUserForTwoParallelFirstSignIns() throws Exception {
        for (int i = 0; i < 5; i++) {
            String subject = SUBJECT + i;
            String email = "parallel" + i + EMAIL_DOMAIN;

            List<MockHttpServletResponse> responses = ExternalLoginFlowIT.inParallel(3, () -> new Browser().signIn(person(subject, email)));

            List<String> logins = new ArrayList<>();
            for (MockHttpServletResponse response : responses) {
                assertSignedIn(response);
                logins.add(currentLogin(idToken(response)));
            }
            assertThat(usersWithEmail(email)).hasSize(1);
            assertThat(logins).containsOnly(usersWithEmail(email).getFirst());
        }
    }

    /** Account diversi con la stessa email: il primo la prende, gli altri ricevono un rifiuto e non un errore. */
    @Test
    void shouldGiveAnEmailToOnlyOneIdentity() throws Exception {
        for (int i = 0; i < 5; i++) {
            String email = "contended" + i + EMAIL_DOMAIN;
            AtomicInteger next = new AtomicInteger(i * 10);

            List<MockHttpServletResponse> responses = ExternalLoginFlowIT.inParallel(3, () ->
                new Browser().signIn(person("contender-" + next.incrementAndGet(), email))
            );

            assertThat(responses).extracting(MockHttpServletResponse::getStatus).containsExactlyInAnyOrder(200, 403, 403);
            assertThat(usersWithEmail(email)).hasSize(1);
        }
    }

    /** AC17. */
    @Test
    void shouldDeleteTheIdentitiesWithTheUser() throws Exception {
        createLinkedUser("external-deleted", SUBJECT);
        Browser browser = new Browser();
        browser.comeBack(browser.start(), person(SUBJECT));
        assertThat(identityRepository.count()).isEqualTo(1);
        assertThat(attemptRepository.count()).isEqualTo(1);

        int status = mockMvc
            .perform(
                delete("/api/admin/users/external-deleted").with(
                    user("admin").authorities(new SimpleGrantedAuthority(AuthoritiesConstants.ADMIN))
                )
            )
            .andReturn()
            .getResponse()
            .getStatus();

        assertThat(status).isEqualTo(204);
        assertThat(identityRepository.count()).isZero();
        assertThat(attemptRepository.count()).isZero();
    }

    /** AC17: la pulizia notturna. */
    @Test
    void shouldDeleteTheIdentitiesInTheNightlyCleanup() throws Exception {
        createLinkedUser("external-stale", SUBJECT);
        sql(
            "update jhi_user set activated = false, activation_key = 'stale', created_date = now() - interval '10 days' where login = ?",
            "external-stale"
        );

        userService.removeNotActivatedUsers();

        assertThat(userRepository.findOneByLogin("external-stale")).isEmpty();
        assertThat(identityRepository.count()).isZero();
    }
}
