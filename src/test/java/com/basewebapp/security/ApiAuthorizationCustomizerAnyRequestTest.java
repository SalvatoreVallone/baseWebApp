package com.basewebapp.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.basewebapp.config.SecurityConfigurationSlice;
import com.basewebapp.security.jwt.JwtAuthenticationTestUtils;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

/**
 * Un {@link ApiAuthorizationCustomizer} che chiama {@code anyRequest()} fa fallire l'avvio (B7):
 * {@code SecurityConfiguration} aggiunge altri matcher dopo i customizer.
 */
class ApiAuthorizationCustomizerAnyRequestTest {

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(SecurityAutoConfiguration.class, ServletWebSecurityAutoConfiguration.class))
        .withUserConfiguration(SecurityConfigurationSlice.class, JwtAuthenticationTestUtils.class)
        .withPropertyValues(
            "jhipster.security.authentication.jwt.base64-secret=fd54a45s65fds737b9aafcb3412e07ed99b267f33413274720ddbb7f6c5e64e9f14075f2d7ed041592f0b7657baf8"
        );

    @Test
    void shouldStartWithoutCustomizers() {
        contextRunner.run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void shouldFailToStartWhenACustomizerUsesAnyRequest() {
        contextRunner
            .withBean(ApiAuthorizationCustomizer.class, () -> authz -> authz.anyRequest().authenticated())
            .run(context ->
                assertThat(context)
                    .hasFailed()
                    .getFailure()
                    .rootCause()
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("anyRequest")
            );
    }
}
