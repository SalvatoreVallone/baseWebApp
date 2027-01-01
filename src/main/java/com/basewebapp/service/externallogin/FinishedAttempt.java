package com.basewebapp.service.externallogin;

import com.basewebapp.domain.ExternalLoginAttempt.Status;

/**
 * Un tentativo finito (B13), già cancellato dal database perché l'esito si consegna una volta sola. Resta solo un collegamento
 * in attesa della conferma.
 *
 * @param provider identificatore del provider
 * @param status l'esito
 * @param userId l'utente entrato o che ha avviato il collegamento, {@code null} negli altri casi
 * @param rememberMe vero se la persona ha chiesto di restare collegata
 */
public record FinishedAttempt(String provider, Status status, Long userId, boolean rememberMe) {}
