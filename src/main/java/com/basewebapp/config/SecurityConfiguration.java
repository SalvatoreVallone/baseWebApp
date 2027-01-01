package com.basewebapp.config;

import static org.springframework.security.config.Customizer.withDefaults;

import com.basewebapp.management.SecurityMetersService;
import com.basewebapp.security.*;
import com.basewebapp.security.access.BasePermissions;
import com.basewebapp.web.filter.AccountRateLimitFilter;
import com.basewebapp.web.filter.ExternalLoginRateLimitFilter;
import com.basewebapp.web.filter.LoginRateLimitFilter;
import com.basewebapp.web.filter.SpaWebFilter;
import com.basewebapp.web.rest.errors.ProblemAccessDeniedHandler;
import com.basewebapp.web.rest.errors.ProblemAuthenticationEntryPoint;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import tech.jhipster.config.JHipsterProperties;

@Configuration
@EnableMethodSecurity(securedEnabled = true)
public class SecurityConfiguration {

    private final JHipsterProperties jHipsterProperties;

    private final LoginRateLimiter loginRateLimiter;

    private final AccountRateLimiter accountRateLimiter;

    private final ExternalLoginRateLimiter externalLoginRateLimiter;

    private final SecurityMetersService securityMetersService;

    private final ObjectProvider<ApiAuthorizationCustomizer> apiAuthorizationCustomizers;

    private final JwtAuthenticationConverter jwtAuthenticationConverter;

    public SecurityConfiguration(
        JHipsterProperties jHipsterProperties,
        LoginRateLimiter loginRateLimiter,
        AccountRateLimiter accountRateLimiter,
        ExternalLoginRateLimiter externalLoginRateLimiter,
        SecurityMetersService securityMetersService,
        ObjectProvider<ApiAuthorizationCustomizer> apiAuthorizationCustomizers,
        JwtAuthenticationConverter jwtAuthenticationConverter
    ) {
        this.jHipsterProperties = jHipsterProperties;
        this.loginRateLimiter = loginRateLimiter;
        this.accountRateLimiter = accountRateLimiter;
        this.externalLoginRateLimiter = externalLoginRateLimiter;
        this.securityMetersService = securityMetersService;
        this.apiAuthorizationCustomizers = apiAuthorizationCustomizers;
        this.jwtAuthenticationConverter = jwtAuthenticationConverter;
    }

    /**
     * BCrypt encoder: it accepts at most 72 bytes, the reason for {@code ManagedUserVM.PASSWORD_MAX_LENGTH}.
     *
     * @return the encoder of the user passwords.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Defines the main security chain: response headers, rate limits, access rules and JWT authentication, without session or
     * cookies. The only other one, in {@link ExternalLoginConfiguration}, handles the return from an external provider.
     * The first matching rule wins: the framework ones come first, then the {@link ApiAuthorizationCustomizer} beans, then the
     * defaults for {@code /api/v1/**} and {@code /api/**}.
     *
     * @param http the builder of the chain, provided by Spring Security.
     * @return the security chain.
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) {
        var authenticationEntryPoint = new ProblemAuthenticationEntryPoint();
        http.cors(withDefaults())
            .csrf(csrf -> csrf.disable())
            .addFilterAfter(new SpaWebFilter(), BasicAuthenticationFilter.class)
            // Hardening B2b: rate limit sui tentativi di autenticazione (brute-force /
            // credential stuffing). Vedi docs/sicurezza.md.
            .addFilterAfter(new LoginRateLimitFilter(loginRateLimiter, securityMetersService), BasicAuthenticationFilter.class)
            // Hardening B11: registrazione, reset, cambio password e creazione delegata degli utenti (B9c), con un
            // conteggio separato dal login.
            .addFilterAfter(new AccountRateLimitFilter(accountRateLimiter, securityMetersService), BasicAuthenticationFilter.class)
            // B13: avvii con un provider esterno, con un conteggio solo loro.
            .addFilterAfter(
                new ExternalLoginRateLimitFilter(externalLoginRateLimiter, securityMetersService),
                BasicAuthenticationFilter.class
            )
            .headers(headers ->
                SecurityHeaders.apply(
                    headers,
                    jHipsterProperties.getSecurity().getContentSecurityPolicy(),
                    ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN
                )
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
                    // B9b: ruoli e permessi li gestisce solo un amministratore; qui, e non fra i default, perché
                    // un customizer di un consumer non possa aprirli. Vedi docs/sicurezza.md §4.3.
                    .requestMatchers("/api/v1/roles/**", "/api/v1/permissions/**").hasAuthority(AuthoritiesConstants.ADMIN)
                    // B9c: gestione delegata degli utenti, chiusa agli altri qualunque sia il customizer di un consumer.
                    .requestMatchers("/api/v1/managed-users/**").hasAuthority(BasePermissions.USERS_MANAGE)
                    // B13: accesso con un provider esterno. Il ritorno dal provider sta in ExternalLoginConfiguration; senza
                    // provider attivi quel percorso cade nei default, come uno che non esiste.
                    .requestMatchers(HttpMethod.GET, "/api/v1/external-login/providers").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v1/external-login/*/start").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v1/external-login/complete").permitAll()
                    .requestMatchers("/api/v1/external-identities/**").authenticated()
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
                    // B12: una facciata admin senza @PreAuthorize nasce chiusa; un customizer può
                    // aprirne una singola area. Vedi docs/convenzioni-api.md §7.
                    .requestMatchers("/api/v1/admin/**").hasAuthority(AuthoritiesConstants.ADMIN)
                    .requestMatchers("/api/v1/**").authenticated()
                    // Hardening B7: default sicuro per i CRUD generati da JHipster (/api/<entità>):
                    // solo ADMIN, anche per un'entità senza @EntityAuthority. Vedi docs/sicurezza.md.
                    .requestMatchers("/api/**").hasAuthority(AuthoritiesConstants.ADMIN);
            })
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(exceptions ->
                exceptions.authenticationEntryPoint(authenticationEntryPoint).accessDeniedHandler(new ProblemAccessDeniedHandler())
            )
            // B9: ruoli e stato dell'utente dal database, non dal claim "auth". Vedi docs/sicurezza.md §4.2.
            .oauth2ResourceServer(oauth2 ->
                oauth2
                    .bearerTokenResolver(bearerTokenResolver())
                    .authenticationEntryPoint(authenticationEntryPoint)
                    .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
            );
        return http.build();
    }

    /**
     * B9: login, anche con un provider esterno (B13), registrazione, attivazione, reset della password e informazioni pubbliche ignorano il token. Il frontend lo
     * allega a ogni richiesta: senza, un token non più valido (scaduto, utente disattivato o
     * cancellato) farebbe rispondere {@code 401} anche a chi sta facendo un nuovo login.
     *
     * @return il resolver, che per quei percorsi non trova mai un token e per gli altri legge l'header
     *     {@code Authorization}
     */
    private static BearerTokenResolver bearerTokenResolver() {
        var paths = PathPatternRequestMatcher.withDefaults();
        RequestMatcher ignoresToken = new OrRequestMatcher(
            paths.matcher(HttpMethod.POST, "/api/authenticate"),
            paths.matcher("/api/register"),
            paths.matcher("/api/activate"),
            paths.matcher("/api/account/reset-password/init"),
            paths.matcher("/api/account/reset-password/finish"),
            paths.matcher(HttpMethod.GET, "/api/v1/external-login/providers"),
            paths.matcher(HttpMethod.POST, "/api/v1/external-login/*/start"),
            paths.matcher(HttpMethod.POST, "/api/v1/external-login/complete"),
            // La pagina lo legge all'apertura: un 401 porterebbe al login chi torna dal provider, senza l'esito.
            paths.matcher(HttpMethod.GET, "/management/info")
        );
        var defaultResolver = new DefaultBearerTokenResolver();
        return request -> ignoresToken.matches(request) ? null : defaultResolver.resolve(request);
    }
}
