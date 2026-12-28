package com.basewebapp.service.dto;

import com.basewebapp.domain.User;
import com.basewebapp.security.access.UserAccess;
import java.io.Serial;
import java.util.Set;
import java.util.TreeSet;

/**
 * L'utente corrente con i permessi effettivi (B9b). Fra le {@code authorities} c'è {@code ROLE_ADMIN} anche per chi ha un
 * altro ruolo in radice, come nelle sue richieste.
 */
public class AccountDTO extends AdminUserDTO {

    @Serial
    private static final long serialVersionUID = 1L;

    private final TreeSet<String> permissions;

    public AccountDTO(User user, UserAccess access) {
        super(user);
        setAuthorities(access.roles());
        permissions = new TreeSet<>(access.permissions());
    }

    public Set<String> getPermissions() {
        return permissions;
    }
}
