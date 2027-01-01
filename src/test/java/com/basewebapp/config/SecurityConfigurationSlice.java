package com.basewebapp.config;

import com.basewebapp.management.SecurityMetersService;
import com.basewebapp.security.AccountRateLimiter;
import com.basewebapp.security.ExternalLoginRateLimiter;
import com.basewebapp.security.LoginRateLimiter;
import com.basewebapp.security.TokenIssuer;
import com.basewebapp.security.access.PermissionCatalog;
import com.basewebapp.security.access.TestUserAccessService;
import com.basewebapp.web.rest.AuthenticateController;
import org.springframework.context.annotation.Import;
import tech.jhipster.config.JHipsterProperties;

/**
 * Collaboratori di {@link SecurityConfiguration} per i contesti "a fette" (senza component scan né
 * database): unico elenco condiviso da {@code @AuthenticationIntegrationTest} e da
 * {@code ForwardedHeadersIT}. Ogni nuovo collaboratore di {@link SecurityConfiguration} va aggiunto
 * qui (lezione di B2c1: senza, il contesto non parte e gli IT si rompono tutti insieme).
 *
 * <p>Volutamente <strong>non</strong> {@code @Configuration}: il component scan dei test con
 * contesto completo non deve raccoglierla, altrimenti registrerebbe una seconda volta gli stessi
 * bean. La si usa solo elencandola in {@code @SpringBootTest(classes = ...)}.</p>
 */
@Import({
    JHipsterProperties.class,
    ApplicationProperties.class,
    WebConfigurer.class,
    SecurityConfiguration.class,
    SecurityJwtConfiguration.class,
    SecurityMetersService.class,
    LoginRateLimiter.class,
    AccountRateLimiter.class,
    // B9: ruoli e stato degli utenti; senza database li dà un elenco fisso.
    TestUserAccessService.class,
    // B9b: i permessi dichiarati dal test, che la matrice degli accessi confronta con le sue eccezioni.
    PermissionCatalog.class,
    // B13: limite degli avvii con un provider esterno, ed emissione del token comune ai due accessi.
    ExternalLoginRateLimiter.class,
    TokenIssuer.class,
    AuthenticateController.class,
})
public final class SecurityConfigurationSlice {

    private SecurityConfigurationSlice() {}
}
