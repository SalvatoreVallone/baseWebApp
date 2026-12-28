package com.basewebapp.web.rest.api;

import com.basewebapp.config.ApiVersioningConfiguration;
import com.basewebapp.config.Constants;
import com.basewebapp.domain.User;
import com.basewebapp.security.access.BasePermissions;
import com.basewebapp.service.EmailAlreadyUsedException;
import com.basewebapp.service.MailService;
import com.basewebapp.service.ManagedUserService;
import com.basewebapp.service.RoleException;
import com.basewebapp.service.UsernameAlreadyUsedException;
import com.basewebapp.service.dto.AssignableRoleDTO;
import com.basewebapp.service.dto.ManagedUserCreationDTO;
import com.basewebapp.service.dto.ManagedUserDTO;
import com.basewebapp.service.dto.ManagedUserRolesDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.Set;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tech.jhipster.web.util.PaginationUtil;
import tech.jhipster.web.util.ResponseUtil;

/**
 * Gestione delegata degli utenti (B9c), per chi ha {@code users.manage}. Quali utenti e quali ruoli lo decide
 * {@link ManagedUserService}: un utente non gestibile risponde {@code 404}, come uno che non esiste.
 */
@ApiV1
@RequestMapping("/managed-users")
@PreAuthorize("hasAuthority('" + BasePermissions.USERS_MANAGE + "')")
public class ManagedUserResource {

    /** Ordinare per una proprietà che non si vede, come la password, ne rivelerebbe il valore poco alla volta. */
    private static final Set<String> SORTABLE_PROPERTIES = Set.of(
        "login",
        "firstName",
        "lastName",
        "email",
        "activated",
        "langKey",
        "createdDate"
    );

    private final ManagedUserService managedUserService;

    private final MailService mailService;

    public ManagedUserResource(ManagedUserService managedUserService, MailService mailService) {
        this.managedUserService = managedUserService;
        this.mailService = mailService;
    }

    /**
     * {@code GET /api/v1/managed-users} : gli utenti gestibili.
     *
     * @param pageable pagina e ordinamento
     * @return {@code 200} con la pagina e il totale dei soli utenti gestibili, {@code 400} se una proprietà di ordinamento
     *     non è ammessa
     */
    @GetMapping
    public ResponseEntity<List<ManagedUserDTO>> getManagedUsers(@ParameterObject Pageable pageable) {
        if (!pageable.getSort().stream().map(Sort.Order::getProperty).allMatch(SORTABLE_PROPERTIES::contains)) {
            return ResponseEntity.badRequest().build();
        }
        Page<ManagedUserDTO> page = managedUserService.findAll(pageable);
        return ResponseEntity.ok()
            .headers(PaginationUtil.generatePaginationHttpHeaders(ServletUriComponentsBuilder.fromCurrentRequest(), page))
            .body(page.getContent());
    }

    /**
     * {@code GET /api/v1/managed-users/roles/assignable} : i ruoli che chi chiama può assegnare. Due segmenti, perché
     * {@code roles} da solo è anche un login valido.
     *
     * @return i ruoli in ordine di nome, vuoto se sotto i propri non ce ne sono
     */
    @GetMapping("/roles/assignable")
    public List<AssignableRoleDTO> getAssignableRoles() {
        return managedUserService.findAssignableRoles();
    }

    /**
     * {@code GET /api/v1/managed-users/:login} : un utente gestibile.
     *
     * @param login il login dell'utente
     * @return {@code 200} con l'utente, {@code 404} se non esiste o non è gestibile
     */
    @GetMapping("/{login}")
    public ResponseEntity<ManagedUserDTO> getManagedUser(
        @PathVariable("login") @Pattern(regexp = Constants.LOGIN_REGEX) @Size(max = 50) String login
    ) {
        return ResponseUtil.wrapOrNotFound(managedUserService.find(login));
    }

    /**
     * {@code POST /api/v1/managed-users} : crea un utente già attivo e gli manda l'email per scegliere la password.
     *
     * @param creation i dati dell'utente
     * @return {@code 201} con l'utente e il suo indirizzo
     * @throws RoleException {@code 403} se un ruolo non si può assegnare
     * @throws UsernameAlreadyUsedException {@code 400} se il login è già usato
     * @throws EmailAlreadyUsedException {@code 400} se l'email è già usata
     */
    @PostMapping
    public ResponseEntity<ManagedUserDTO> createManagedUser(@Valid @RequestBody ManagedUserCreationDTO creation) {
        User user = managedUserService.create(creation);
        mailService.sendCreationEmail(user);
        URI location = ServletUriComponentsBuilder.fromPath(ApiVersioningConfiguration.API_V1)
            .path("/managed-users/{login}")
            .encode()
            .buildAndExpand(user.getLogin())
            .toUri();
        return ResponseEntity.created(location).body(new ManagedUserDTO(user));
    }

    /**
     * {@code PUT /api/v1/managed-users/:login/roles} : sostituisce i ruoli di un utente gestibile.
     *
     * @param login il login dell'utente
     * @param change tutti i ruoli nuovi
     * @return {@code 200} con l'utente modificato, {@code 404} se non esiste o non è gestibile
     * @throws RoleException {@code 403} se un ruolo non si può assegnare
     */
    @PutMapping("/{login}/roles")
    public ResponseEntity<ManagedUserDTO> replaceRoles(
        @PathVariable("login") @Pattern(regexp = Constants.LOGIN_REGEX) @Size(max = 50) String login,
        @Valid @RequestBody ManagedUserRolesDTO change
    ) {
        return ResponseUtil.wrapOrNotFound(managedUserService.replaceRoles(login, change.roles()));
    }

    /**
     * {@code POST /api/v1/managed-users/:login/deactivate} : disattiva un utente gestibile. Per riattivarlo serve un
     * amministratore.
     *
     * @param login il login dell'utente
     * @return {@code 204}, anche se era già disattivato
     * @throws ResponseStatusException {@code 404} se non esiste o non è gestibile
     */
    @PostMapping("/{login}/deactivate")
    public ResponseEntity<Void> deactivateManagedUser(
        @PathVariable("login") @Pattern(regexp = Constants.LOGIN_REGEX) @Size(max = 50) String login
    ) {
        if (!managedUserService.deactivate(login)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return ResponseEntity.noContent().build();
    }
}
