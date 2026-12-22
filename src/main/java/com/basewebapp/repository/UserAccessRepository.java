package com.basewebapp.repository;

import com.basewebapp.domain.User;
import java.util.List;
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
}
