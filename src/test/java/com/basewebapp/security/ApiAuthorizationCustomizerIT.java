package com.basewebapp.security;

import static com.basewebapp.security.ApiAuthorizationTestCallers.ADMIN;
import static com.basewebapp.security.ApiAuthorizationTestCallers.USER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Punto di estensione {@link ApiAuthorizationCustomizer} (B7): un customizer apre solo i metodi e i
 * percorsi che dichiara (AC5) e non può scavalcare le regole di framework (AC6), compresi actuator
 * e documentazione OpenAPI.
 */
@ApiAuthorizationSliceTest
@Import(ApiAuthorizationCustomizerIT.TestCustomizers.class)
class ApiAuthorizationCustomizerIT {

    @Autowired
    private MockMvc mockMvc;

    @ParameterizedTest
    @CsvSource({ "/api/test-entities", "/api/test-entities/1" })
    void openedReadsShouldBeAvailableToUsers(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(path).with(USER)).andExpect(status().isOk());
        mockMvc.perform(get(path).with(ADMIN)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource({ "POST, /api/test-entities", "PUT, /api/test-entities/1", "PATCH, /api/test-entities/1", "DELETE, /api/test-entities/1" })
    void writesNotOpenedShouldStayReservedToAdmins(String method, String path) throws Exception {
        mockMvc.perform(request(HttpMethod.valueOf(method), path)).andExpect(status().isUnauthorized());
        mockMvc.perform(request(HttpMethod.valueOf(method), path).with(USER)).andExpect(status().isForbidden());
        mockMvc.perform(request(HttpMethod.valueOf(method), path).with(ADMIN)).andExpect(status().is2xxSuccessful());
    }

    @Test
    void openedApiV1ShouldBeAvailableToAnonymous() throws Exception {
        mockMvc.perform(get("/api/v1/test-public")).andExpect(status().isOk());
    }

    @Test
    void openedApiV1AdminAreaShouldNotOpenTheOthers() throws Exception {
        mockMvc.perform(get("/api/v1/admin/test-area")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/test-area").with(USER)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/test-other-area").with(USER)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/test-other-area").with(ADMIN)).andExpect(status().isOk());
    }

    @Test
    void customizerShouldNotOverrideFrameworkRules() throws Exception {
        mockMvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/users").with(USER)).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @CsvSource({ "/management/env", "/management/prometheus", "/v3/api-docs" })
    void customizerShouldNotOpenActuatorOrApiDocs(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(path).with(USER)).andExpect(status().isForbidden());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestCustomizers {

        /** Come un consumer: letture di un CRUD aperte agli utenti, una facciata v1 pubblica. */
        @Bean
        @Order(10)
        ApiAuthorizationCustomizer openReads() {
            return authz ->
                authz
                    .requestMatchers(HttpMethod.GET, "/api/test-entities/**")
                    .hasAuthority(AuthoritiesConstants.USER)
                    .requestMatchers(HttpMethod.GET, "/api/v1/test-public/**")
                    .permitAll();
        }

        /** Una sola area di {@code /api/v1/admin/**} aperta agli utenti (B12). */
        @Bean
        @Order(15)
        ApiAuthorizationCustomizer openOneAdminArea() {
            return authz -> authz.requestMatchers(HttpMethod.GET, "/api/v1/admin/test-area/**").hasAuthority(AuthoritiesConstants.USER);
        }

        /** Tentativo di aprire un'area di framework: deve restare senza effetto. */
        @Bean
        @Order(20)
        ApiAuthorizationCustomizer tryToOpenAdmin() {
            return authz -> authz.requestMatchers("/api/admin/**").permitAll();
        }

        /** Tentativo di aprire actuator e documentazione OpenAPI: deve restare senza effetto. */
        @Bean
        @Order(30)
        ApiAuthorizationCustomizer tryToOpenManagement() {
            return authz -> authz.requestMatchers("/management/**", "/v3/api-docs/**").permitAll();
        }
    }
}
