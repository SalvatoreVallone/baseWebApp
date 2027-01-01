package com.basewebapp.web.rest.vm;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/**
 * Conferma di un'operazione con la password attuale (B13).
 *
 * @param password la password in chiaro
 */
public record CurrentPasswordVM(@NotEmpty @Size(max = 100) String password) {
    /** Senza la password. */
    @Override
    public String toString() {
        return "CurrentPasswordVM[]";
    }
}
