package com.basewebapp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.basewebapp.config.ApplicationProperties;
import com.basewebapp.domain.User;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.access.UserAccessService;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import tech.jhipster.config.JHipsterConstants;

/** Quando gira il controllo degli account predefiniti (B10, R1) e da dove legge la password (R10), senza database. */
class DefaultAccountsGuardTest {

    private static final String PROPERTY = "application.security.initial-admin-password";

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    private final UserAccessRepository userAccessRepository = mock(UserAccessRepository.class);

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withBean(UserAccessRepository.class, () -> userAccessRepository)
        .withBean(UserAccessService.class, () -> mock(UserAccessService.class))
        .withBean(PasswordEncoder.class, () -> passwordEncoder)
        .withBean(ApplicationProperties.class)
        .withUserConfiguration(DefaultAccountsGuard.class);

    @Test
    void productionContextShouldNotStartWithTheDefaultPassword() {
        saveDefaultAdmin();

        withProfile(JHipsterConstants.SPRING_PROFILE_PRODUCTION).run(context ->
            assertThat(context)
                .getFailure()
                .isInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("The administrator still has the default password: set INITIAL_ADMIN_PASSWORD")
        );
    }

    @Test
    void developmentContextShouldStartWithTheDefaultPassword() {
        saveDefaultAdmin();

        withProfile(JHipsterConstants.SPRING_PROFILE_DEVELOPMENT).run(context ->
            assertThat(context).hasNotFailed().doesNotHaveBean(DefaultAccountsGuard.class)
        );
    }

    @Test
    void productionShouldReadThePasswordFromTheEnvironment() throws IOException {
        assertThat(productionPassword(null)).isEmpty();
        assertThat(productionPassword("from-the-environment")).isEqualTo("from-the-environment");
    }

    private ApplicationContextRunner withProfile(String profile) {
        return runner.withInitializer(context -> context.getEnvironment().setActiveProfiles(profile));
    }

    private void saveDefaultAdmin() {
        User admin = new User();
        admin.setId(1L);
        admin.setLogin("admin");
        admin.setPassword(passwordEncoder.encode("admin"));
        admin.setActivated(true);
        when(userAccessRepository.lockUser(1L)).thenReturn(Optional.of(admin));
        when(userAccessRepository.findActiveUserIdsByAuthority(AuthoritiesConstants.ADMIN)).thenReturn(List.of(1L));
    }

    /** La proprietà di {@code application-prod.yml}, con la variabile d'ambiente indicata o senza. */
    private static String productionPassword(String variable) throws IOException {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().forEach(source -> environment.getPropertySources().remove(source.getName()));
        if (variable != null) {
            environment.getPropertySources().addFirst(new MapPropertySource("test", Map.of("INITIAL_ADMIN_PASSWORD", variable)));
        }
        for (PropertySource<?> source : new YamlPropertySourceLoader().load(
            "application-prod",
            new ClassPathResource("config/application-prod.yml")
        )) {
            environment.getPropertySources().addLast(source);
        }
        return environment.getProperty(PROPERTY);
    }
}
