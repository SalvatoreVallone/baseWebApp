package com.basewebapp.security.access;

import static com.basewebapp.security.jwt.JwtAuthenticationTestUtils.BEARER;
import static com.basewebapp.security.jwt.JwtAuthenticationTestUtils.createExpiredToken;
import static com.basewebapp.security.jwt.JwtAuthenticationTestUtils.createValidTokenForUser;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.HttpHeaders.WWW_AUTHENTICATE;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.jwt.AuthenticationIntegrationTest;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.CannotCreateTransactionException;

/**
 * Token e stato dell'utente nella security chain vera, senza database (B9): il claim {@code auth} non
 * decide nulla, e i rifiuti escono come problem+json. I casi con il database sono in {@code UserAccessIT}.
 */
@AutoConfigureMockMvc
@AuthenticationIntegrationTest
class UserAccessTokenIT {

    private static final String ADMIN_ONLY = "/api/admin/users";

    private static final String AUTHENTICATED = "/api/authenticate";

    @Autowired
    private MockMvc mvc;

    @MockitoSpyBean
    private TestUserAccessService userAccessService;

    @Value("${jhipster.security.authentication.jwt.base64-secret}")
    private String jwtKey;

    @Test
    void authClaimShouldNotGrantAnything() throws Exception {
        String forged = createValidTokenForUser(jwtKey, "user", List.of(AuthoritiesConstants.ADMIN));

        call(AUTHENTICATED, forged).andExpect(status().isNoContent());
        call(ADMIN_ONLY, forged)
            .andExpect(status().isForbidden())
            .andExpect(header().exists(WWW_AUTHENTICATE))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(403))
            .andExpect(jsonPath("$.path").value(ADMIN_ONLY))
            .andExpect(jsonPath("$.message").value("error.http.403"));
    }

    @Test
    void rolesMissingFromTheTokenShouldComeFromTheDatabase() throws Exception {
        // 404: la security chain ha lasciato passare, il controller non è nel contesto.
        call(ADMIN_ONLY, createValidTokenForUser(jwtKey, "anonymous", List.of())).andExpect(status().isNotFound());
    }

    /** "disabled" è disattivato; "stranger" non ha un id, quindi il token non ha il claim userId. */
    @ParameterizedTest
    @ValueSource(strings = { "disabled", "stranger" })
    void tokenWithoutAnActiveUserShouldBeUnauthorized(String login) throws Exception {
        expectUnauthorizedProblem(call(AUTHENTICATED, createValidTokenForUser(jwtKey, login)));
    }

    @Test
    void tokenOfAReusedLoginShouldBeUnauthorized() throws Exception {
        // L'utente con l'id del token ha ormai un altro login.
        doReturn(Optional.of(new UserAccess(2L, "renamed", true, Set.of(AuthoritiesConstants.USER), Set.of())))
            .when(userAccessService)
            .findActiveUser(2L);

        expectUnauthorizedProblem(call(AUTHENTICATED, createValidTokenForUser(jwtKey, "user")));
    }

    @Test
    void anonymousAndExpiredTokenShouldGetTheSameProblem() throws Exception {
        mvc.perform(get(ADMIN_ONLY))
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.path").value(ADMIN_ONLY));
        expectUnauthorizedProblem(call(AUTHENTICATED, createExpiredToken(jwtKey)));
    }

    static Stream<RuntimeException> databaseFailures() {
        return Stream.of(
            new DataAccessResourceFailureException("database down"),
            new CannotCreateTransactionException("no connection available")
        );
    }

    @ParameterizedTest
    @MethodSource("databaseFailures")
    void databaseFailureShouldNeverGrantAccess(RuntimeException failure) throws Exception {
        doThrow(failure).when(userAccessService).findActiveUser(anyLong());

        for (String path : List.of(AUTHENTICATED, ADMIN_ONLY)) {
            call(path, createValidTokenForUser(jwtKey, "anonymous", List.of(AuthoritiesConstants.ADMIN)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().doesNotExist(WWW_AUTHENTICATE))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.detail").value("The service is temporarily unavailable"));
        }
    }

    /** Controller non presenti nel contesto: 404 vuol dire che il token non valido non ha bloccato la richiesta. */
    @ParameterizedTest
    @ValueSource(strings = { "/api/register", "/api/activate", "/api/account/reset-password/init", "/api/account/reset-password/finish" })
    void publicAccountEndpointsShouldIgnoreAnInvalidToken(String path) throws Exception {
        mvc.perform(post(path).header(AUTHORIZATION, BEARER + createValidTokenForUser(jwtKey, "disabled"))).andExpect(
            status().isNotFound()
        );
    }

    private ResultActions call(String path, String token) throws Exception {
        return mvc.perform(get(path).header(AUTHORIZATION, BEARER + token));
    }

    private static void expectUnauthorizedProblem(ResultActions result) throws Exception {
        result
            .andExpect(status().isUnauthorized())
            .andExpect(header().exists(WWW_AUTHENTICATE))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.path").value(AUTHENTICATED))
            .andExpect(jsonPath("$.message").value("error.http.401"));
    }
}
