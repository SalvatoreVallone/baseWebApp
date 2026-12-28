package com.basewebapp.service.dto;

import com.basewebapp.config.Constants;
import com.basewebapp.domain.AppRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;

/**
 * Dati per creare un utente con {@code users.manage} (B9c).
 *
 * @param login login unico; le maiuscole diventano minuscole
 * @param firstName nome facoltativo
 * @param lastName cognome facoltativo
 * @param email email unica, obbligatoria: riceve il link per scegliere la password
 * @param langKey lingua; assente o sconosciuta vale quella predefinita
 * @param roles codici dei ruoli, almeno uno
 */
public record ManagedUserCreationDTO(
    @NotBlank @Pattern(regexp = Constants.LOGIN_REGEX) @Size(min = 1, max = 50) String login,
    @Size(max = 50) @Pattern(regexp = AppRole.TEXT_REGEX) String firstName,
    @Size(max = 50) @Pattern(regexp = AppRole.TEXT_REGEX) String lastName,
    @NotBlank @Email @Size(min = 5, max = 254) String email,
    @Size(min = 2, max = 10) String langKey,
    @NotEmpty @Size(max = ManagedUserRolesDTO.MAX_ROLES) Set<@NotNull @Pattern(regexp = AppRole.CODE_REGEX) String> roles
) {}
