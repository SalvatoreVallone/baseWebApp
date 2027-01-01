package com.basewebapp.service.dto;

import java.util.List;

/**
 * Gli account esterni dell'utente corrente (B13).
 *
 * @param linkAllowed falso per un amministratore, che entra solo con la password
 * @param identities gli account collegati, vuoto se non ce ne sono
 */
public record ExternalIdentitiesDTO(boolean linkAllowed, List<ExternalIdentityDTO> identities) {
    public ExternalIdentitiesDTO {
        identities = List.copyOf(identities);
    }
}
