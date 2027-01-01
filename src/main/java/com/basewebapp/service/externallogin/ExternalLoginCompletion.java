package com.basewebapp.service.externallogin;

import com.basewebapp.security.DomainUserDetailsService.UserWithId;

/**
 * L'esito positivo da consegnare alla pagina (B13).
 *
 * @param provider identificatore del provider
 * @param user l'utente che entra, con i ruoli di adesso; {@code null} per un collegamento da confermare
 * @param rememberMe vero se la persona ha chiesto di restare collegata
 */
public record ExternalLoginCompletion(String provider, UserWithId user, boolean rememberMe) {}
