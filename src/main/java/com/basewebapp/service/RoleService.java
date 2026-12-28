package com.basewebapp.service;

import com.basewebapp.domain.AppRole;
import com.basewebapp.domain.Authority;
import com.basewebapp.domain.User;
import com.basewebapp.repository.AppRoleRepository;
import com.basewebapp.repository.AppRoleRepository.RoleUserCount;
import com.basewebapp.repository.AuthorityRepository;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.access.AccessAudit;
import com.basewebapp.security.access.InitialRole;
import com.basewebapp.security.access.PermissionCatalog;
import com.basewebapp.security.access.RoleTree;
import com.basewebapp.security.access.UserAccessService;
import com.basewebapp.service.RoleException.Reason;
import com.basewebapp.service.dto.RoleChangeDTO;
import com.basewebapp.service.dto.RoleDTO;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ruoli configurabili e loro albero (B9b). Un ruolo senza padre è amministratore; gli altri hanno solo permessi che ha
 * anche il padre, quindi nessuno, scendendo, può fare più di chi sta sopra.
 *
 * <p>Ogni modifica prende per prima cosa il lock sulla riga di {@code ROLE_ADMIN}, lo stesso dell'ultimo
 * amministratore, e legge l'albero solo dopo: due spostamenti insieme non possono creare un ciclo. Le regole sono qui e
 * non nel controller: un consumer che chiama il servizio le ritrova tutte.</p>
 */
@Service
@Transactional
public class RoleService {

    private static final String CODE_PREFIX = "ROLE_C_";

    private final AppRoleRepository appRoleRepository;

    private final AuthorityRepository authorityRepository;

    private final UserAccessRepository userAccessRepository;

    private final UserAccessService userAccessService;

    private final PermissionCatalog permissionCatalog;

    private final AccessAudit accessAudit;

    public RoleService(
        AppRoleRepository appRoleRepository,
        AuthorityRepository authorityRepository,
        UserAccessRepository userAccessRepository,
        UserAccessService userAccessService,
        PermissionCatalog permissionCatalog,
        AccessAudit accessAudit
    ) {
        this.appRoleRepository = appRoleRepository;
        this.authorityRepository = authorityRepository;
        this.userAccessRepository = userAccessRepository;
        this.userAccessService = userAccessService;
        this.permissionCatalog = permissionCatalog;
        this.accessAudit = accessAudit;
    }

    /**
     * Tutti i ruoli, con due sole query.
     *
     * @return i ruoli di sistema, poi gli altri in ordine di nome
     */
    @Transactional(readOnly = true)
    public List<RoleDTO> findAll() {
        Map<String, Long> userCounts = userCounts();
        return appRoleRepository
            .findAllWithPermissions()
            .stream()
            .sorted(
                Comparator.comparing(AppRole::isSystem)
                    .reversed()
                    .thenComparing(AppRole::getName, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(AppRole::getCode)
            )
            .map(role -> toDto(role, userCounts))
            .toList();
    }

    /**
     * Un ruolo.
     *
     * @param code codice del ruolo
     * @return il ruolo, vuoto se non esiste
     */
    @Transactional(readOnly = true)
    public Optional<RoleDTO> find(String code) {
        return findAll()
            .stream()
            .filter(role -> role.code().equals(code))
            .findFirst();
    }

    /**
     * Crea un ruolo, con un codice generato.
     *
     * @param change i dati del ruolo, già validati nella forma
     * @return il ruolo creato
     * @throws RoleException se il nome è già usato, il padre non esiste, un permesso non esiste o manca al padre, oppure
     *     il ruolo sarebbe amministratore e manca la conferma
     */
    public RoleDTO create(RoleChangeDTO change) {
        RoleTree tree = lockTree();
        checkName(tree, change.name(), null);
        if (change.parentCode() == null && !change.confirmAdministrator()) {
            throw administratorNotConfirmed();
        }
        Set<String> permissions = allowedPermissions(tree, change);
        AppRole role = insert(change.name(), change.description(), change.parentCode(), permissions);
        return toDto(role, Map.of());
    }

    /**
     * Crea un ruolo iniziale fornito dal codice, sotto un ruolo che esiste. I permessi che il padre non ha si scartano:
     * l'amministratore può averglieli tolti. Serve la transazione del chiamante, che ha già preso il lock.
     *
     * @param initialRole il ruolo dichiarato
     * @param parentCode codice del padre, mai {@code null}: qui un ruolo amministratore non si crea
     * @return il codice del ruolo, vuoto se il padre non esiste più o il nome è già usato
     */
    Optional<String> createInitialRole(InitialRole initialRole, String parentCode) {
        RoleTree tree = lockTree();
        Optional<AppRole> parent = Optional.ofNullable(parentCode).flatMap(tree::find).filter(RoleService::belongsToTree);
        if (parent.isEmpty() || nameExists(tree, initialRole.name(), null)) {
            return Optional.empty();
        }
        Set<String> permissions = new HashSet<>(initialRole.permissions());
        permissions.retainAll(effectivePermissions(parent.orElseThrow()));
        return Optional.of(insert(initialRole.name(), initialRole.description(), parentCode, permissions).getCode());
    }

    /**
     * Modifica nome, descrizione, padre e permessi di un ruolo. I permessi che perde si tolgono anche ai ruoli che gli
     * stanno sotto. Vale dalla richiesta successiva per tutti gli utenti che li hanno.
     *
     * @param code codice del ruolo
     * @param change i dati nuovi, già validati nella forma
     * @return il ruolo modificato
     * @throws RoleException se il ruolo non esiste o è di sistema, per gli stessi motivi di {@link #create}, se il nuovo
     *     padre farebbe un ciclo, o se altri ruoli perderebbero dei permessi e manca la conferma
     * @throws LastAdminException se nessun amministratore attivo resterebbe tale
     * @throws ObjectOptimisticLockingFailureException se il ruolo è cambiato dopo la versione indicata, o questa manca
     */
    public RoleDTO update(String code, RoleChangeDTO change) {
        RoleTree tree = lockTree();
        AppRole role = findEditable(tree, code);
        if (!role.getVersion().equals(change.version())) {
            throw new ObjectOptimisticLockingFailureException(AppRole.class, code);
        }
        checkName(tree, change.name(), code);
        if (code.equals(change.parentCode()) || (change.parentCode() != null && tree.isBelow(change.parentCode(), code))) {
            throw new RoleException(Reason.CYCLE, "A role cannot be moved below itself");
        }
        if (change.parentCode() == null && !role.isAdministrator() && !change.confirmAdministrator()) {
            throw administratorNotConfirmed();
        }
        Set<String> permissions = allowedPermissions(tree, change);
        if (role.isAdministrator() && change.parentCode() != null) {
            checkOtherAdministrators(code);
        }

        String previousParent = role.getParentCode();
        Set<String> previousPermissions = Set.copyOf(role.getPermissions());
        role.setName(change.name());
        role.setDescription(change.description());
        role.setParentCode(change.parentCode());
        replacePermissions(role, permissions);
        cascade(tree, role, change.confirmCascade());
        // Prima la cascata: se manca la conferma, l'eccezione annulla la transazione e nulla è stato salvato.
        appRoleRepository.flush();
        accessAudit.roleUpdated(role, previousParent, previousPermissions);
        userAccessService.evictAllAfterTransaction();
        return toDto(role, userCounts());
    }

    /**
     * Elimina un ruolo. Con la conferma lo toglie anche agli utenti che lo hanno: chi resta senza ruoli riceve
     * {@code ROLE_USER}.
     *
     * @param code codice del ruolo
     * @param removeFromUsers conferma che il ruolo si può togliere agli utenti che lo hanno
     * @throws RoleException se il ruolo non esiste, è di sistema, ne ha altri sotto, o è assegnato e manca la conferma
     * @throws LastAdminException se nessun amministratore attivo resterebbe tale
     */
    public void delete(String code, boolean removeFromUsers) {
        RoleTree tree = lockTree();
        AppRole role = findEditable(tree, code);
        if (!tree.children(code).isEmpty()) {
            throw new RoleException(Reason.HAS_CHILDREN, "Other roles are below this one", Map.of("roles", names(tree.children(code))));
        }
        if (role.isAdministrator()) {
            checkOtherAdministrators(code);
        }
        // Bloccati: un account cancellato nel frattempo non deve ricevere ROLE_USER.
        int users = userAccessRepository.lockUsersByAuthority(code).size();
        if (users > 0 && !removeFromUsers) {
            throw new RoleException(Reason.ASSIGNED, "The role is assigned to some users", Map.of("count", users));
        }
        userAccessRepository.findAllWithAuthoritiesByAuthority(code).forEach(user -> removeRole(user, code));
        accessAudit.roleDeleted(role);
        appRoleRepository.delete(role);
        appRoleRepository.flush();
        authorityRepository.deleteById(code);
        authorityRepository.flush();
        userAccessService.evictAllAfterTransaction();
    }

    /**
     * Mette in fila le modifiche dell'albero e lo legge.
     *
     * @return l'albero attuale, che nessun altro può cambiare fino a fine transazione
     */
    private RoleTree lockTree() {
        userAccessRepository.lockAuthority(AuthoritiesConstants.ADMIN);
        return new RoleTree(appRoleRepository.findAllWithPermissions());
    }

    /**
     * Cerca un ruolo che si può modificare.
     *
     * @param tree l'albero attuale
     * @param code codice del ruolo
     * @return il ruolo
     * @throws RoleException se non esiste o è di sistema
     */
    private static AppRole findEditable(RoleTree tree, String code) {
        AppRole role = tree.find(code).orElseThrow(() -> new RoleException(Reason.NOT_FOUND, "The role does not exist"));
        if (role.isSystem()) {
            throw new RoleException(Reason.SYSTEM, "Built-in roles cannot be changed");
        }
        return role;
    }

    /**
     * Rifiuta un nome già usato.
     *
     * @param tree l'albero attuale
     * @param name il nome scelto
     * @param ownCode codice del ruolo da modificare, che può tenere il suo; {@code null} per uno nuovo
     * @throws RoleException se un altro ruolo ha lo stesso nome
     */
    private static void checkName(RoleTree tree, String name, String ownCode) {
        if (nameExists(tree, name, ownCode)) {
            throw new RoleException(Reason.NAME_EXISTS, "Another role has the same name");
        }
    }

    /**
     * Se un altro ruolo ha già un nome, senza distinzione fra maiuscole e minuscole.
     *
     * @param tree l'albero attuale
     * @param name il nome da cercare
     * @param ownCode codice del ruolo da non guardare, {@code null} per guardarli tutti
     * @return vero se il nome è usato
     */
    private static boolean nameExists(RoleTree tree, String name, String ownCode) {
        return tree
            .roles()
            .stream()
            .filter(role -> !role.getCode().equals(ownCode))
            .anyMatch(role -> role.getName().equalsIgnoreCase(name));
    }

    /**
     * Controlla i permessi scelti contro il catalogo e il padre.
     *
     * @param tree l'albero attuale
     * @param change i dati del ruolo
     * @return i permessi da salvare: nessuno per un ruolo amministratore, che li ha comunque tutti
     * @throws RoleException se un permesso non esiste, il padre non esiste o non ha uno dei permessi
     */
    private Set<String> allowedPermissions(RoleTree tree, RoleChangeDTO change) {
        checkContained(change.permissions(), permissionCatalog.codes(), Reason.PERMISSION_UNKNOWN, "Some permissions do not exist");
        if (change.parentCode() == null) {
            return Set.of();
        }
        AppRole parent = tree
            .find(change.parentCode())
            .filter(RoleService::belongsToTree)
            .orElseThrow(() -> new RoleException(Reason.PARENT_NOT_FOUND, "The parent role does not exist"));
        checkContained(
            change.permissions(),
            effectivePermissions(parent),
            Reason.PERMISSION_NOT_IN_PARENT,
            "The parent role does not have some of the permissions"
        );
        return Set.copyOf(change.permissions());
    }

    /**
     * Se un ruolo può averne altri sotto: tutti tranne {@code ROLE_USER}, che è di chiunque si registri.
     *
     * @param role il ruolo
     * @return vero se fa parte dell'albero
     */
    private static boolean belongsToTree(AppRole role) {
        return role.isAdministrator() || role.getParentCode() != null;
    }

    /**
     * Rifiuta i permessi che non stanno fra quelli ammessi.
     *
     * @param permissions i permessi scelti
     * @param allowed i permessi ammessi
     * @param reason il motivo del rifiuto
     * @param message il messaggio del rifiuto
     * @throws RoleException se almeno un permesso non è ammesso, con l'elenco
     */
    private static void checkContained(Collection<String> permissions, Set<String> allowed, Reason reason, String message) {
        ArrayList<String> refused = permissions
            .stream()
            .filter(permission -> !allowed.contains(permission))
            .sorted()
            .collect(Collectors.toCollection(ArrayList::new));
        if (!refused.isEmpty()) {
            throw new RoleException(reason, message, Map.of("permissions", refused));
        }
    }

    /**
     * I permessi che un ruolo dà davvero.
     *
     * @param role il ruolo
     * @return tutto il catalogo per un amministratore, altrimenti quelli salvati che esistono ancora
     */
    private Set<String> effectivePermissions(AppRole role) {
        return role.isAdministrator() ? permissionCatalog.codes() : permissionCatalog.known(role.getPermissions());
    }

    /**
     * Toglie ai discendenti i permessi che il loro padre non ha più, compresi quelli che non esistono più nel codice:
     * altrimenti tornerebbero validi solo sotto, se il codice li ridichiarasse.
     *
     * @param tree l'albero, con il ruolo già modificato
     * @param role il ruolo modificato
     * @param confirmed se chi modifica ha visto i ruoli che perdono dei permessi
     * @throws RoleException se almeno un ruolo perde un permesso che esiste e manca la conferma
     */
    private void cascade(RoleTree tree, AppRole role, boolean confirmed) {
        List<AppRole> losing = new ArrayList<>();
        // Il padre viene sempre prima dei figli, quindi è già aggiornato.
        for (AppRole descendant : tree.descendants(role.getCode())) {
            AppRole parent = tree.find(descendant.getParentCode()).orElseThrow();
            if (parent.isAdministrator()) {
                continue;
            }
            Set<String> previous = Set.copyOf(descendant.getPermissions());
            Set<String> effective = effectivePermissions(descendant);
            if (!descendant.getPermissions().retainAll(parent.getPermissions())) {
                continue;
            }
            if (!descendant.getPermissions().containsAll(effective)) {
                losing.add(descendant);
            }
            accessAudit.roleUpdated(descendant, descendant.getParentCode(), previous);
        }
        if (!losing.isEmpty() && !confirmed) {
            throw new RoleException(
                Reason.CASCADE_NOT_CONFIRMED,
                "Other roles would lose some permissions",
                Map.of("roles", names(losing))
            );
        }
    }

    /**
     * Sostituisce i permessi di un ruolo toccando solo le righe che cambiano.
     *
     * @param role il ruolo da modificare
     * @param permissions i permessi nuovi
     */
    private static void replacePermissions(AppRole role, Set<String> permissions) {
        role.getPermissions().retainAll(permissions);
        role.getPermissions().addAll(permissions);
    }

    /**
     * Rifiuta una modifica che toglierebbe l'ultimo amministratore attivo, quando un ruolo smette di essere in radice o si
     * elimina.
     *
     * @param code codice del ruolo che non sarà più amministratore
     * @throws LastAdminException se oggi c'è un amministratore attivo e dopo non ce ne sarebbe nessuno
     */
    private void checkOtherAdministrators(String code) {
        if (userAccessRepository.findActiveAdminIdsWithoutRole(code).isEmpty() && !userAccessRepository.findActiveAdminIds().isEmpty()) {
            throw new LastAdminException();
        }
    }

    /**
     * Salva un ruolo nuovo e l'authority con cui si assegna.
     *
     * @param name nome del ruolo
     * @param description descrizione, {@code null} se non c'è
     * @param parentCode codice del padre, {@code null} per un amministratore
     * @param permissions permessi già controllati
     * @return il ruolo salvato
     */
    private AppRole insert(String name, String description, String parentCode, Set<String> permissions) {
        AppRole role = new AppRole();
        role.setCode(nextCode());
        role.setName(name);
        role.setDescription(description);
        role.setParentCode(parentCode);
        role.setPermissions(new HashSet<>(permissions));
        authorityRepository.saveAndFlush(new Authority().name(role.getCode()));
        AppRole saved = appRoleRepository.saveAndFlush(role);
        accessAudit.roleCreated(saved);
        return saved;
    }

    /**
     * Genera il codice di un ruolo nuovo.
     *
     * @return un codice {@code ROLE_C_<n>} mai usato, nemmeno da un'authority creata a mano prima di B9b
     */
    private String nextCode() {
        String code;
        do {
            code = CODE_PREFIX + appRoleRepository.nextCodeNumber();
        } while (authorityRepository.existsById(code));
        return code;
    }

    /**
     * Toglie un ruolo a un utente.
     *
     * @param user l'utente bloccato, con i ruoli caricati
     * @param code codice del ruolo
     */
    private void removeRole(User user, String code) {
        Set<String> previous = roleNames(user);
        user.getAuthorities().removeIf(authority -> code.equals(authority.getName()));
        if (user.getAuthorities().isEmpty()) {
            authorityRepository.findById(AuthoritiesConstants.USER).ifPresent(user.getAuthorities()::add);
        }
        accessAudit.userRolesChanged(user.getLogin(), previous, roleNames(user));
    }

    /**
     * I codici dei ruoli di un utente.
     *
     * @param user l'utente, con i ruoli caricati
     * @return una copia
     */
    private static Set<String> roleNames(User user) {
        return user.getAuthorities().stream().map(Authority::getName).collect(Collectors.toSet());
    }

    /**
     * I nomi di alcuni ruoli, per un messaggio.
     *
     * @param roles i ruoli
     * @return i nomi, nello stesso ordine
     */
    private static ArrayList<String> names(List<AppRole> roles) {
        return roles.stream().map(AppRole::getName).collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * Il rifiuto di un ruolo amministratore senza conferma.
     *
     * @return l'eccezione, che lancia il chiamante
     */
    private static RoleException administratorNotConfirmed() {
        return new RoleException(Reason.ADMINISTRATOR_NOT_CONFIRMED, "A role without a parent is an administrator: confirmation required");
    }

    /**
     * Quanti utenti ha ogni ruolo.
     *
     * @return il numero per codice; manca chi non ne ha
     */
    private Map<String, Long> userCounts() {
        return appRoleRepository.countUsersByRole().stream().collect(Collectors.toMap(RoleUserCount::getCode, RoleUserCount::getUsers));
    }

    /**
     * Prepara un ruolo per la risposta.
     *
     * @param role il ruolo, con i permessi caricati
     * @param userCounts quanti utenti ha ogni ruolo
     * @return il ruolo con i permessi effettivi e, a parte, quelli che non esistono più
     */
    private RoleDTO toDto(AppRole role, Map<String, Long> userCounts) {
        Set<String> unknown = new TreeSet<>(role.getPermissions());
        unknown.removeAll(permissionCatalog.codes());
        return new RoleDTO(
            role.getCode(),
            role.getName(),
            role.getDescription(),
            role.getParentCode(),
            role.isSystem(),
            role.isAdministrator(),
            effectivePermissions(role).stream().sorted().toList(),
            List.copyOf(unknown),
            userCounts.getOrDefault(role.getCode(), 0L),
            role.getVersion()
        );
    }
}
