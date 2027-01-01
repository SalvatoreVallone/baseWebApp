package com.basewebapp.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.basewebapp.security.jwt.JwtAuthenticationTestUtils;
import java.io.IOException;
import java.util.Arrays;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.autoconfigure.endpoint.EndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.endpoint.jackson.JacksonEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.endpoint.web.WebEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.info.InfoContributorAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.info.InfoEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.web.server.ManagementContextAutoConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.info.ProjectInfoAutoConfiguration;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.servlet.autoconfigure.actuate.web.ServletManagementContextAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tech.jhipster.config.info.JHipsterInfoContributorConfiguration;

/**
 * Contenuto pubblico di {@code /management/info} (B4f, AC1-AC4): in prod niente {@code git} né
 * {@code build}, solo i campi che il frontend legge ({@code activeProfiles},
 * {@code display-ribbon-on-profiles}); con la sola configurazione comune (dev) i dati ci sono ancora.
 *
 * <p>Contesto "a fette" come {@link ProdManagementExposureIT} (niente database): gira anche senza
 * Docker. {@code git.properties} e {@code build-info.properties} sono file di prova indicati con
 * {@code spring.info.*.location}, così il test non dipende da una build {@code -Pprod} precedente.
 * Le proprietà comuni sono ripetute qui perché nei test {@code application.yml} è oscurato da quello
 * di {@code src/test}; le proprietà {@code management.info.*} di prod sono lette da
 * {@code application-prod.yml}, non duplicate.</p>
 */
@AutoConfigureMockMvc
@SpringBootTest(
    properties = {
        "jhipster.security.authentication.jwt.base64-secret=fd54a45s65fds737b9aafcb3412e07ed99b267f33413274720ddbb7f6c5e64e9f14075f2d7ed041592f0b7657baf8",
        // Come in application.yml (comune), che nei test è oscurato da quello di src/test.
        "management.endpoints.web.base-path=/management",
        "management.endpoints.web.exposure.include=health,info",
        "management.info.git.mode=full",
        "management.info.env.enabled=true",
        "info.display-ribbon-on-profiles=dev",
        // Dati di build di prova, come quelli che la build -Pprod mette nell'immagine.
        "spring.info.git.location=classpath:management-info/git.properties",
        "spring.info.build.location=classpath:management-info/build-info.properties",
    },
    classes = { SecurityConfigurationSlice.class, JwtAuthenticationTestUtils.class }
)
@ImportAutoConfiguration({
    OAuth2ResourceServerAutoConfiguration.class,
    WebMvcAutoConfiguration.class,
    JacksonAutoConfiguration.class,
    HttpMessageConvertersAutoConfiguration.class,
    JacksonEndpointAutoConfiguration.class,
    EndpointAutoConfiguration.class,
    WebEndpointAutoConfiguration.class,
    ManagementContextAutoConfiguration.class,
    ServletManagementContextAutoConfiguration.class,
    ProjectInfoAutoConfiguration.class,
    InfoEndpointAutoConfiguration.class,
    InfoContributorAutoConfiguration.class,
    JHipsterInfoContributorConfiguration.class,
})
@ActiveProfiles("info-test")
class ProdManagementInfoIT {

    private static final String MANAGEMENT_INFO_PREFIX = "management.info.";

    /** Con le proprietà {@code management.info.*} di {@code application-prod.yml} (AC1, AC2, AC3). */
    @Nested
    class Prod {

        @Autowired
        private MockMvc mvc;

        @DynamicPropertySource
        static void prodInfo(DynamicPropertyRegistry registry) throws IOException {
            // Tutte le chiavi management.info.* di prod, senza elencarle: tolto l'override, il test fallisce
            // sulla risposta (AC3), non qui.
            new YamlPropertySourceLoader()
                .load("application-prod", new ClassPathResource("config/application-prod.yml"))
                .stream()
                .filter(EnumerablePropertySource.class::isInstance)
                .map(EnumerablePropertySource.class::cast)
                .forEach(source ->
                    Arrays.stream(source.getPropertyNames())
                        .filter(name -> name.startsWith(MANAGEMENT_INFO_PREFIX))
                        .forEach(name -> registry.add(name, () -> source.getProperty(name)))
                );
        }

        @Test
        void anonymousShouldReadOnlyTheFieldsUsedByTheFrontend() throws Exception {
            mvc.perform(get("/management/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.git").doesNotExist())
                .andExpect(jsonPath("$.build").doesNotExist())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$.activeProfiles[0]").value("info-test"))
                .andExpect(jsonPath("$.display-ribbon-on-profiles").value("dev"));
        }

        @Test
        void aTokenNoLongerValidShouldNotMatter() throws Exception {
            mvc.perform(get("/management/info").header("Authorization", "Bearer not-valid")).andExpect(status().isOk());
        }
    }

    /** Con la sola configurazione comune, cioè dev: git e build restano (AC4). */
    @Nested
    class Common {

        @Autowired
        private MockMvc mvc;

        @Test
        void anonymousShouldReadGitAndBuild() throws Exception {
            mvc.perform(get("/management/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.git.branch").value("branch-di-prova"))
                .andExpect(jsonPath("$.git.commit.id.abbrev").value("0123456"))
                .andExpect(jsonPath("$.build.version").value("0.0.1-TEST"))
                .andExpect(jsonPath("$.activeProfiles[0]").value("info-test"))
                .andExpect(jsonPath("$.display-ribbon-on-profiles").value("dev"));
        }
    }
}
