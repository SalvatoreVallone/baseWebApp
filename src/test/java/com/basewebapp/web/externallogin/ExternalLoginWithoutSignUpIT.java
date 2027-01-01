package com.basewebapp.web.externallogin;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** Accesso con un provider esterno quando non possono nascere utenti nuovi (B13): AC12. */
@TestPropertySource(properties = "application.security.external-login.sign-up=false")
class ExternalLoginWithoutSignUpIT extends AbstractExternalLoginIT {

    @Test
    void shouldRefuseAnIdentityThatIsNotLinked() throws Exception {
        createUser("external-owner");
        int users = countUsers();
        double refused = counted("not-linked");

        assertProblem(new Browser().signIn(person("unknown")), 403, "error.externalLoginNotAllowed");
        assertProblem(new Browser().signIn(person("same-email", "external-owner" + EMAIL_DOMAIN)), 403, "error.externalLoginNotAllowed");
        assertProblem(new Browser().signIn(person("new-email", "new" + EMAIL_DOMAIN)), 403, "error.externalLoginNotAllowed");

        assertThat(countUsers()).isEqualTo(users);
        assertThat(identityRepository.count()).isZero();
        assertThat(counted("not-linked")).isEqualTo(refused + 3);
    }

    /** Chi ha collegato l'account entra; al provider non si chiede l'email, che non serve. */
    @Test
    void shouldSignInALinkedUserAskingOnlyForTheIdentity() throws Exception {
        createLinkedUser("external-linked", "linked");
        Browser browser = new Browser();
        String url = browser.start();
        assertThat(parameters(url)).containsEntry("scope", "openid");

        browser.comeBack(url, person("linked"));

        assertThat(currentLogin(idToken(browser.complete()))).isEqualTo("external-linked");
    }
}
