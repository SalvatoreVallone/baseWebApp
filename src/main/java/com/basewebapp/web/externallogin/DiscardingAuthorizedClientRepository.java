package com.basewebapp.web.externallogin;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;

/**
 * Butta i token di accesso del provider (B13): l'app non chiama le sue API. Il deposito predefinito di Spring Security li
 * terrebbe in memoria senza scadenza.
 */
public class DiscardingAuthorizedClientRepository implements OAuth2AuthorizedClientRepository {

    /** Nulla da trovare: nessun token viene conservato. */
    @Override
    public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(
        String clientRegistrationId,
        Authentication principal,
        HttpServletRequest request
    ) {
        return null;
    }

    /** Non conserva nulla. */
    @Override
    public void saveAuthorizedClient(
        OAuth2AuthorizedClient authorizedClient,
        Authentication principal,
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        // Di proposito: vedi il Javadoc della classe.
    }

    /** Nulla da togliere. */
    @Override
    public void removeAuthorizedClient(
        String clientRegistrationId,
        Authentication principal,
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        // Di proposito: vedi il Javadoc della classe.
    }
}
