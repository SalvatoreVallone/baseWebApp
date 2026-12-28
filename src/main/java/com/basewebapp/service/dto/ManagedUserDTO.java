package com.basewebapp.service.dto;

import com.basewebapp.domain.Authority;
import com.basewebapp.domain.User;
import java.time.Instant;
import java.util.List;

/**
 * Un utente come lo vede chi lo gestisce con {@code users.manage} (B9c). Senza id, che direbbe quanti utenti ci sono, e
 * senza chi lo ha creato o modificato, che può essere un utente non gestibile.
 *
 * @param login login, con cui si indica l'utente nelle altre richieste
 * @param firstName nome, {@code null} se non c'è
 * @param lastName cognome, {@code null} se non c'è
 * @param email email, {@code null} se non c'è
 * @param activated falso se l'account è disattivato
 * @param langKey lingua
 * @param createdDate quando è stato creato
 * @param roles codici dei ruoli in ordine alfabetico, tutti gestibili da chi legge
 */
public record ManagedUserDTO(
    String login,
    String firstName,
    String lastName,
    String email,
    boolean activated,
    String langKey,
    Instant createdDate,
    List<String> roles
) {
    public ManagedUserDTO {
        roles = List.copyOf(roles);
    }

    public ManagedUserDTO(User user) {
        this(
            user.getLogin(),
            user.getFirstName(),
            user.getLastName(),
            user.getEmail(),
            user.isActivated(),
            user.getLangKey(),
            user.getCreatedDate(),
            user.getAuthorities().stream().map(Authority::getName).sorted().toList()
        );
    }
}
