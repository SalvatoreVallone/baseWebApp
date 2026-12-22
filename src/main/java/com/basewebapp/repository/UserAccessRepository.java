package com.basewebapp.repository;

import com.basewebapp.domain.Authority;
import com.basewebapp.domain.User;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 * Letture di stato e ruoli degli utenti per il controllo degli accessi (B9).
 *
 * <p>Sono query con soli valori scalari: vanno sempre al database, senza passare dalle cache
 * {@code usersByLogin}/{@code usersByEmail} né dalla cache di secondo livello di Hibernate, che
 * durano molto di più.</p>
 */
public interface UserAccessRepository extends org.springframework.data.repository.Repository<User, Long> {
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

    /** Id degli utenti attivi che hanno il ruolo. */
    @Query("select u.id from User u join u.authorities a where a.name = :authority and u.activated = true")
    List<Long> findActiveUserIdsByAuthority(@Param("authority") String authority);

    /** Blocca la riga del ruolo fino a fine transazione: le modifiche che la chiedono si mettono in fila. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Authority a where a.name = :authority")
    Optional<Authority> lockAuthority(@Param("authority") String authority);
}
