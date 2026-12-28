package com.basewebapp.security;

import com.basewebapp.config.ApiVersioningConfiguration;
import com.basewebapp.config.SecurityConfigurationSlice;
import com.basewebapp.security.jwt.JwtAuthenticationTestUtils;
import com.basewebapp.web.rest.TestEntityResource;
import com.basewebapp.web.rest.api.TestAdminAreaApi;
import com.basewebapp.web.rest.api.TestPublicApi;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

/**
 * Contesto "a fette" per i test delle autorizzazioni di B7: la security chain vera
 * ({@link SecurityConfigurationSlice}), il versioning di {@code /api/v1} e i controller di test
 * {@link TestEntityResource}, {@link TestPublicApi} e {@link TestAdminAreaApi}. Niente database: gira
 * anche senza Docker.
 * I customizer di prova si aggiungono con {@code @Import} sulla classe di test.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(
    properties = {
        "jhipster.security.authentication.jwt.base64-secret=fd54a45s65fds737b9aafcb3412e07ed99b267f33413274720ddbb7f6c5e64e9f14075f2d7ed041592f0b7657baf8",
    },
    classes = {
        SecurityConfigurationSlice.class,
        JwtAuthenticationTestUtils.class,
        ApiVersioningConfiguration.class,
        TestEntityResource.class,
        TestPublicApi.class,
        TestAdminAreaApi.class,
    }
)
// Spring MVC vero: serve il RequestMappingHandlerMapping della matrice e il prefisso di @ApiV1.
@ImportAutoConfiguration({
    DispatcherServletAutoConfiguration.class,
    WebMvcAutoConfiguration.class,
    HttpMessageConvertersAutoConfiguration.class,
    JacksonAutoConfiguration.class,
})
@AutoConfigureMockMvc
public @interface ApiAuthorizationSliceTest {}
