package com.basewebapp.service.dto;

import java.time.Instant;

/**
 * Un account esterno collegato all'utente corrente (B13).
 *
 * @param provider identificatore del provider, per esempio {@code google}
 * @param linkedAt quando è stato collegato
 */
public record ExternalIdentityDTO(String provider, Instant linkedAt) {}
