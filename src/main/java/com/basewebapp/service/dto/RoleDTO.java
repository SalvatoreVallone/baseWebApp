package com.basewebapp.service.dto;

import java.util.List;

/**
 * Un ruolo come lo vede un amministratore (B9b).
 *
 * @param code codice, assegnato agli utenti e mai cambiato
 * @param name nome mostrato; per i ruoli di sistema è fisso e in inglese
 * @param description descrizione, {@code null} se non c'è
 * @param parentCode codice del padre, {@code null} per i ruoli amministratore e per {@code ROLE_USER}
 * @param system vero per {@code ROLE_ADMIN} e {@code ROLE_USER}, che non si modificano
 * @param administrator vero se il ruolo è in radice: ha tutti i permessi
 * @param permissions permessi effettivi in ordine alfabetico: tutti quelli del catalogo per un amministratore
 * @param unknownPermissions permessi salvati che non esistono più nel codice: si ignorano e si perdono alla prossima modifica
 * @param userCount quanti utenti lo hanno, compresi quelli disattivati
 * @param version versione da rimandare nella modifica
 */
public record RoleDTO(
    String code,
    String name,
    String description,
    String parentCode,
    boolean system,
    boolean administrator,
    List<String> permissions,
    List<String> unknownPermissions,
    long userCount,
    Long version
) {
    public RoleDTO {
        permissions = List.copyOf(permissions);
        unknownPermissions = List.copyOf(unknownPermissions);
    }
}
