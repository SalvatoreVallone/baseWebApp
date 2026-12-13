package com.basewebapp.config;

import static com.basewebapp.security.jwt.JwtAuthenticationTestUtils.BEARER;
import static com.basewebapp.security.jwt.JwtAuthenticationTestUtils.createValidToken;
import static com.basewebapp.security.jwt.JwtAuthenticationTestUtils.createValidTokenForUser;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.jwt.JwtAuthenticationTestUtils;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.autoconfigure.context.properties.ConfigurationPropertiesReportEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.endpoint.EndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.endpoint.jackson.JacksonEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.endpoint.web.WebEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.env.EnvironmentEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.logging.LoggersEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.management.ThreadDumpEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.web.server.ManagementContextAutoConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.servlet.autoconfigure.actuate.web.ServletManagementContextAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tech.jhipster.config.metric.JHipsterMetricsEndpointConfiguration;

/**
 * Esposizione dell'actuator in produzione (B4d, R8/AC7): la lista degli endpoint è letta da
 * {@code application-prod.yml}, non duplicata qui, così il test segue la configurazione reale.
 *
 * <p>Contesto "a fette" come {@code @AuthenticationIntegrationTest} (niente database): gira anche
 * senza Docker. Sono importate le auto-configurazioni degli endpoint che la pagina admin userebbe
 * ({@code env}, {@code configprops}, {@code loggers}, {@code threaddump}, {@code jhimetrics}), così un
 * 404 dipende solo dall'esposizione. {@code liquibase} richiede il database e qui non esiste in ogni
 * caso: il 404 conferma comunque che la rotta non è raggiungibile.</p>
 */
@AutoConfigureMockMvc
@SpringBootTest(
    properties = {
        "jhipster.security.authentication.jwt.base64-secret=fd54a45s65fds737b9aafcb3412e07ed99b267f33413274720ddbb7f6c5e64e9f14075f2d7ed041592f0b7657baf8",
        // Come in application.yml (comune), che nei test è oscurato da quello di src/test.
        "management.endpoints.web.base-path=/management",
        "management.endpoint.jhimetrics.access=read-only",
    },
    classes = { SecurityConfigurationSlice.class, JwtAuthenticationTestUtils.class }
)
@ImportAutoConfiguration({
    // Converte il claim "auth" del JWT in authority (spring.security.oauth2.resourceserver.jwt.*).
    OAuth2ResourceServerAutoConfiguration.class,
    WebMvcAutoConfiguration.class,
    JacksonAutoConfiguration.class,
    HttpMessageConvertersAutoConfiguration.class,
    JacksonEndpointAutoConfiguration.class,
    EndpointAutoConfiguration.class,
    WebEndpointAutoConfiguration.class,
    ManagementContextAutoConfiguration.class,
    ServletManagementContextAutoConfiguration.class,
    EnvironmentEndpointAutoConfiguration.class,
    ConfigurationPropertiesReportEndpointAutoConfiguration.class,
    LoggersEndpointAutoConfiguration.class,
    ThreadDumpEndpointAutoConfiguration.class,
    JHipsterMetricsEndpointConfiguration.class,
})
class ProdManagementExposureIT {

    private static final String EXPOSURE_KEY = "management.endpoints.web.exposure.include";

    @Autowired
    private MockMvc mvc;

    @Value("${jhipster.security.authentication.jwt.base64-secret}")
    private String jwtKey;

    @DynamicPropertySource
    static void prodExposure(DynamicPropertyRegistry registry) throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load(
            "application-prod",
            new ClassPathResource("config/application-prod.yml")
        );
        Object exposure = sources.getFirst().getProperty(EXPOSURE_KEY);
        assertThat(exposure).as("%s in application-prod.yml", EXPOSURE_KEY).isNotNull();
        registry.add(EXPOSURE_KEY, exposure::toString);
    }

    @Test
    void adminShouldReadJhipsterMetrics() throws Exception {
        mvc.perform(get("/management/jhimetrics").header(AUTHORIZATION, BEARER + createValidToken(jwtKey))).andExpect(status().isOk());
    }

    @Test
    void adminShouldDiscoverExposedEndpoints() throws Exception {
        mvc.perform(get("/management").header(AUTHORIZATION, BEARER + createValidToken(jwtKey)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$._links.jhimetrics").exists())
            .andExpect(jsonPath("$._links.env").doesNotExist())
            .andExpect(jsonPath("$._links.configprops").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(strings = { "env", "configprops", "loggers", "threaddump", "liquibase" })
    void adminShouldNotReachUnexposedEndpoints(String endpoint) throws Exception {
        mvc.perform(get("/management/" + endpoint).header(AUTHORIZATION, BEARER + createValidToken(jwtKey))).andExpect(
            status().isNotFound()
        );
    }

    @ParameterizedTest
    @ValueSource(strings = { "/management", "/management/jhimetrics" })
    void userWithoutAdminShouldBeForbidden(String path) throws Exception {
        String token = createValidTokenForUser(jwtKey, "user", List.of(AuthoritiesConstants.USER));
        mvc.perform(get(path).header(AUTHORIZATION, BEARER + token)).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = { "/management", "/management/jhimetrics" })
    void anonymousShouldBeUnauthorized(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
    }
}
