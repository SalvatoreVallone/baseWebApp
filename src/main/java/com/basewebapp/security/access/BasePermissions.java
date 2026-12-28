package com.basewebapp.security.access;

/** Permessi dichiarati dalla base (B9c). Un'app non li ridichiara: un codice duplicato ferma l'avvio. */
public final class BasePermissions {

    /** Area dei permessi sugli utenti, a cui un'app può aggiungere i propri. */
    public static final String USERS_AREA = "users";

    /** Dice <em>se</em> si possono gestire utenti; <em>quali</em> lo dice l'albero dei ruoli ({@link ManageableRoles}). */
    public static final String USERS_MANAGE = USERS_AREA + ".manage";

    private BasePermissions() {}
}
