package com.basewebapp.service;

import com.basewebapp.domain.AppInitialRole;
import com.basewebapp.domain.Authority;
import com.basewebapp.repository.AppInitialRoleRepository;
import com.basewebapp.repository.AppRoleRepository;
import com.basewebapp.repository.AuthorityRepository;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.access.InitialRole;
import com.basewebapp.security.access.PermissionCatalog;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Crea all'avvio i ruoli iniziali dichiarati dal codice, una volta sola ciascuno (B9b), e avvisa se nel database ci sono
 * permessi che non esistono più.
 *
 * <p>Gira a ogni avvio dopo Liquibase e prima che il server web apra la porta. Una dichiarazione sbagliata ferma
 * l'avvio.</p>
 */
@Component
public class InitialRoles implements SmartInitializingSingleton {

    private static final Logger LOG = LoggerFactory.getLogger(InitialRoles.class);

    private static final Pattern KEY = Pattern.compile("[a-z][a-z0-9-]{0,49}");

    /** I ruoli dichiarati, il padre sempre prima dei figli. */
    private final List<InitialRole> declared;

    private final PermissionCatalog permissionCatalog;

    private final RoleService roleService;

    private final AppInitialRoleRepository appInitialRoleRepository;

    private final AppRoleRepository appRoleRepository;

    private final AuthorityRepository authorityRepository;

    private final UserAccessRepository userAccessRepository;

    public InitialRoles(
        ObjectProvider<InitialRole> declared,
        PermissionCatalog permissionCatalog,
        RoleService roleService,
        AppInitialRoleRepository appInitialRoleRepository,
        AppRoleRepository appRoleRepository,
        AuthorityRepository authorityRepository,
        UserAccessRepository userAccessRepository
    ) {
        this.declared = parentsFirst(declared.orderedStream().toList(), permissionCatalog);
        this.permissionCatalog = permissionCatalog;
        this.roleService = roleService;
        this.appInitialRoleRepository = appInitialRoleRepository;
        this.appRoleRepository = appRoleRepository;
        this.authorityRepository = authorityRepository;
        this.userAccessRepository = userAccessRepository;
    }

    @Override
    @Transactional
    public void afterSingletonsInstantiated() {
        if (!declared.isEmpty()) {
            createMissing();
        }
        warnAboutStoredNames();
    }

    /**
     * Crea i ruoli dichiarati e mai creati. Un ruolo che non si può creare, perché l'amministratore ha eliminato il padre o
     * ha già usato il nome, si salta e non si riprova: metterlo altrove darebbe un albero che nessuno ha scelto.
     */
    private void createMissing() {
        // Mette in fila le istanze che partono insieme: la seconda legge dopo il commit della prima.
        userAccessRepository.lockAuthority(AuthoritiesConstants.ADMIN);
        Map<String, Optional<String>> codes = appInitialRoleRepository
            .findAll()
            .stream()
            .collect(Collectors.toMap(AppInitialRole::getKey, role -> Optional.ofNullable(role.getRoleCode())));
        for (InitialRole role : declared) {
            if (codes.containsKey(role.key())) {
                continue;
            }
            Optional<String> parentCode = role.parentKey() == null ? Optional.of(AuthoritiesConstants.ADMIN) : codes.get(role.parentKey());
            Optional<String> code = roleService.createInitialRole(role, parentCode.orElse(null));
            if (code.isEmpty()) {
                LOG.warn("Initial role '{}' not created: its parent no longer exists or its name is already used", role.key());
            }
            appInitialRoleRepository.saveAndFlush(new AppInitialRole(role.key(), code.orElse(null), Instant.now()));
            codes.put(role.key(), code);
        }
    }

    /** Avvisa dei nomi nel database che non danno accesso: nessuno di questi casi ferma l'avvio. */
    private void warnAboutStoredNames() {
        Set<String> unknown = new TreeSet<>(appRoleRepository.findStoredPermissions());
        unknown.removeAll(permissionCatalog.codes());
        if (!unknown.isEmpty()) {
            LOG.warn("Permissions stored in some roles no longer exist and are ignored: {}", unknown);
        }
        Set<String> ambiguous = permissionCatalog.known(authorityRepository.findAll().stream().map(Authority::getName).toList());
        if (!ambiguous.isEmpty()) {
            LOG.warn("Authorities with the name of a permission are ignored, assign a role with the permission instead: {}", ambiguous);
        }
    }

    /**
     * Controlla le dichiarazioni e mette ogni padre prima dei suoi figli.
     *
     * @param roles i ruoli dichiarati
     * @param catalog i permessi che esistono
     * @return i ruoli ordinati
     * @throws IllegalStateException se una chiave è malformata, ripetuta o manca, i padri formano un ciclo, o un permesso
     *     non esiste o manca al padre
     */
    private static List<InitialRole> parentsFirst(List<InitialRole> roles, PermissionCatalog catalog) {
        Map<String, InitialRole> sorted = new LinkedHashMap<>();
        List<InitialRole> pending = new ArrayList<>(roles);
        while (!pending.isEmpty()) {
            List<InitialRole> ready = pending
                .stream()
                .filter(role -> role.parentKey() == null || sorted.containsKey(role.parentKey()))
                .toList();
            if (ready.isEmpty()) {
                throw new IllegalStateException(
                    "Initial roles with a missing or circular parent: " + pending.stream().map(InitialRole::key).toList()
                );
            }
            for (InitialRole role : ready) {
                check(role, role.parentKey() == null ? catalog.codes() : sorted.get(role.parentKey()).permissions());
                if (sorted.putIfAbsent(role.key(), role) != null) {
                    throw new IllegalStateException("Duplicate initial role '" + role.key() + "'");
                }
            }
            pending.removeAll(ready);
        }
        return List.copyOf(sorted.values());
    }

    /**
     * Controlla chiave e permessi di un ruolo dichiarato. Nome e descrizione li controlla l'entità quando si salva.
     *
     * @param role il ruolo dichiarato
     * @param allowed i permessi del padre
     * @throws IllegalStateException se la chiave è malformata o un permesso non è fra quelli del padre
     */
    private static void check(InitialRole role, Set<String> allowed) {
        if (role.key() == null || !KEY.matcher(role.key()).matches()) {
            throw new IllegalStateException("Invalid initial role key '" + role.key() + "': use lowercase letters, digits and hyphens");
        }
        Set<String> refused = new TreeSet<>(role.permissions());
        refused.removeAll(allowed);
        if (!refused.isEmpty()) {
            throw new IllegalStateException("Initial role '" + role.key() + "' has permissions that its parent does not have: " + refused);
        }
    }
}
