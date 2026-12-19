package com.basewebapp.security;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;

/**
 * Prova di {@link AbstractApiAuthorizationMatrixIT} (B7, AC7): un customizer apre a tutti gli
 * autenticati le letture di un CRUD; se l'apertura non è dichiarata fra le eccezioni la matrice
 * fallisce indicando metodo e percorso, se è dichiarata passa. Contesto a fette, senza database.
 */
class ApiAuthorizationMatrixSelfTestIT {

    @Nested
    @ApiAuthorizationSliceTest
    @Import(OpenReadsCustomizer.class)
    class UndeclaredOpening extends AbstractApiAuthorizationMatrixIT {

        @Override
        @Test
        protected void apiEndpointsRespectTheAuthorizationMatrix() {
            assertThatThrownBy(super::apiEndpointsRespectTheAuthorizationMatrix)
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("GET /api/test-entities as ROLE_USER: expected 403, got 200")
                .hasMessageContaining("GET /api/test-entities/{id} as ROLE_USER: expected 403, got 200")
                .message()
                .doesNotContain("POST /api/test-entities");
        }
    }

    @Nested
    @ApiAuthorizationSliceTest
    @Import(OpenReadsCustomizer.class)
    class DeclaredOpening extends AbstractApiAuthorizationMatrixIT {

        @Override
        protected List<AccessRule> exceptions() {
            return List.of(AccessRule.of(HttpMethod.GET, "/api/test-entities/**", Access.AUTHENTICATED));
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class OpenReadsCustomizer {

        @Bean
        ApiAuthorizationCustomizer openReadsToAuthenticated() {
            return authz -> authz.requestMatchers(HttpMethod.GET, "/api/test-entities/**").authenticated();
        }
    }
}
