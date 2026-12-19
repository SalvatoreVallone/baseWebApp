package com.basewebapp.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Chiamanti dei test delle autorizzazioni di B7: un utente e un admin con i ruoli dei dati iniziali. */
final class ApiAuthorizationTestCallers {

    static final RequestPostProcessor USER = user("user").authorities(new SimpleGrantedAuthority(AuthoritiesConstants.USER));

    static final RequestPostProcessor ADMIN = user("admin").authorities(
        new SimpleGrantedAuthority(AuthoritiesConstants.ADMIN),
        new SimpleGrantedAuthority(AuthoritiesConstants.USER)
    );

    private ApiAuthorizationTestCallers() {}
}
