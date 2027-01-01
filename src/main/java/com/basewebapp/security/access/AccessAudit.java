package com.basewebapp.security.access;

import com.basewebapp.config.Constants;
import com.basewebapp.domain.AppRole;
import com.basewebapp.security.SecurityUtils;
import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Log di audit di ruoli e assegnazioni (B9b) e di identità esterne (B13): una riga {@code INFO} per ogni modifica, scritta
 * solo dopo il commit. Il momento è quello della riga. Di personale c'è solo il login di chi modifica e dell'utente modificato.
 */
@Component
public class AccessAudit {

    private static final Logger LOG = LoggerFactory.getLogger(AccessAudit.class);

    /**
     * Registra un ruolo creato.
     *
     * @param role il ruolo appena salvato
     */
    public void roleCreated(AppRole role) {
        String actor = actor();
        String code = role.getCode();
        String parent = parent(role.getParentCode());
        boolean administrator = role.isAdministrator();
        Set<String> permissions = new TreeSet<>(role.getPermissions());
        String name = role.getName();
        afterCommit(() ->
            LOG.info(
                "Role created: actor={} role={} parent={} administrator={} permissions={} name={}",
                actor,
                code,
                parent,
                administrator,
                permissions,
                name
            )
        );
    }

    /**
     * Registra un ruolo modificato, anche solo perché ha perso un permesso tolto a un ruolo che gli sta sopra.
     *
     * @param role il ruolo già modificato
     * @param previousParent codice del padre di prima, {@code null} se era in radice
     * @param previousPermissions permessi salvati prima
     */
    public void roleUpdated(AppRole role, String previousParent, Collection<String> previousPermissions) {
        String actor = actor();
        String code = role.getCode();
        String oldParent = parent(previousParent);
        String parent = parent(role.getParentCode());
        boolean administrator = role.isAdministrator();
        Set<String> added = difference(role.getPermissions(), previousPermissions);
        Set<String> removed = difference(previousPermissions, role.getPermissions());
        String name = role.getName();
        afterCommit(() ->
            LOG.info(
                "Role updated: actor={} role={} previousParent={} parent={} administrator={} added={} removed={} name={}",
                actor,
                code,
                oldParent,
                parent,
                administrator,
                added,
                removed,
                name
            )
        );
    }

    /**
     * Registra un ruolo eliminato.
     *
     * @param role il ruolo, con i permessi che aveva
     */
    public void roleDeleted(AppRole role) {
        String actor = actor();
        String code = role.getCode();
        String parent = parent(role.getParentCode());
        boolean administrator = role.isAdministrator();
        Set<String> permissions = new TreeSet<>(role.getPermissions());
        String name = role.getName();
        afterCommit(() ->
            LOG.info(
                "Role deleted: actor={} role={} parent={} administrator={} permissions={} name={}",
                actor,
                code,
                parent,
                administrator,
                permissions,
                name
            )
        );
    }

    /**
     * Registra i ruoli dati e tolti a un utente; se non cambia nulla non scrive niente.
     *
     * @param login login dell'utente
     * @param previousRoles codici dei ruoli di prima, vuoto per un utente nuovo
     * @param roles codici dei ruoli di adesso, vuoto per un utente cancellato
     */
    public void userRolesChanged(String login, Collection<String> previousRoles, Collection<String> roles) {
        Set<String> added = difference(roles, previousRoles);
        Set<String> removed = difference(previousRoles, roles);
        if (added.isEmpty() && removed.isEmpty()) {
            return;
        }
        String actor = actor();
        afterCommit(() -> LOG.info("User roles changed: actor={} user={} added={} removed={}", actor, login, added, removed));
    }

    /**
     * Registra un utente disattivato con la gestione delegata (B9c).
     *
     * @param login login dell'utente
     */
    public void userDeactivated(String login) {
        String actor = actor();
        afterCommit(() -> LOG.info("User deactivated: actor={} user={}", actor, login));
    }

    /**
     * Registra un account esterno collegato a un utente (B13). Chi modifica è l'utente stesso: al ritorno dal provider non c'è
     * una richiesta autenticata.
     *
     * @param login login dell'utente
     * @param provider identificatore del provider
     */
    public void externalIdentityLinked(String login, String provider) {
        afterCommit(() -> LOG.info("External identity linked: user={} provider={}", login, provider));
    }

    /**
     * Registra un account esterno scollegato dal suo utente (B13).
     *
     * @param login login dell'utente
     * @param provider identificatore del provider
     */
    public void externalIdentityUnlinked(String login, String provider) {
        afterCommit(() -> LOG.info("External identity unlinked: user={} provider={}", login, provider));
    }

    /**
     * Registra un utente nato dal primo accesso con un provider esterno (B13).
     *
     * @param login login generato per l'utente
     * @param provider identificatore del provider
     */
    public void externalUserCreated(String login, String provider) {
        afterCommit(() -> LOG.info("User created by external login: user={} provider={}", login, provider));
    }

    /**
     * Chi sta facendo la modifica.
     *
     * @return il login dell'utente corrente, {@code system} se non è una richiesta di un utente
     */
    private static String actor() {
        return SecurityUtils.getCurrentUserLogin().orElse(Constants.SYSTEM);
    }

    /**
     * Il padre come si scrive nel log.
     *
     * @param code codice del padre, {@code null} per un ruolo in radice
     * @return il codice, o {@code none} per un ruolo in radice, cioè amministratore
     */
    private static String parent(String code) {
        return code == null ? "none" : code;
    }

    /**
     * I valori che stanno in una raccolta e non nell'altra.
     *
     * @param values i valori da cui partire
     * @param excluded i valori da togliere
     * @return una copia in ordine alfabetico
     */
    private static Set<String> difference(Collection<String> values, Collection<String> excluded) {
        Set<String> difference = new TreeSet<>(values);
        difference.removeAll(excluded);
        return difference;
    }

    /**
     * Scrive dopo il commit, o subito senza una transazione: una modifica annullata non va registrata.
     *
     * @param entry la riga da scrivere, con i valori già letti
     */
    private static void afterCommit(Runnable entry) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            entry.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(
            new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    entry.run();
                }
            }
        );
    }
}
