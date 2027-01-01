package com.basewebapp.web.rest.vm;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Avvio di un accesso con un provider esterno (B13).
 *
 * @param rememberMe vero per restare collegati più a lungo; assente vale falso
 * @param langKey lingua della pagina, per un utente nuovo; assente o sconosciuta vale quella predefinita
 */
public record ExternalLoginStartVM(Boolean rememberMe, @Size(min = 2, max = 10) @Pattern(regexp = "[A-Za-z0-9_-]*") String langKey) {}
