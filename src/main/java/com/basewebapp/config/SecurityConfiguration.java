package com.basewebapp.config;

import static org.springframework.security.config.Customizer.withDefaults;

import com.basewebapp.management.SecurityMetersService;
import com.basewebapp.security.*;
import com.basewebapp.web.filter.LoginRateLimitFilter;
import com.basewebapp.web.filter.SpaWebFilter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer.FrameOptionsConfig;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import tech.jhipster.config.JHipsterProperties;

@Configuration
@EnableMethodSecurity(securedEnabled = true)
public class SecurityConfiguration {

    private final JHipsterProperties jHipsterProperties;

    private final LoginRateLimiter loginRateLimiter;

    private final SecurityMetersService securityMetersService;

    private final ObjectProvider<ApiAuthorizationCustomizer> apiAuthorizationCustomizers;

    public SecurityConfiguration(
        JHipsterProperties jHipsterProperties,
        LoginRateLimiter loginRateLimiter,
        SecurityMetersService securityMetersService,
        ObjectProvider<ApiAuthorizationCustomizer> apiAuthorizationCustomizers
    ) {
        this.jHipsterProperties = jHipsterProperties;
        this.loginRateLimiter = loginRateLimiter;
        this.securityMetersService = securityMetersService;
        this.apiAuthorizationCustomizers = apiAuthorizationCustomizers;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) {
        http.cors(withDefaults())
            .csrf(csrf -> csrf.disable())
            .addFilterAfter(new SpaWebFilter(), BasicAuthenticationFilter.class)
            // Hardening B2b: rate limit sui tentativi di autenticazione (brute-force /
            // credential stuffing). Vedi docs/sicurezza.md.
            .addFilterAfter(new LoginRateLimitFilter(loginRateLimiter, securityMetersService), BasicAuthenticationFilter.class)
            .headers(headers ->
                headers
                    .contentSecurityPolicy(csp -> csp.policyDirectives(jHipsterProperties.getSecurity().getContentSecurityPolicy()))
                    .frameOptions(FrameOptionsConfig::sameOrigin)
                    .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                    .permissionsPolicyHeader(permissions ->
                        permissions.policy(
                            "camera=(), fullscreen=(self), geolocation=(), gyroscope=(), magnetometer=(), microphone=(), midi=(), payment=(), sync-xhr=()"
                        )
                    )
                    // HSTS esplicito: forza HTTPS per 1 anno (attivo solo su connessioni sicure).
                    // Hardening B2 — vedi docs/sicurezza.md.
                    .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000))
            )
            .authorizeHttpRequests(authz -> {
                // prettier-ignore
                authz
                    .requestMatchers("/index.html", "/*.js", "/*.txt", "/*.json", "/*.map", "/*.css").permitAll()
                    .requestMatchers("/*.ico", "/*.png", "/*.svg", "/*.webapp").permitAll()
                    .requestMatchers("/content/**").permitAll()
                    .requestMatchers("/resources/**").permitAll()
                    .requestMatchers("/swagger-ui/**").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/authenticate").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/authenticate").permitAll()
                    .requestMatchers("/api/register").permitAll()
                    .requestMatchers("/api/activate").permitAll()
                    .requestMatchers("/api/account/reset-password/init").permitAll()
                    .requestMatchers("/api/account/reset-password/finish").permitAll()
                    .requestMatchers("/api/admin/**").hasAuthority(AuthoritiesConstants.ADMIN)
                    // Hardening B7: gli endpoint di framework sotto /api restano come prima con
                    // matcher espliciti, così non cadono nel default ADMIN di /api/** qui sotto.
                    // GET /api/users (elenco degli utenti) è riservato agli admin.
                    // Vedi docs/sicurezza.md.
                    .requestMatchers("/api/account/**").authenticated()
                    .requestMatchers(HttpMethod.GET, "/api/users").hasAuthority(AuthoritiesConstants.ADMIN)
                    // Hardening B7: documentazione OpenAPI e actuator prima delle regole dei consumer,
                    // che quindi non possono aprirli. Vedi docs/sicurezza.md.
                    .requestMatchers("/v3/api-docs/**").hasAuthority(AuthoritiesConstants.ADMIN)
                    .requestMatchers("/management/health").permitAll()
                    .requestMatchers("/management/health/**").permitAll()
                    .requestMatchers("/management/info").permitAll()
                    // Hardening B2: /management/prometheus NON è più pubblico (evita leak di metriche
                    // interne); ricade sotto la regola ADMIN seguente. Vedi docs/sicurezza.md.
                    .requestMatchers("/management/**").hasAuthority(AuthoritiesConstants.ADMIN);
                // Hardening B7: regole dei consumer (bean ApiAuthorizationCustomizer, in ordine
                // @Order), dopo quelle di framework, che quindi non possono scavalcare, e prima
                // dei default. Vedi docs/sicurezza.md.
                apiAuthorizationCustomizers.orderedStream().forEach(customizer -> customizer.customize(authz));
                // prettier-ignore
                authz
                    .requestMatchers(HttpMethod.GET, "/api/v1/version").permitAll()
                    .requestMatchers("/api/v1/**").authenticated()
                    // Hardening B7: default sicuro per i CRUD generati da JHipster (/api/<entità>):
                    // solo ADMIN, anche per un'entità senza @EntityAuthority. Vedi docs/sicurezza.md.
                    .requestMatchers("/api/**").hasAuthority(AuthoritiesConstants.ADMIN);
            })
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(exceptions ->
                exceptions
                    .authenticationEntryPoint(new BearerTokenAuthenticationEntryPoint())
                    .accessDeniedHandler(new BearerTokenAccessDeniedHandler())
            )
            .oauth2ResourceServer(oauth2 -> oauth2.jwt(withDefaults()));
        return http.build();
    }
}
