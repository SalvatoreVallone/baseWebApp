package com.basewebapp.security.access;

import com.basewebapp.domain.AppRole;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Albero dei ruoli in memoria (B9b), costruito da una lettura di tutti i ruoli: chi sta sotto chi. Non tiene i ruoli
 * bloccati: chi modifica l'albero lo costruisce dopo aver preso il lock.
 */
public final class RoleTree {

    private final Map<String, AppRole> roles = new LinkedHashMap<>();

    /**
     * Costruisce l'albero.
     *
     * @param roles tutti i ruoli; quelli modificati dopo cambiano anche l'albero, perché sono gli stessi oggetti
     */
    public RoleTree(Collection<AppRole> roles) {
        roles
            .stream()
            .sorted(Comparator.comparing(AppRole::getCode))
            .forEach(role -> this.roles.put(role.getCode(), role));
    }

    /**
     * Cerca un ruolo.
     *
     * @param code codice del ruolo
     * @return il ruolo, vuoto se non esiste
     */
    public Optional<AppRole> find(String code) {
        return Optional.ofNullable(roles.get(code));
    }

    /**
     * Tutti i ruoli, {@code ROLE_USER} compreso.
     *
     * @return i ruoli in ordine di codice
     */
    public Collection<AppRole> roles() {
        return List.copyOf(roles.values());
    }

    /**
     * I ruoli che stanno direttamente sotto un altro.
     *
     * @param code codice del padre
     * @return i figli in ordine di codice, vuoto se non ne ha
     */
    public List<AppRole> children(String code) {
        return roles
            .values()
            .stream()
            .filter(role -> code.equals(role.getParentCode()))
            .toList();
    }

    /**
     * I ruoli che stanno sotto un altro, a qualsiasi livello.
     *
     * @param code codice del ruolo da cui partire
     * @return i discendenti, sempre dopo il loro padre; il ruolo di partenza non c'è mai
     */
    public List<AppRole> descendants(String code) {
        List<AppRole> found = new ArrayList<>();
        // I ruoli già visti: un ciclo scritto a mano nel database non deve bloccare l'app.
        Set<String> visited = new HashSet<>(Set.of(code));
        Deque<String> pending = new ArrayDeque<>(visited);
        while (!pending.isEmpty()) {
            for (AppRole child : children(pending.remove())) {
                if (visited.add(child.getCode())) {
                    found.add(child);
                    pending.add(child.getCode());
                }
            }
        }
        return found;
    }

    /**
     * Se un ruolo sta sotto un altro, a qualsiasi livello.
     *
     * @param code codice del ruolo da controllare
     * @param ancestor codice del ruolo che dovrebbe stare sopra
     * @return falso anche per lo stesso ruolo e per un ruolo che non esiste
     */
    public boolean isBelow(String code, String ancestor) {
        return descendants(ancestor)
            .stream()
            .anyMatch(role -> role.getCode().equals(code));
    }
}
