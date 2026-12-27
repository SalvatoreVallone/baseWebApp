package com.basewebapp.repository;

import com.basewebapp.domain.Authority;
import com.basewebapp.domain.User;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 * Letture di stato e ruoli degli utenti per il controllo degli accessi (B9).
 *
 * <p>Sono query, che vanno sempre al database: non passano dalle cache {@code usersByLogin} e
 * {@code usersByEmail} né dalla cache di secondo livello di Hibernate, che durano molto di più.</p>
 */
public interface UserAccessRepository extends Repository<User, Long> {
    /** Una riga per ruolo; una sola riga con {@code authority} nulla se l'utente non ha ruoli. */
    interface UserAccessRow {
        String getLogin();

        boolean getActivated();

        String getAuthority();
    }

    @Transactional(readOnly = true)
    @Query(
        "select u.login as login, u.activated as activated, a.name as authority from User u left join u.authorities a where u.id = :userId"
    )
    List<UserAccessRow> findAccessRows(@Param("userId") Long userId);

    /** L'utente per il login, con password e ruoli dal database: dalla cache passerebbero quelli vecchi. */
    @Transactional(readOnly = true)
    @Query("select u from User u left join fetch u.authorities where u.login = :login")
    Optional<User> findForLoginByLogin(@Param("login") String login);

    /** Come {@link #findForLoginByLogin}, per chi accede con l'email. */
    @Transactional(readOnly = true)
    @Query("select u from User u left join fetch u.authorities where lower(u.email) = lower(:email)")
    Optional<User> findForLoginByEmail(@Param("email") String email);

    /** Legge l'utente dal database e lo blocca fino a fine transazione. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :userId")
    Optional<User> lockUser(@Param("userId") Long userId);

    /** Come {@link #lockUser}: chi aspetta rivaluta la chiave, che la prima attivazione ha già tolto. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.activationKey = :activationKey")
    Optional<User> lockUserByActivationKey(@Param("activationKey") String activationKey);

    /** Come {@link #lockUser}: una registrazione concorrente vede l'attivazione appena confermata. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.login = :login")
    Optional<User> lockUserByLogin(@Param("login") String login);

    /** Come {@link #lockUserByLogin}, per email. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> lockUserByEmail(@Param("email") String email);

    /** L'utente con i ruoli dal database, non dalla cache di secondo livello. */
    @Query("select u from User u left join fetch u.authorities where u.id = :userId")
    Optional<User> findWithAuthorities(@Param("userId") Long userId);

    /** Id degli utenti attivi che hanno il ruolo. */
    @Query("select u.id from User u join u.authorities a where a.name = :authority and u.activated = true")
    List<Long> findActiveUserIdsByAuthority(@Param("authority") String authority);

    /** Blocca la riga del ruolo fino a fine transazione: le modifiche che la chiedono si mettono in fila. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Authority a where a.name = :authority")
    Optional<Authority> lockAuthority(@Param("authority") String authority);
}
