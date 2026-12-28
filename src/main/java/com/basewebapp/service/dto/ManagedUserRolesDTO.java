package com.basewebapp.service.dto;

import com.basewebapp.domain.AppRole;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;

/**
 * I ruoli nuovi di un utente (B9c), che sostituiscono tutti quelli attuali.
 *
 * @param roles codici dei ruoli, almeno uno: senza, l'utente non sarebbe più gestibile
 */
public record ManagedUserRolesDTO(@NotEmpty @Size(max = MAX_ROLES) Set<@NotNull @Pattern(regexp = AppRole.CODE_REGEX) String> roles) {
    /** Quanti ruoli al massimo in una richiesta. */
    public static final int MAX_ROLES = 1000;
}
