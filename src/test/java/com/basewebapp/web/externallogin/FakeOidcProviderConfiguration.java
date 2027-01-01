package com.basewebapp.web.externallogin;

import com.basewebapp.aop.logging.LoggingAspect;
import com.basewebapp.config.ApplicationProperties;
import com.basewebapp.security.ExternalLoginProviders;
import com.basewebapp.security.GoogleClientRegistration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;

/**
 * Sostituisce la definizione di Google con quella del {@link FakeOidcProvider}: in produzione gli endpoint non si possono
 * cambiare. Registra anche l'aspetto che in dev scrive nei log gli argomenti di ogni metodo.
 */
@TestConfiguration
public class FakeOidcProviderConfiguration {

    @Bean
    @Primary
    ExternalLoginProviders fakeExternalLoginProviders(ApplicationProperties applicationProperties) {
        return new ExternalLoginProviders(
            GoogleClientRegistration.from(applicationProperties.getSecurity().getExternalLogin())
                .map(FakeOidcProvider.INSTANCE::pointHere)
                .stream()
                .toList()
        );
    }

    @Bean
    LoggingAspect loggingAspect(Environment env) {
        return new LoggingAspect(env);
    }
}
