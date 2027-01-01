package com.basewebapp.web.externallogin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.basewebapp.IntegrationTest;
import com.basewebapp.repository.ExternalLoginAttemptRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;

/** Senza credenziali l'accesso con un provider esterno non esiste (B13): AC1. */
@AutoConfigureMockMvc
@IntegrationTest
class ExternalLoginOffIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private ExternalLoginAttemptRepository attemptRepository;

    @Test
    void shouldHaveNoProvider() throws Exception {
        mockMvc.perform(get("/api/v1/external-login/providers")).andExpect(status().isOk()).andExpect(content().string("[]"));
        mockMvc
            .perform(post("/api/v1/external-login/google/start").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("error.http.404"))
            .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        mockMvc
            .perform(get("/api/v1/external-login/google/callback").param("code", "code").param("state", "state"))
            .andExpect(status().isUnauthorized());
        mockMvc
            .perform(post("/api/v1/external-login/complete").contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.externalLoginExpired"));
        assertThat(attemptRepository.count()).isZero();
    }

    @Test
    void shouldLeaveTheAutoconfigurationAsleep() {
        assertThat(context.getBeanNamesForType(SecurityFilterChain.class)).containsExactly("filterChain");
        assertThat(context.getBeanNamesForType(ClientRegistrationRepository.class)).isEmpty();
        assertThat(context.getBeanNamesForType(OAuth2AuthorizedClientService.class)).isEmpty();
    }
}
