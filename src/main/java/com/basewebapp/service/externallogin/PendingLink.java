package com.basewebapp.service.externallogin;

/**
 * Un collegamento in attesa di conferma, già tolto dal database (B13): chiunque lo abbia preso, non si può riprovare.
 *
 * @param userId l'utente che lo ha avviato scrivendo la password
 * @param identity l'identità verificata al ritorno, senza email né nome
 */
public record PendingLink(Long userId, ExternalIdentity identity) {}
