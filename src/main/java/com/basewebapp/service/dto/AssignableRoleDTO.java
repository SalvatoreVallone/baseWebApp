package com.basewebapp.service.dto;

import com.basewebapp.domain.AppRole;

/**
 * Un ruolo che chi ha {@code users.manage} può assegnare (B9c). Senza il numero di utenti, che conterebbe anche quelli
 * non gestibili.
 *
 * @param code codice, da usare nelle richieste
 * @param name nome mostrato
 * @param description descrizione, {@code null} se non c'è
 * @param parentCode codice del padre; per i primi dell'elenco è il ruolo di chi legge, che non si può assegnare
 * @param administrator vero per un ruolo in radice, che solo un amministratore può assegnare
 */
public record AssignableRoleDTO(String code, String name, String description, String parentCode, boolean administrator) {
    public AssignableRoleDTO(AppRole role) {
        this(role.getCode(), role.getName(), role.getDescription(), role.getParentCode(), role.isAdministrator());
    }
}
