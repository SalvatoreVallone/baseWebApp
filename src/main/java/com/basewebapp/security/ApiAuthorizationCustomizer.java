package com.basewebapp.security;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;

/**
 * Regole di autorizzazione aggiunte da una webapp che usa la base (B7, punto di estensione).
 *
 * <p>Di default ogni endpoint sotto {@code /api/**} che non sia di framework né sotto
 * {@code /api/v1/**} (in pratica i CRUD generati da JHipster) richiede {@code ROLE_ADMIN}, e
 * {@code /api/v1/**} richiede l'autenticazione, tranne {@code /api/v1/admin/**}, che richiede
 * {@code ROLE_ADMIN} (B12). Un consumer apre esplicitamente quello che serve
 * dichiarando uno o più bean di questo tipo, senza modificare
 * {@code com.basewebapp.config.SecurityConfiguration} né il codice generato.</p>
 *
 * <p><strong>Posizione delle regole.</strong> {@code SecurityConfiguration} applica i customizer,
 * nell'ordine dato da {@code @Order}, <em>dopo</em> le regole di framework (risorse statiche ed
 * endpoint pubblici, {@code /api/admin/**}, {@code /api/account/**}, {@code GET /api/users},
 * {@code /api/v1/roles/**} e {@code /api/v1/permissions/**} (B9b),
 * {@code /v3/api-docs/**}, {@code /management/**}) e <em>prima</em> dei default
 * ({@code GET /api/v1/version} pubblico, {@code /api/v1/admin/**} {@code ROLE_ADMIN},
 * {@code /api/v1/**} autenticato, {@code /api/**} {@code ROLE_ADMIN}). Poiché vince la prima regola che corrisponde, un customizer non può
 * scavalcare le regole di framework: un matcher su {@code /api/admin/**} o su
 * {@code /management/**} non ha effetto.</p>
 *
 * <p><strong>Entità generate.</strong> Le entità del JDL si annotano con
 * {@code @EntityAuthority(ROLE_ADMIN)}, quindi i loro controller hanno anche un
 * {@code @PreAuthorize} admin: per aprire le letture a {@code ROLE_USER} servono sia
 * {@code @EntityReadAuthority(ROLE_USER)} nel JDL sia la regola qui (vedi
 * {@code docs/guida-entita-jdl.md} §4).</p>
 *
 * <p><strong>Divieto di {@code anyRequest()}.</strong> Dopo i customizer {@code SecurityConfiguration}
 * aggiunge altri matcher: un customizer che chiama {@code anyRequest()} fa fallire l'avvio
 * dell'applicazione (Spring Security non accetta matcher dopo {@code anyRequest()}).</p>
 *
 * <p>Ogni endpoint aperto da un customizer va dichiarato fra le eccezioni del test della matrice
 * degli accessi ({@code AbstractApiAuthorizationMatrixIT}), altrimenti il test fallisce.</p>
 *
 * <p>Esempio, in una classe {@code @Configuration} del consumer:</p>
 *
 * <pre>{@code
 * @Bean
 * @Order(10)
 * ApiAuthorizationCustomizer publicSiteRules() {
 *     return authz -> authz
 *         .requestMatchers(HttpMethod.GET, "/api/v1/public/**").permitAll()
 *         .requestMatchers(HttpMethod.GET, "/api/menu-items/**").hasAuthority(AuthoritiesConstants.USER);
 * }
 * }</pre>
 *
 * <p>Per aprire un'area a un permesso (B9b) si usa {@code hasAuthority("invoices.read")}, con il permesso dichiarato in
 * un {@link com.basewebapp.security.access.PermissionContributor}: gli amministratori lo hanno sempre.</p>
 *
 * <p>Vedi {@code docs/convenzioni-api.md} §7 e {@code docs/sicurezza.md} §2.</p>
 */
@FunctionalInterface
public interface ApiAuthorizationCustomizer {
    /**
     * Aggiunge le regole del consumer al registro delle autorizzazioni.
     *
     * @param authz registro delle regole di {@code authorizeHttpRequests}; non chiamare
     *     {@code anyRequest()}.
     */
    void customize(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry authz);
}
