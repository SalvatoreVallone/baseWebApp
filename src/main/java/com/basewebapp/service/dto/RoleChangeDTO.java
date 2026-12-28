package com.basewebapp.service.dto;

import com.basewebapp.domain.AppRole;
import com.basewebapp.security.access.PermissionRegistry;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;

/**
 * Dati per creare o modificare un ruolo (B9b). Sostituiscono tutti quelli attuali.
 *
 * @param name nome unico, senza distinzione fra maiuscole e minuscole
 * @param description descrizione facoltativa
 * @param parentCode codice del padre; {@code null} o assente per un ruolo amministratore
 * @param permissions permessi del ruolo; per un ruolo amministratore si ignorano, perché li ha tutti
 * @param confirmAdministrator conferma che il ruolo diventi amministratore: serve quando non lo era, assente vale no
 * @param confirmCascade conferma che i ruoli sottostanti perdano i permessi tolti a questo; serve solo in modifica,
 *     assente vale no
 * @param version versione letta, obbligatoria in modifica e ignorata in creazione: una vecchia fa rifiutare la modifica
 */
public record RoleChangeDTO(
    @NotBlank @Size(max = AppRole.NAME_MAX_LENGTH) @Pattern(regexp = AppRole.TEXT_REGEX) @Pattern(regexp = AppRole.NAME_REGEX) String name,
    @Size(max = AppRole.DESCRIPTION_MAX_LENGTH) @Pattern(regexp = AppRole.TEXT_REGEX) String description,
    @Pattern(regexp = AppRole.CODE_REGEX) String parentCode,
    @NotNull
    @Size(max = 1000)
    Set<@NotNull @Size(max = PermissionRegistry.CODE_MAX_LENGTH) @Pattern(regexp = PermissionRegistry.CODE_REGEX) String> permissions,
    Boolean confirmAdministrator,
    Boolean confirmCascade,
    Long version
) {
    public RoleChangeDTO {
        name = AppRole.normalizeText(name);
        // Assenti nel corpo valgono come non confermati.
        confirmAdministrator = Boolean.TRUE.equals(confirmAdministrator);
        confirmCascade = Boolean.TRUE.equals(confirmCascade);
        description = AppRole.normalizeText(description);
        description = description == null || description.isEmpty() ? null : description;
    }
}
