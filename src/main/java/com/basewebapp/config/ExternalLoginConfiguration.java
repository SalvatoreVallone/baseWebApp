package com.basewebapp.config;

import static org.springframework.security.config.Customizer.withDefaults;

import com.basewebapp.config.ApplicationProperties.Security.ExternalLogin;
import com.basewebapp.security.ExternalLoginProviders;
import com.basewebapp.security.GoogleClientRegistration;
import com.basewebapp.service.externallogin.ExternalLoginAttempts;
import com.basewebapp.service.externallogin.ExternalLoginService;
import com.basewebapp.web.externallogin.AttemptAuthorizationRequestRepository;
import com.basewebapp.web.externallogin.DiscardingAuthorizedClientRepository;
import com.basewebapp.web.externallogin.ExternalLoginReturnHandler;
import com.basewebapp.web.rest.errors.ProblemAuthenticationEntryPoint;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenDecoderFactory;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenValidator;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoderFactory;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import tech.jhipster.config.JHipsterProperties;

/**
 * Accesso con un provider esterno (B13): i provider attivi e, solo se ce n'è almeno uno, la catena di sicurezza del ritorno.
 * Vedi {@code docs/sicurezza.md}.
 *
 * <p>Nessun bean di tipo {@code ClientRegistrationRepository}: accenderebbe l'autoconfigurazione di Spring Boot, che qui deve
 * restare inerte (vedi {@link ExternalLoginProviders}).</p>
 */
@Configuration
public class ExternalLoginConfiguration {

    private static final String GOOGLE_PROPERTIES = "application.security.external-login.google";

    /**
     * I provider attivi.
     *
     * @param applicationProperties la configurazione dell'app
     * @return i provider, vuoto senza credenziali
     * @throws IllegalStateException se di un provider c'è una sola credenziale: l'app non parte
     */
    @Bean
    public ExternalLoginProviders externalLoginProviders(ApplicationProperties applicationProperties) {
        return new ExternalLoginProviders(
            GoogleClientRegistration.from(applicationProperties.getSecurity().getExternalLogin()).stream().toList()
        );
    }

    /** Il ritorno dal provider; senza provider attivi non esiste e il percorso resta alla catena principale. */
    @Configuration
    @Conditional(ActiveProviderCondition.class)
    public static class ReturnConfiguration {

        private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);

        private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

        /**
         * La catena del ritorno, che viene prima di quella principale e vale solo per quel percorso. Riceve il codice, lo
         * scambia con il token d'identità, lo verifica e porta alla pagina di ritorno. Qui non si entra nell'app: il token
         * dell'app lo ritira la pagina.
         *
         * @param http il costruttore della catena
         * @param jHipsterProperties la configurazione, da cui viene la CSP
         * @param providers i provider attivi
         * @param attempts i tentativi in corso
         * @param externalLoginService il servizio che registra l'esito
         * @return la catena
         */
        @Bean
        @Order(1)
        public SecurityFilterChain externalLoginReturnFilterChain(
            HttpSecurity http,
            JHipsterProperties jHipsterProperties,
            ExternalLoginProviders providers,
            ExternalLoginAttempts attempts,
            ExternalLoginService externalLoginService
        ) {
            var returnHandler = new ExternalLoginReturnHandler(externalLoginService, providers);
            http.securityMatcher(
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, AttemptAuthorizationRequestRepository.CALLBACK_PATH)
            )
                .cors(withDefaults())
                // Lo protegge lo state, che deve essere quello del tentativo legato al cookie.
                .csrf(csrf -> csrf.disable())
                .headers(headers ->
                    // L'indirizzo di ritorno contiene il codice: nessuna pagina deve poterlo riferire ad altri.
                    SecurityHeaders.apply(headers, jHipsterProperties.getSecurity().getContentSecurityPolicy(), ReferrerPolicy.NO_REFERRER)
                )
                .authorizeHttpRequests(authz -> authz.anyRequest().denyAll())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(new ProblemAuthenticationEntryPoint()))
                .oauth2Login(login ->
                    login
                        .loginPage(ExternalLoginReturnHandler.RETURN_PAGE)
                        .loginProcessingUrl(AttemptAuthorizationRequestRepository.CALLBACK_PATH)
                        .clientRegistrationRepository(providers::find)
                        .authorizedClientRepository(new DiscardingAuthorizedClientRepository())
                        .authorizationEndpoint(authorization ->
                            authorization.authorizationRequestRepository(new AttemptAuthorizationRequestRepository(attempts, providers))
                        )
                        .tokenEndpoint(token -> token.accessTokenResponseClient(accessTokenResponseClient()))
                        .successHandler(returnHandler)
                        .failureHandler(returnHandler)
                );
            return http.build();
        }

        /**
         * Verifica i token d'identità: firma RS256 con le chiavi del provider, {@code iss}, {@code aud}, {@code azp} e
         * scadenza; il {@code nonce} lo controlla Spring Security. Sostituisce {@code OidcIdTokenDecoderFactory}, che non
         * permette di impostare i tempi massimi. Deve essere un bean: {@code oauth2Login} lo cerca solo lì.
         *
         * @return la fabbrica, con un solo verificatore per provider perché conservi le chiavi già lette
         */
        @Bean
        public JwtDecoderFactory<ClientRegistration> externalIdTokenDecoderFactory() {
            Map<String, JwtDecoder> decoders = new ConcurrentHashMap<>();
            return registration -> decoders.computeIfAbsent(registration.getRegistrationId(), id -> idTokenDecoder(registration));
        }

        /**
         * Il verificatore dei token d'identità di un provider.
         *
         * @param registration la definizione del provider
         * @return il verificatore
         */
        private static JwtDecoder idTokenDecoder(ClientRegistration registration) {
            NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSource(keys(registration)).jwsAlgorithm(SignatureAlgorithm.RS256).build();
            decoder.setJwtValidator(
                JwtValidators.createDefaultWithValidators(
                    new OidcIdTokenValidator(registration),
                    new JwtClaimValidator<String>(JwtClaimNames.SUB, StringUtils::hasText)
                )
            );
            decoder.setClaimSetConverter(OidcIdTokenDecoderFactory.createDefaultClaimTypeConverter());
            return token -> {
                try {
                    return decoder.decode(token);
                } catch (IllegalArgumentException e) {
                    // Per esempio un iss che non è un indirizzo: Spring Security non lo tratta come un token non valido.
                    throw new BadJwtException("Unreadable claim in the ID token", e);
                }
            };
        }

        /**
         * Le chiavi pubbliche del provider, lette quando servono e tenute per qualche minuto.
         *
         * @param registration la definizione del provider
         * @return la sorgente delle chiavi, con gli stessi tempi massimi dello scambio del codice
         * @throws IllegalStateException se l'indirizzo delle chiavi non è valido: è scritto nel codice
         */
        private static JWKSource<SecurityContext> keys(ClientRegistration registration) {
            try {
                return JWKSourceBuilder.create(
                    URI.create(registration.getProviderDetails().getJwkSetUri()).toURL(),
                    new DefaultResourceRetriever(
                        Math.toIntExact(CONNECT_TIMEOUT.toMillis()),
                        Math.toIntExact(READ_TIMEOUT.toMillis()),
                        JWKSourceBuilder.DEFAULT_HTTP_SIZE_LIMIT
                    )
                )
                    // Userebbe un thread proprio, che resterebbe vivo allo spegnimento dell'app.
                    .refreshAheadCache(false)
                    .build();
            } catch (MalformedURLException e) {
                throw new IllegalStateException("Invalid JWK Set URI", e);
            }
        }

        /**
         * Chiede al provider i token in cambio del codice, con tempi massimi.
         *
         * @return il client, che rifiuta una risposta senza un token d'identità leggibile
         */
        private static OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> accessTokenResponseClient() {
            var errorHandler = new OAuth2ErrorResponseErrorHandler();
            var client = new RestClientAuthorizationCodeTokenResponseClient();
            client.setRestClient(
                RestClient.builder()
                    .requestFactory(requestFactory())
                    .configureMessageConverters(converters -> {
                        converters.addCustomConverter(new FormHttpMessageConverter());
                        converters.addCustomConverter(new OAuth2AccessTokenResponseHttpMessageConverter());
                    })
                    .defaultStatusHandler(HttpStatusCode::isError, (request, response) ->
                        errorHandler.handleError(request.getURI(), request.getMethod(), response)
                    )
                    .build()
            );
            return request -> {
                OAuth2AccessTokenResponse response = client.getTokenResponse(request);
                if (!(response.getAdditionalParameters().get(OidcParameterNames.ID_TOKEN) instanceof String idToken) || idToken.isBlank()) {
                    // Spring Security uscirebbe con un errore che nessun gestore riconosce, e la persona vedrebbe un 500.
                    throw new OAuth2AuthorizationException(new OAuth2Error("invalid_id_token"));
                }
                return response;
            };
        }

        /**
         * Connessioni verso il provider che non restano appese: un provider lento non deve consumare i thread dell'app.
         *
         * @return la fabbrica delle richieste, che non segue i redirect
         */
        private static ClientHttpRequestFactory requestFactory() {
            var requestFactory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
            requestFactory.setReadTimeout(READ_TIMEOUT);
            return requestFactory;
        }
    }

    /** Vera se c'è almeno un provider con entrambe le credenziali. */
    static class ActiveProviderCondition implements Condition {

        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return Binder.get(context.getEnvironment())
                .bind(GOOGLE_PROPERTIES, ExternalLogin.Credentials.class)
                .map(google -> StringUtils.hasText(google.getClientId()) && StringUtils.hasText(google.getClientSecret()))
                .orElse(false);
        }
    }
}
