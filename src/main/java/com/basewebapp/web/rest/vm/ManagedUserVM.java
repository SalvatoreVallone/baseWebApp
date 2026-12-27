package com.basewebapp.web.rest.vm;

import com.basewebapp.service.dto.AdminUserDTO;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * View Model extending the AdminUserDTO, which is meant to be used in the user management UI.
 */
public class ManagedUserVM extends AdminUserDTO {

    public static final int PASSWORD_MIN_LENGTH = 4;

    // The most BCrypt accepts
    public static final int PASSWORD_MAX_LENGTH = 72;

    @Size(min = PASSWORD_MIN_LENGTH, max = PASSWORD_MAX_LENGTH)
    private String password;

    public ManagedUserVM() {
        // Empty constructor needed for Jackson.
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    /**
     * In registrazione l'email è obbligatoria: senza, l'account non si potrebbe mai attivare. Nella
     * gestione utenti admin e in {@code /api/account} resta facoltativa, come in {@link AdminUserDTO}.
     */
    @NotNull
    @Override
    public String getEmail() {
        return super.getEmail();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "ManagedUserVM{" + super.toString() + "} ";
    }
}
