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
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Default delle autorizzazioni di B7 senza customizer: un CRUD generato (simulato da
 * {@code TestEntityResource}) è riservato a {@code ROLE_ADMIN} (AC1), una facciata {@code @ApiV1}
 * resta "autenticato" (AC4) tranne sotto {@code /api/v1/admin/**}, solo admin (B12), {@code GET /api/users} è admin (AC8) e {@code /api/account/**} resta
 * aperto agli autenticati (AC2).
 */
@ApiAuthorizationSliceTest
class ApiAuthorizationDefaultsIT {

    @Autowired
    private MockMvc mockMvc;

    @ParameterizedTest
    @CsvSource({
        "GET, /api/test-entities",
        "GET, /api/test-entities/1",
        "POST, /api/test-entities",
        "PUT, /api/test-entities/1",
        "PATCH, /api/test-entities/1",
        "DELETE, /api/test-entities/1",
    })
    void generatedCrudShouldRequireAuthentication(String method, String path) throws Exception {
        mockMvc.perform(request(HttpMethod.valueOf(method), path)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @CsvSource({
        "GET, /api/test-entities",
        "GET, /api/test-entities/1",
        "POST, /api/test-entities",
        "PUT, /api/test-entities/1",
        "PATCH, /api/test-entities/1",
        "DELETE, /api/test-entities/1",
    })
    void generatedCrudShouldBeForbiddenToUsers(String method, String path) throws Exception {
        mockMvc.perform(request(HttpMethod.valueOf(method), path).with(USER)).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @CsvSource({
        "GET, /api/test-entities, 200",
        "GET, /api/test-entities/1, 200",
        "POST, /api/test-entities, 201",
        "PUT, /api/test-entities/1, 200",
        "PATCH, /api/test-entities/1, 200",
        "DELETE, /api/test-entities/1, 204",
    })
    void generatedCrudShouldBeAvailableToAdmins(String method, String path, int expectedStatus) throws Exception {
        mockMvc.perform(request(HttpMethod.valueOf(method), path).with(ADMIN)).andExpect(status().is(expectedStatus));
    }

    @Test
    void apiV1ShouldRequireAuthenticationByDefault() throws Exception {
        mockMvc.perform(get("/api/v1/test-public")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/test-public").with(USER)).andExpect(status().isOk());
    }

    @Test
    void apiV1AdminShouldBeReservedToAdminsByDefault() throws Exception {
        // TestAdminAreaApi non ha @PreAuthorize: conta solo il default.
        mockMvc.perform(get("/api/v1/admin/test-area")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/test-area").with(USER)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/test-area").with(ADMIN)).andExpect(status().isOk());
    }

    @Test
    void userListShouldBeReservedToAdmins() throws Exception {
        // PublicUserResource non è nel contesto: conta solo la decisione della security chain.
        mockMvc.perform(get("/api/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users").with(USER)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users").with(ADMIN)).andExpect(status().isNotFound());
    }

    @Test
    void accountShouldStayOpenToAuthenticatedUsers() throws Exception {
        // AccountResource non è nel contesto: 404 vuol dire che la security chain ha lasciato passare.
        mockMvc.perform(get("/api/account")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/account").with(USER)).andExpect(status().isNotFound());
        mockMvc.perform(request(HttpMethod.POST, "/api/account/change-password").with(USER)).andExpect(status().isNotFound());
    }
}
