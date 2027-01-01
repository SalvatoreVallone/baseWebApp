package com.basewebapp.service.externallogin;

import com.basewebapp.domain.ExternalLoginAttempt.Status;

/**
 * Un tentativo finito e già cancellato dal database (B13): l'esito si consegna una volta sola.
 *
 * @param provider identificatore del provider
 * @param status l'esito
 * @param userId l'utente entrato o che ha collegato l'identità, {@code null} negli altri casi
 * @param rememberMe vero se la persona ha chiesto di restare collegata
 */
public record FinishedAttempt(String provider, Status status, Long userId, boolean rememberMe) {}
