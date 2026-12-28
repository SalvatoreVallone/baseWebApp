package com.basewebapp.repository;

import com.basewebapp.domain.Authority;
import com.basewebapp.domain.User;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Letture della gestione delegata degli utenti (B9c). Il filtro sui ruoli sta nella query, quindi anche pagine e totali
 * contano solo gli utenti gestibili.
 */
public interface ManagedUserRepository extends Repository<User, Long>, JpaSpecificationExecutor<User> {
    /** Una riga per ogni ruolo di un utente; una sola, con {@code authority} nulla, se non ne ha. */
    interface UserRoleRow {
        /**
         * L'utente.
         *
         * @return l'id, uguale in tutte le righe
         */
        Long getId();

        /**
         * Uno dei suoi ruoli.
         *
         * @return il codice, {@code null} se l'utente non ne ha
         */
        String getAuthority();
    }

    /**
     * Tutti gli utenti tranne uno.
     *
     * @param userId id di chi gestisce, che non gestisce se stesso
     * @return il filtro
     */
    static Specification<User> isNot(Long userId) {
        return (user, query, builder) -> builder.notEqual(user.get("id"), userId);
    }

    /**
     * Gli utenti con almeno un ruolo e con tutti i ruoli dentro lo stesso ramo: la regola di
     * {@code ManageableRoles.covers}, scritta per il database.
     *
     * @param branches i codici dei ruoli di ogni ramo, senza rami vuoti
     * @return il filtro, che senza rami non trova nessuno
     */
    static Specification<User> hasRolesWithinOneOf(Collection<Set<String>> branches) {
        return (user, query, builder) -> {
            Predicate[] withinBranch = branches
                .stream()
                .map(branch -> {
                    Subquery<Integer> outside = query.subquery(Integer.class);
                    Join<User, Authority> role = outside.correlate(user).join("authorities");
                    outside.select(builder.literal(1)).where(builder.not(role.get("name").in(branch)));
                    return builder.not(builder.exists(outside));
                })
                .toArray(Predicate[]::new);
            // Senza rami builder.or() è falso: nessun utente.
            return builder.and(builder.isNotEmpty(user.get("authorities")), builder.or(withinBranch));
        };
    }

    /**
     * Gli utenti con tutti i loro ruoli dal database, non dalla cache di secondo livello.
     *
     * @param users gli utenti di una pagina
     * @return gli stessi utenti con i ruoli caricati, senza un ordine
     */
    @Query("select distinct u from User u left join fetch u.authorities where u in :users")
    List<User> fetchAuthorities(@Param("users") Collection<User> users);

    /**
     * Un utente con i ruoli dal database.
     *
     * @param login login in minuscolo, com'è salvato
     * @return l'utente, anche se disattivato; vuoto se non esiste
     */
    @Query("select u from User u left join fetch u.authorities where u.login = :login")
    Optional<User> findWithAuthorities(@Param("login") String login);

    /**
     * Id e ruoli di un utente, senza caricarlo: chi poi lo blocca legge così il suo stato più recente.
     *
     * @param login login in minuscolo, com'è salvato
     * @return una riga per ruolo, vuota se l'utente non esiste
     */
    @Query("select u.id as id, a.name as authority from User u left join u.authorities a where u.login = :login")
    List<UserRoleRow> findRoleRows(@Param("login") String login);
}
