package com.basewebapp.web.rest.api;

import com.basewebapp.config.ApiVersioningConfiguration;
import com.basewebapp.domain.AppRole;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.service.LastAdminException;
import com.basewebapp.service.RoleException;
import com.basewebapp.service.RoleService;
import com.basewebapp.service.dto.RoleChangeDTO;
import com.basewebapp.service.dto.RoleDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import tech.jhipster.web.util.ResponseUtil;

/** Ruoli configurabili (B9b), solo per gli amministratori. Le regole dell'albero sono in {@link RoleService}. */
@ApiV1
@RequestMapping("/roles")
@PreAuthorize("hasAuthority('" + AuthoritiesConstants.ADMIN + "')")
public class RoleResource {

    private final RoleService roleService;

    public RoleResource(RoleService roleService) {
        this.roleService = roleService;
    }

    /**
     * {@code GET /api/v1/roles} : tutti i ruoli, senza paginazione. L'albero si ricostruisce con {@code parentCode}.
     *
     * @return i ruoli di sistema, poi gli altri in ordine di nome
     */
    @GetMapping
    public List<RoleDTO> getRoles() {
        return roleService.findAll();
    }

    /**
     * {@code GET /api/v1/roles/:code} : un ruolo.
     *
     * @param code codice del ruolo
     * @return {@code 200} con il ruolo, {@code 404} se non esiste
     */
    @GetMapping("/{code}")
    public ResponseEntity<RoleDTO> getRole(@PathVariable("code") @Pattern(regexp = AppRole.CODE_REGEX) String code) {
        return ResponseUtil.wrapOrNotFound(roleService.find(code));
    }

    /**
     * {@code POST /api/v1/roles} : crea un ruolo.
     *
     * @param change i dati del ruolo
     * @return {@code 201} con il ruolo e il suo indirizzo
     * @throws RoleException {@code 422} o {@code 409} se il ruolo non rispetta le regole dell'albero
     */
    @PostMapping
    public ResponseEntity<RoleDTO> createRole(@Valid @RequestBody RoleChangeDTO change) {
        RoleDTO role = roleService.create(change);
        return ResponseEntity.created(URI.create(ApiVersioningConfiguration.API_V1 + "/roles/" + role.code())).body(role);
    }

    /**
     * {@code PUT /api/v1/roles/:code} : modifica un ruolo, padre e permessi compresi.
     *
     * @param code codice del ruolo
     * @param change tutti i dati nuovi, con la versione letta
     * @return il ruolo modificato
     * @throws RoleException {@code 404}, {@code 409} o {@code 422} se il ruolo non esiste o non rispetta le regole dell'albero
     * @throws LastAdminException {@code 409} se non resterebbe nessun amministratore attivo
     * @throws ObjectOptimisticLockingFailureException {@code 409} se un altro lo ha modificato nel frattempo
     */
    @PutMapping("/{code}")
    public RoleDTO updateRole(
        @PathVariable("code") @Pattern(regexp = AppRole.CODE_REGEX) String code,
        @Valid @RequestBody RoleChangeDTO change
    ) {
        return roleService.update(code, change);
    }

    /**
     * {@code DELETE /api/v1/roles/:code} : elimina un ruolo.
     *
     * @param code codice del ruolo
     * @param removeFromUsers conferma che il ruolo si può togliere agli utenti che lo hanno
     * @return {@code 204}
     * @throws RoleException {@code 404} se non esiste, {@code 409} se è di sistema, ne ha altri sotto o è assegnato senza conferma
     * @throws LastAdminException {@code 409} se non resterebbe nessun amministratore attivo
     */
    @DeleteMapping("/{code}")
    public ResponseEntity<Void> deleteRole(
        @PathVariable("code") @Pattern(regexp = AppRole.CODE_REGEX) String code,
        @RequestParam(name = "removeFromUsers", defaultValue = "false") boolean removeFromUsers
    ) {
        roleService.delete(code, removeFromUsers);
        return ResponseEntity.noContent().build();
    }
}
