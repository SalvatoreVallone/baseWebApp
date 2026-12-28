package com.basewebapp.security.jwt;

import static com.basewebapp.security.jwt.JwtAuthenticationTestUtils.*;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

@AutoConfigureMockMvc
@AuthenticationIntegrationTest
class TokenAuthenticationIT {

    @Autowired
    private MockMvc mvc;

    @Value("${jhipster.security.authentication.jwt.base64-secret}")
    private String jwtKey;

    @Test
    void testLoginWithValidToken() throws Exception {
        expectOk(createValidToken(jwtKey));
    }

    @Test
    void testReturnFalseWhenJWThasInvalidSignature() throws Exception {
        expectUnauthorized(createTokenWithDifferentSignature());
    }

    @Test
    void testReturnFalseWhenJWTisMalformed() throws Exception {
        expectUnauthorized(createSignedInvalidJwt(jwtKey));
    }

    @Test
    void testReturnFalseWhenJWTisExpired() throws Exception {
        expectUnauthorized(createExpiredToken(jwtKey));
    }

    @Test
    void testValidTokenInCookieDoesNotAuthenticate() throws Exception {
        // La protezione CSRF è spenta perché nessun cookie autentica: vedi docs/sicurezza.md §3.3.
        String token = createValidToken(jwtKey);
        for (String name : List.of("access_token", "id_token", "token", "jwt", "JSESSIONID", AUTHORIZATION)) {
            mvc.perform(MockMvcRequestBuilders.get("/api/authenticate").cookie(new Cookie(name, token))).andExpect(
                status().isUnauthorized()
            );
        }
    }

    @Test
    void testValidTokenInUrlDoesNotAuthenticate() throws Exception {
        mvc.perform(MockMvcRequestBuilders.get("/api/authenticate").queryParam("access_token", createValidToken(jwtKey))).andExpect(
            status().isUnauthorized()
        );
    }

    private void expectOk(String token) throws Exception {
        mvc.perform(MockMvcRequestBuilders.get("/api/authenticate").header(AUTHORIZATION, BEARER + token)).andExpect(
            status().isNoContent()
        );
    }

    private void expectUnauthorized(String token) throws Exception {
        mvc.perform(MockMvcRequestBuilders.get("/api/authenticate").header(AUTHORIZATION, BEARER + token)).andExpect(
            status().isUnauthorized()
        );
    }
}
