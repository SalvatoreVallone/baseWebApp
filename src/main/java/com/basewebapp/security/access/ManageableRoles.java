package com.basewebapp.security.access;

import com.basewebapp.domain.AppRole;
import com.basewebapp.security.AuthoritiesConstants;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * I ruoli che chi ha {@code users.manage} può assegnare, e quindi gli utenti che può gestire (B9c, R18). È una fotografia
 * dell'albero: chi modifica la costruisce dopo aver preso il lock.
 *
 * <p>Ogni ramo contiene i ruoli che stanno sotto <em>uno</em> dei propri. I ruoli di un utente devono stare tutti nello
 * stesso ramo. Il proprio ruolo, i fratelli, i superiori, {@code ROLE_USER} e le authority create a mano prima di B9b non
 * stanno in nessun ramo: basta averne uno per non essere gestibili.</p>
 *
 * @param administrator vero per chi ha un ruolo in radice, che gestisce tutti
 * @param branches i codici dei ruoli sotto ciascuno dei propri, senza rami vuoti; per un amministratore non servono
 */
public record ManageableRoles(boolean administrator, List<Set<String>> branches) {
    public ManageableRoles {
        branches = branches.stream().map(Set::copyOf).toList();
    }

    /**
     * Calcola i ruoli gestibili.
     *
     * @param manager chi gestisce, con ruoli appena letti dal database
     * @param tree l'albero attuale
     * @return i suoi rami; senza ruoli nell'albero, o senza ruoli sotto, non ne ha
     */
    public static ManageableRoles of(UserAccess manager, RoleTree tree) {
        List<Set<String>> branches = manager
            .roles()
            .stream()
            .sorted()
            .map(code -> tree.descendants(code).stream().map(AppRole::getCode).collect(Collectors.toSet()))
            .filter(branch -> !branch.isEmpty())
            .toList();
        return new ManageableRoles(manager.roles().contains(AuthoritiesConstants.ADMIN), branches);
    }

    /**
     * Se un ruolo sta sotto uno dei propri, a qualsiasi livello.
     *
     * @param code codice del ruolo
     * @return sempre vero per un amministratore, anche per un codice che non esiste
     */
    public boolean includes(String code) {
        return administrator || branches.stream().anyMatch(branch -> branch.contains(code));
    }

    /**
     * Se un utente con questi ruoli è gestibile. Vale anche per i ruoli che si vogliono assegnare: così non si crea un
     * utente che poi non si potrebbe gestire.
     *
     * @param codes tutti i ruoli dell'utente, così come sono salvati
     * @return falso per un utente senza ruoli, che gestisce solo un amministratore
     */
    public boolean covers(Collection<String> codes) {
        return administrator || (!codes.isEmpty() && branches.stream().anyMatch(branch -> branch.containsAll(codes)));
    }
}
