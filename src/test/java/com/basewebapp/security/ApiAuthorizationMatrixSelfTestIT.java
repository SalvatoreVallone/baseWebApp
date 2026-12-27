package com.basewebapp.security;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

/**
 * Prova di {@link AbstractApiAuthorizationMatrixIT} (B7, AC7): un customizer apre a tutti gli
 * autenticati le letture di un CRUD; se l'apertura non è dichiarata fra le eccezioni la matrice
 * fallisce indicando metodo e percorso, se è dichiarata passa. Contesto a fette, senza database: la
 * transazione che la matrice pretende è finta.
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

    /** Un customizer troppo largo aprirebbe anche {@code /api/v1/admin/**}: la matrice lo segnala (B12). */
    @Nested
    @ApiAuthorizationSliceTest
    @Import(OpenApiV1Customizer.class)
    class UndeclaredAdminOpening extends AbstractApiAuthorizationMatrixIT {

        @Override
        @Test
        protected void apiEndpointsRespectTheAuthorizationMatrix() {
            assertThatThrownBy(super::apiEndpointsRespectTheAuthorizationMatrix)
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("GET /api/v1/admin/test-area as ROLE_USER: expected 403, got 200");
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class OpenApiV1Customizer {

        @Bean
        ApiAuthorizationCustomizer openApiV1ToAuthenticated() {
            return authz -> authz.requestMatchers("/api/v1/**").authenticated();
        }

        @Bean
        PlatformTransactionManager transactionManagerWithoutDatabase() {
            return new NoOpTransactionManager();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class OpenReadsCustomizer {

        @Bean
        ApiAuthorizationCustomizer openReadsToAuthenticated() {
            return authz -> authz.requestMatchers(HttpMethod.GET, "/api/test-entities/**").authenticated();
        }

        @Bean
        PlatformTransactionManager transactionManagerWithoutDatabase() {
            return new NoOpTransactionManager();
        }
    }

    @SuppressWarnings("serial")
    static class NoOpTransactionManager extends AbstractPlatformTransactionManager {

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            // Nessun database.
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            // Nessun database.
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            // Nessun database.
        }
    }
}
