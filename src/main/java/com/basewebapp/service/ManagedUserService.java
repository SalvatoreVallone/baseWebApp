package com.basewebapp.service;

import com.basewebapp.domain.AppRole;
import com.basewebapp.domain.User;
import com.basewebapp.repository.AppRoleRepository;
import com.basewebapp.repository.ManagedUserRepository;
import com.basewebapp.repository.ManagedUserRepository.UserRoleRow;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.repository.UserRepository;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.SecurityUtils;
import com.basewebapp.security.access.BasePermissions;
import com.basewebapp.security.access.ManageableRoles;
import com.basewebapp.security.access.RoleTree;
import com.basewebapp.security.access.UserAccess;
import com.basewebapp.security.access.UserAccessService;
import com.basewebapp.service.RoleException.Reason;
import com.basewebapp.service.dto.AdminUserDTO;
import com.basewebapp.service.dto.AssignableRoleDTO;
import com.basewebapp.service.dto.ManagedUserCreationDTO;
import com.basewebapp.service.dto.ManagedUserDTO;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gestione delegata degli utenti (B9c, R17–R19): chi ha {@code users.manage} crea e disattiva gli utenti che stanno sotto
 * di lui nell'albero e ne cambia i ruoli. Non cambia email, login, nome e password, non riattiva e non elimina: con
 * un'email cambiata e un reset della password prenderebbe l'account, anche dopo che un amministratore gli ha dato altri ruoli.
 *
 * <p>Chi gestisce non è un parametro: è l'utente della richiesta, con ruoli e permessi riletti dal database a ogni
 * operazione. Le modifiche prendono per prima cosa il lock sulla riga di {@code ROLE_ADMIN}, come {@link RoleService} e
 * {@link UserService}, e controllano dopo: chi ha appena perso il permesso, o un ruolo appena spostato, non passa. Il
 * lock dell'utente viene per ultimo e solo se è gestibile. Un utente non gestibile dà lo stesso esito, con le stesse
 * query, di uno che non esiste.</p>
 */
@Service
@Transactional
public class ManagedUserService {

    private final ManagedUserRepository managedUserRepository;

    private final UserRepository userRepository;

    private final UserAccessRepository userAccessRepository;

    private final AppRoleRepository appRoleRepository;

    private final UserAccessService userAccessService;

    private final UserService userService;

    public ManagedUserService(
        ManagedUserRepository managedUserRepository,
        UserRepository userRepository,
        UserAccessRepository userAccessRepository,
        AppRoleRepository appRoleRepository,
        UserAccessService userAccessService,
        UserService userService
    ) {
        this.managedUserRepository = managedUserRepository;
        this.userRepository = userRepository;
        this.userAccessRepository = userAccessRepository;
        this.appRoleRepository = appRoleRepository;
        this.userAccessService = userAccessService;
        this.userService = userService;
    }

    /**
     * Gli utenti gestibili. Pagine e totale contano solo loro. Le letture vedono tutte lo stesso istante del database: un
     * ruolo cambiato nel mezzo non fa comparire un utente non gestibile.
     *
     * @param pageable pagina e ordinamento; le proprietà le controlla il chiamante
     * @return la pagina, vuota se non c'è nessuno da gestire
     * @throws AccessDeniedException se chi chiama non ha più il permesso
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page<ManagedUserDTO> findAll(Pageable pageable) {
        UserAccess manager = currentManager();
        ManageableRoles manageable = ManageableRoles.of(manager, readTree());
        Specification<User> filter = ManagedUserRepository.isNot(manager.userId());
        if (!manageable.administrator()) {
            filter = filter.and(ManagedUserRepository.hasRolesWithinOneOf(manageable.branches()));
        }
        // Il login, che è unico, rende stabile l'ordine: senza, chi ha lo stesso valore può comparire in due pagine.
        Sort sort = pageable.getSort().and(Sort.by("login"));
        Page<User> users = managedUserRepository.findAll(filter, PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort));
        if (users.hasContent()) {
            // Riempie i ruoli degli stessi oggetti, dal database.
            managedUserRepository.fetchAuthorities(users.getContent());
        }
        return users.map(ManagedUserDTO::new);
    }

    /**
     * Un utente gestibile.
     *
     * @param login il login, in minuscolo com'è salvato
     * @return l'utente, vuoto sia se non esiste sia se non è gestibile
     * @throws AccessDeniedException se chi chiama non ha più il permesso
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<ManagedUserDTO> find(String login) {
        UserAccess manager = currentManager();
        ManageableRoles manageable = ManageableRoles.of(manager, readTree());
        return managedUserRepository
            .findWithAuthorities(login)
            .filter(user -> !user.getId().equals(manager.userId()))
            .map(ManagedUserDTO::new)
            .filter(user -> manageable.covers(user.roles()));
    }

    /**
     * I ruoli che si possono assegnare.
     *
     * @return i ruoli sotto uno dei propri, in ordine di nome; tutti per un amministratore, {@code ROLE_USER} compreso
     * @throws AccessDeniedException se chi chiama non ha più il permesso
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<AssignableRoleDTO> findAssignableRoles() {
        RoleTree tree = readTree();
        ManageableRoles manageable = ManageableRoles.of(currentManager(), tree);
        return tree
            .roles()
            .stream()
            .filter(role -> manageable.includes(role.getCode()))
            .sorted(Comparator.comparing(AppRole::getName, String.CASE_INSENSITIVE_ORDER).thenComparing(AppRole::getCode))
            .map(AssignableRoleDTO::new)
            .toList();
    }

    /**
     * Crea un utente già attivo, con una chiave di reset per scegliere la password. L'email con il link la manda il
     * chiamante, dopo il commit.
     *
     * @param creation i dati, già validati nella forma
     * @return l'utente salvato, da non restituire così com'è
     * @throws AccessDeniedException se chi chiama non ha più il permesso
     * @throws RoleException se un ruolo non si può assegnare; si controlla prima di guardare login ed email
     * @throws UsernameAlreadyUsedException se il login è già usato, anche da un utente non gestibile
     * @throws EmailAlreadyUsedException se l'email è già usata, anche da un utente non gestibile
     */
    public User create(ManagedUserCreationDTO creation) {
        lockRoles();
        checkAssignable(ManageableRoles.of(currentManager(), readTree()), creation.roles());
        if (userRepository.findOneByLogin(creation.login().toLowerCase(Locale.ENGLISH)).isPresent()) {
            throw new UsernameAlreadyUsedException();
        }
        if (userRepository.findOneByEmailIgnoreCase(creation.email()).isPresent()) {
            throw new EmailAlreadyUsedException();
        }
        AdminUserDTO user = new AdminUserDTO();
        user.setLogin(creation.login());
        user.setFirstName(creation.firstName());
        user.setLastName(creation.lastName());
        user.setEmail(creation.email());
        user.setLangKey(creation.langKey());
        user.setAuthorities(creation.roles());
        return userService.createUser(user);
    }

    /**
     * Sostituisce i ruoli di un utente gestibile.
     *
     * @param login il login, in minuscolo com'è salvato
     * @param roles i codici di tutti i ruoli nuovi
     * @return l'utente modificato, vuoto sia se non esiste sia se non è gestibile
     * @throws AccessDeniedException se chi chiama non ha più il permesso
     * @throws RoleException se un ruolo non si può assegnare
     */
    public Optional<ManagedUserDTO> replaceRoles(String login, Set<String> roles) {
        lockRoles();
        UserAccess manager = currentManager();
        ManageableRoles manageable = ManageableRoles.of(manager, readTree());
        return findManageableId(login, manager, manageable)
            .flatMap(id -> {
                checkAssignable(manageable, roles);
                return userService.replaceRoles(id, roles);
            })
            .map(ManagedUserDTO::new);
    }

    /**
     * Disattiva un utente gestibile, che perde l'accesso dalla richiesta successiva. Lo riattiva solo un amministratore.
     *
     * @param login il login, in minuscolo com'è salvato
     * @return falso sia se l'utente non esiste sia se non è gestibile
     * @throws AccessDeniedException se chi chiama non ha più il permesso
     */
    public boolean deactivate(String login) {
        lockRoles();
        UserAccess manager = currentManager();
        return findManageableId(login, manager, ManageableRoles.of(manager, readTree())).map(userService::deactivateUser).orElse(false);
    }

    /**
     * Chi sta facendo la richiesta, dal database e non dalla cache delle richieste.
     *
     * @return l'utente, attivo e con {@code users.manage}
     * @throws AuthenticationCredentialsNotFoundException se la richiesta non ha un token, o se l'utente è stato
     *     disattivato o eliminato dopo l'inizio della richiesta ({@code 401})
     * @throws AccessDeniedException se non ha, o non ha più, il permesso ({@code 403})
     */
    private UserAccess currentManager() {
        UserAccess manager = SecurityUtils.getCurrentUserId()
            .flatMap(userAccessService::read)
            .filter(UserAccess::activated)
            .orElseThrow(() -> new AuthenticationCredentialsNotFoundException("No active user for the current request"));
        if (!manager.permissions().contains(BasePermissions.USERS_MANAGE)) {
            throw new AccessDeniedException("The current user cannot manage users");
        }
        return manager;
    }

    /**
     * Cerca un utente da modificare, senza bloccarlo: aspettare il lock di un utente non gestibile direbbe che esiste.
     * Con il lock dei ruoli già preso, i suoi non possono cambiare fino al commit.
     *
     * @param login il login
     * @param manager chi gestisce
     * @param manageable i ruoli che gestisce
     * @return l'id dell'utente, vuoto sia se non esiste sia se non è gestibile
     */
    private Optional<Long> findManageableId(String login, UserAccess manager, ManageableRoles manageable) {
        List<UserRoleRow> rows = managedUserRepository.findRoleRows(login);
        List<String> roles = rows.stream().map(UserRoleRow::getAuthority).filter(Objects::nonNull).toList();
        return rows
            .stream()
            .map(UserRoleRow::getId)
            .findFirst()
            .filter(id -> !id.equals(manager.userId()))
            .filter(id -> manageable.covers(roles));
    }

    /**
     * Rifiuta i ruoli che chi gestisce non può assegnare. Per un ruolo che non esiste la risposta è la stessa: solo un
     * amministratore riceve l'errore del ruolo inesistente, da {@link UserService}.
     *
     * @param manageable i ruoli che gestisce
     * @param roles i ruoli scelti
     * @throws RoleException se uno non sta sotto i propri, o se stanno sotto ruoli diversi
     */
    private static void checkAssignable(ManageableRoles manageable, Collection<String> roles) {
        if (!roles.stream().allMatch(manageable::includes)) {
            throw new RoleException(Reason.NOT_BELOW, "Some of the roles are not below yours");
        }
        if (!manageable.covers(roles)) {
            throw new RoleException(Reason.NOT_TOGETHER, "The roles are not all below the same role of yours");
        }
    }

    /**
     * Mette in fila la modifica con quelle dei ruoli e degli altri utenti, prima di ogni controllo.
     */
    private void lockRoles() {
        userAccessRepository.lockAuthority(AuthoritiesConstants.ADMIN);
    }

    /**
     * L'albero dei ruoli.
     *
     * @return l'albero attuale; dopo {@link #lockRoles()} nessuno può cambiarlo fino al commit
     */
    private RoleTree readTree() {
        return new RoleTree(appRoleRepository.findAllWithPermissions());
    }
}
