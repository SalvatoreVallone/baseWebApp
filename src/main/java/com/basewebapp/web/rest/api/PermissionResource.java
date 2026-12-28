package com.basewebapp.web.rest.api;

import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.access.PermissionCatalog;
import com.basewebapp.service.dto.PermissionDTO;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/** Catalogo dei permessi da assegnare ai ruoli (B9b), solo per gli amministratori. */
@ApiV1
@RequestMapping("/permissions")
@PreAuthorize("hasAuthority('" + AuthoritiesConstants.ADMIN + "')")
public class PermissionResource {

    private final PermissionCatalog permissionCatalog;

    public PermissionResource(PermissionCatalog permissionCatalog) {
        this.permissionCatalog = permissionCatalog;
    }

    /**
     * {@code GET /api/v1/permissions} : i permessi definiti dal codice.
     *
     * @return i permessi nell'ordine di dichiarazione, vuoto se l'app non ne definisce
     */
    @GetMapping
    public List<PermissionDTO> getPermissions() {
        return permissionCatalog.permissions().stream().map(PermissionDTO::new).toList();
    }
}
