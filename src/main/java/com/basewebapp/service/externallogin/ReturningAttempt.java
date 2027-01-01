package com.basewebapp.service.externallogin;

import com.basewebapp.domain.ExternalLoginAttempt.Purpose;

/**
 * Un tentativo preso al ritorno dal provider (B13): da qui in poi nessun altro ritorno lo può usare.
 *
 * @param id id del tentativo
 * @param purpose che cosa aveva chiesto la persona
 * @param userId l'utente a cui collegare l'identità, {@code null} per un accesso
 * @param langKey lingua della pagina di partenza, {@code null} se sconosciuta
 * @param authorization i valori della partenza, completi
 */
public record ReturningAttempt(Long id, Purpose purpose, Long userId, String langKey, ExternalAuthorization authorization) {}
