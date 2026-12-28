package com.basewebapp.security.access;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Raccoglie i permessi dei {@link PermissionContributor} e rifiuta quelli duplicati o malformati (B9b). */
public final class PermissionRegistry {

    /** Lunghezza massima del codice, come la colonna {@code app_role_permission.permission}. */
    public static final int CODE_MAX_LENGTH = 100;

    /** Solo minuscole, cifre e trattini: un permesso non può chiamarsi come un ruolo ({@code ROLE_…}). */
    private static final String NAME_REGEX = "[a-z][a-z0-9]*(?:-[a-z0-9]+)*";

    /** Forma di un codice {@code area.azione}. */
    public static final String CODE_REGEX = "^" + NAME_REGEX + "\\." + NAME_REGEX + "$";

    private static final Pattern CODE = Pattern.compile(CODE_REGEX);

    private final Map<String, Permission> permissions = new LinkedHashMap<>();

    PermissionRegistry() {}

    /**
     * Apre un'area, a cui aggiungere i permessi. La stessa area si può aprire più volte, anche da contributor diversi.
     *
     * @param name nome in minuscolo, per esempio {@code invoices} o {@code gift-cards}
     * @return l'area
     */
    public Area area(String name) {
        return new Area(name);
    }

    /**
     * I permessi raccolti finora.
     *
     * @return una copia, nell'ordine in cui sono stati dichiarati
     */
    List<Permission> permissions() {
        return List.copyOf(permissions.values());
    }

    /**
     * Aggiunge un permesso.
     *
     * @param permission il permesso dichiarato
     * @throws IllegalStateException se il codice è malformato, troppo lungo o già dichiarato
     */
    private void add(Permission permission) {
        String code = permission.code();
        // Un nome null diventerebbe il testo "null", che ha una forma valida.
        boolean missingName = permission.area() == null || permission.action() == null;
        if (missingName || code.length() > CODE_MAX_LENGTH || !CODE.matcher(code).matches()) {
            throw new IllegalStateException(
                "Invalid permission code '" +
                    code +
                    "': use area.action, with lowercase letters, digits and hyphens, at most " +
                    CODE_MAX_LENGTH +
                    " characters"
            );
        }
        if (permissions.putIfAbsent(code, permission) != null) {
            throw new IllegalStateException("Duplicate permission code '" + code + "'");
        }
    }

    /** Area a cui si aggiungono i permessi, uno per chiamata. */
    public final class Area {

        private final String name;

        private Area(String name) {
            this.name = name;
        }

        /**
         * Aggiunge un permesso all'area.
         *
         * @param action azione in minuscolo, per esempio {@code read}
         * @return l'area, per aggiungerne altri
         * @throws IllegalStateException se il codice {@code area.azione} è malformato, troppo lungo o già dichiarato
         */
        public Area permission(String action) {
            add(new Permission(name, action));
            return this;
        }
    }
}
