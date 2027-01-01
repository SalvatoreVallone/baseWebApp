package com.basewebapp.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.basewebapp.security.ExternalLoginProviders;
import com.basewebapp.service.externallogin.ExternalIdentityLinker;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.security.oauth2.client.registration.ClientRegistration;

/** Accensione dell'accesso con Google dalle variabili d'ambiente (B13, AC1 e AC2), con l'{@code application.yml} vero. */
class ExternalLoginConfigurationTest {

    private static final String CLIENT_ID = "GOOGLE_LOGIN_CLIENT_ID";

    private static final String CLIENT_SECRET = "GOOGLE_LOGIN_CLIENT_SECRET";

    private static final String SIGN_UP = "EXTERNAL_LOGIN_SIGN_UP";

    @Test
    void shouldStayOffWithoutVariables() {
        expectOff(Map.of());
    }

    /** Il compose passa le variabili non impostate come testo vuoto. */
    @ParameterizedTest
    @ValueSource(strings = { "", "  " })
    void shouldStayOffWithEmptyVariables(String empty) {
        expectOff(Map.of(CLIENT_ID, empty, CLIENT_SECRET, empty, SIGN_UP, empty));
    }

    private void expectOff(Map<String, Object> variables) {
        runner(variables).run(context -> {
            assertThat(context).hasNotFailed().doesNotHaveBean("returnChainMarker");
            assertThat(context.getBean(ExternalLoginProviders.class).ids()).isEmpty();
        });
    }

    @ParameterizedTest
    @CsvSource({ CLIENT_ID + "," + CLIENT_SECRET, CLIENT_SECRET + "," + CLIENT_ID })
    void shouldNotStartWithOnlyOneCredential(String present, String missing) {
        runner(Map.of(present, "value-not-to-show", missing, "")).run(context ->
            assertThat(context)
                .getFailure()
                .hasStackTraceContaining(missing)
                .satisfies(failure -> {
                    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                        assertThat(cause.toString()).doesNotContain("value-not-to-show");
                    }
                })
        );
    }

    @ParameterizedTest
    @CsvSource({ "true,3", "'',3", "false,1" })
    void shouldDefineGoogleWithBothCredentials(String signUp, int scopes) {
        runner(Map.of(CLIENT_ID, " the-id ", CLIENT_SECRET, "the-secret", SIGN_UP, signUp)).run(context -> {
            assertThat(context).hasNotFailed().hasBean("returnChainMarker");
            ExternalLoginProviders providers = context.getBean(ExternalLoginProviders.class);
            assertThat(providers.ids()).containsExactly("google");
            assertThat(providers.isActive("google")).isTrue();
            assertThat(providers.isActive("apple")).isFalse();
            ClientRegistration google = providers.find("google");
            assertThat(google.getClientId()).isEqualTo("the-id");
            assertThat(google.getScopes()).hasSize(scopes).contains("openid");
            assertThat(google.getProviderDetails().getAuthorizationUri()).isEqualTo("https://accounts.google.com/o/oauth2/v2/auth");
            assertThat(google.getProviderDetails().getTokenUri()).isEqualTo("https://oauth2.googleapis.com/token");
            assertThat(google.getProviderDetails().getJwkSetUri()).isEqualTo("https://www.googleapis.com/oauth2/v3/certs");
            assertThat(google.getProviderDetails().getIssuerUri()).isEqualTo("https://accounts.google.com");
            assertThat(google.getProviderDetails().getUserInfoEndpoint().getUri()).isNull();
        });
    }

    /** Un refuso non deve valere come "chiunque". */
    @Test
    void shouldNotStartWithAnInvalidSignUp() {
        runner(Map.of(CLIENT_ID, "the-id", CLIENT_SECRET, "the-secret", SIGN_UP, "flase")).run(context ->
            assertThat(context).getFailure().hasStackTraceContaining(SIGN_UP)
        );
    }

    /** A funzione spenta una variabile sbagliata non conta. */
    @Test
    void shouldIgnoreAnInvalidSignUpWhenOff() {
        expectOff(Map.of(SIGN_UP, "flase"));

        var applicationProperties = new ApplicationProperties();
        applicationProperties.getSecurity().getExternalLogin().setSignUp("flase");
        assertThatCode(() ->
            new ExternalIdentityLinker(null, null, null, null, null, null, applicationProperties)
        ).doesNotThrowAnyException();
    }

    /** Gli errori del database non riportano i valori delle righe, in nessun profilo. */
    @ParameterizedTest
    @ValueSource(strings = { "application.yml", "application-dev.yml", "application-prod.yml" })
    void shouldKeepTheRowsOutOfTheDatabaseErrors(String file) throws IOException {
        String property = "spring.datasource.hikari.data-source-properties.logServerErrorDetail";
        List<Object> values = new YamlPropertySourceLoader()
            .load(file, new FileSystemResource("src/main/resources/config/" + file))
            .stream()
            .map(source -> source.getProperty(property))
            .filter(Objects::nonNull)
            .toList();

        // Solo nel file comune: un profilo non deve cambiarlo.
        assertThat(values).isEqualTo("application.yml".equals(file) ? List.of(false) : List.of());
    }

    private static ApplicationContextRunner runner(Map<String, Object> variables) {
        return new ApplicationContextRunner()
            .withInitializer(context -> {
                var sources = context.getEnvironment().getPropertySources();
                sources.addFirst(new MapPropertySource("variables", variables));
                try {
                    // Dal percorso: nel classpath dei test c'è un altro application.yml.
                    new YamlPropertySourceLoader()
                        .load("application", new FileSystemResource("src/main/resources/config/application.yml"))
                        .forEach(sources::addLast);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            })
            .withUserConfiguration(Providers.class);
    }

    @EnableConfigurationProperties(ApplicationProperties.class)
    @Import(ExternalLoginProvidersOnly.class)
    static class Providers {

        /** C'è quando ci sarebbe la catena del ritorno, che qui non ha i suoi collaboratori. */
        @Bean
        @Conditional(ExternalLoginConfiguration.ActiveProviderCondition.class)
        String returnChainMarker() {
            return "active";
        }
    }

    static class ExternalLoginProvidersOnly {

        @Bean
        ExternalLoginProviders externalLoginProviders(ApplicationProperties applicationProperties) {
            return new ExternalLoginConfiguration().externalLoginProviders(applicationProperties);
        }
    }
}
