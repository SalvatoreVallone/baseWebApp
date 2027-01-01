package com.basewebapp.config;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer.FrameOptionsConfig;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;

/** Header di sicurezza delle risposte, uguali in tutte le catene tranne {@code Referrer-Policy}. */
final class SecurityHeaders {

    private SecurityHeaders() {}

    /**
     * Imposta gli header di una catena.
     *
     * @param headers gli header della catena
     * @param contentSecurityPolicy la CSP configurata
     * @param referrerPolicy che cosa dice il browser agli altri siti della pagina di partenza
     */
    static void apply(HeadersConfigurer<HttpSecurity> headers, String contentSecurityPolicy, ReferrerPolicy referrerPolicy) {
        headers
            .contentSecurityPolicy(csp -> csp.policyDirectives(contentSecurityPolicy))
            .frameOptions(FrameOptionsConfig::sameOrigin)
            .referrerPolicy(referrer -> referrer.policy(referrerPolicy))
            .permissionsPolicyHeader(permissions ->
                permissions.policy(
                    "camera=(), fullscreen=(self), geolocation=(), gyroscope=(), magnetometer=(), microphone=(), midi=(), payment=(), sync-xhr=()"
                )
            )
            // HSTS esplicito: forza HTTPS per 1 anno (attivo solo su connessioni sicure).
            // Hardening B2 — vedi docs/sicurezza.md.
            .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000));
    }
}
