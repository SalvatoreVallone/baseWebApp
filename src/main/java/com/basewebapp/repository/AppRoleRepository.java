package com.basewebapp.repository;

import com.basewebapp.domain.AppRole;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * Ruoli configurabili e loro permessi (B9b). Chi modifica l'albero prende prima il lock con
 * {@link UserAccessRepository#lockAuthority} su {@code ROLE_ADMIN}, poi legge.
 */
public interface AppRoleRepository extends JpaRepository<AppRole, String> {
    /** Condizione JPQL su un ruolo {@code r}: la stessa regola di {@link AppRole#isAdministrator()}. */
    String IS_ADMINISTRATOR = "(r.code is not null and r.parentCode is null and r.code <> 'ROLE_USER')";

    /** Quanti utenti hanno un ruolo. */
    interface RoleUserCount {
        /**
         * Il ruolo.
         *
         * @return il codice
         */
        String getCode();

        /**
         * Gli utenti che lo hanno.
         *
         * @return il numero, compresi gli account disattivati
         */
        long getUsers();
    }

    /**
     * Tutti i ruoli con i permessi, in una sola query.
     *
     * @return i ruoli, senza un ordine
     */
    @Query("select distinct r from AppRole r left join fetch r.permissions")
    List<AppRole> findAllWithPermissions();

    /**
     * Il numero di utenti di ogni ruolo.
     *
     * @return una riga per ogni ruolo assegnato almeno a un utente
     */
    @Query("select a.name as code, count(u) as users from User u join u.authorities a group by a.name")
    List<RoleUserCount> countUsersByRole();

    /**
     * I ruoli amministratore, cioè quelli in radice.
     *
     * @return i codici, {@code ROLE_ADMIN} compreso
     */
    @Query("select r.code from AppRole r where " + IS_ADMINISTRATOR)
    Set<String> findAdministratorCodes();

    /**
     * I permessi salvati in almeno un ruolo, compresi quelli che non esistono più nel codice.
     *
     * @return i codici dei permessi
     */
    @Query("select distinct p from AppRole r join r.permissions p")
    Set<String> findStoredPermissions();

    /**
     * Il prossimo numero per il codice di un ruolo. Viene da una sequenza: il numero di un ruolo eliminato non si riusa.
     *
     * @return un numero mai restituito prima
     */
    @Query("select cast(function('nextval', 'app_role_code_sequence') as Long)")
    Long nextCodeNumber();
}
