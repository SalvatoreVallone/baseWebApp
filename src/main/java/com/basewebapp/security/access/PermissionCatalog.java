package com.basewebapp.security.access;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Tutti i permessi che esistono nel codice (B9b), raccolti all'avvio dai {@link PermissionContributor}. Un codice
 * salvato nel database che qui non c'è non dà accesso.
 */
@Component
public class PermissionCatalog {

    private final List<Permission> permissions;

    private final Set<String> codes;

    public PermissionCatalog(ObjectProvider<PermissionContributor> contributors) {
        PermissionRegistry registry = new PermissionRegistry();
        contributors.orderedStream().forEach(contributor -> contributor.contribute(registry));
        permissions = registry.permissions();
        codes = Collections.unmodifiableSet(new LinkedHashSet<>(permissions.stream().map(Permission::code).toList()));
    }

    /**
     * I permessi dichiarati.
     *
     * @return i permessi, nell'ordine di dichiarazione; vuoto se nessun contributor ne ha
     */
    public List<Permission> permissions() {
        return permissions;
    }

    /**
     * I codici dei permessi dichiarati.
     *
     * @return i codici non modificabili, nell'ordine di dichiarazione
     */
    public Set<String> codes() {
        return codes;
    }

    /**
     * Tiene solo i codici che esistono.
     *
     * @param candidates codici qualsiasi, per esempio quelli salvati in un ruolo
     * @return i codici che esistono, nell'ordine del catalogo
     */
    public Set<String> known(Collection<String> candidates) {
        return codes.stream().filter(candidates::contains).collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
