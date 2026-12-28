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
 * <p>Sono query, che vanno sempre al database: non passano dalla cache di secondo livello di Hibernate,
 * che dura molto di più.</p>
 *
 * <p>Con un argomento {@code null} non trovano nulla: nelle {@code @Query} il confronto con {@code null}
 * non è mai vero, a differenza dei metodi derivati di {@link UserRepository}.</p>
 */
public interface UserAccessRepository extends Repository<User, Long> {
    /** Una riga per ruolo; una sola riga con {@code authority} nulla se l'utente non ha ruoli. */
    interface UserAccessRow {
        /**
         * Il login attuale dell'utente.
         *
         * @return il login, uguale in tutte le righe
         */
        String getLogin();

        /**
         * Se l'account è attivo.
         *
         * @return vero se è attivo, uguale in tutte le righe
         */
        boolean getActivated();

        /**
         * Uno dei ruoli dell'utente.
         *
         * @return il nome del ruolo, {@code null} se l'utente non ne ha
         */
        String getAuthority();
    }

    /**
     * Stato e ruoli di un utente, anche disattivato.
     *
     * @param userId id dell'utente
     * @return una riga per ruolo, vuota se l'utente non esiste
     */
    @Transactional(readOnly = true)
    @Query(
        "select u.login as login, u.activated as activated, a.name as authority from User u left join u.authorities a where u.id = :userId"
    )
    List<UserAccessRow> findAccessRows(@Param("userId") Long userId);

    /**
     * L'utente per il login, con password e ruoli dal database: dalla cache passerebbero quelli vecchi.
     *
     * @param login login in minuscolo, com'è salvato
     * @return l'utente, anche se disattivato; vuoto se non esiste
     */
    @Transactional(readOnly = true)
    @Query("select u from User u left join fetch u.authorities where u.login = :login")
    Optional<User> findForLoginByLogin(@Param("login") String login);

    /**
     * Come {@link #findForLoginByLogin}, per chi accede con l'email.
     *
     * @param email email, senza distinzione fra maiuscole e minuscole
     * @return l'utente, anche se disattivato; vuoto se non esiste
     */
    @Transactional(readOnly = true)
    @Query("select u from User u left join fetch u.authorities where lower(u.email) = lower(:email)")
    Optional<User> findForLoginByEmail(@Param("email") String email);

    /**
     * Legge l'utente dal database e lo blocca fino a fine transazione, che il chiamante deve avere già aperto.
     *
     * @param userId id dell'utente
     * @return l'utente bloccato, vuoto se non esiste
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :userId")
    Optional<User> lockUser(@Param("userId") Long userId);

    /**
     * Come {@link #lockUser}: chi aspetta rivaluta la chiave, che la prima attivazione ha già tolto.
     *
     * @param activationKey chiave ricevuta per email
     * @return l'utente bloccato, vuoto se nessuno ha quella chiave
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.activationKey = :activationKey")
    Optional<User> lockUserByActivationKey(@Param("activationKey") String activationKey);

    /**
     * Come {@link #lockUser}: una registrazione concorrente vede l'attivazione appena confermata.
     *
     * @param login login in minuscolo, com'è salvato
     * @return l'utente bloccato, vuoto se non esiste
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.login = :login")
    Optional<User> lockUserByLogin(@Param("login") String login);

    /**
     * Come {@link #lockUserByLogin}, per email.
     *
     * @param email email, senza distinzione fra maiuscole e minuscole
     * @return l'utente bloccato, vuoto se non esiste
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> lockUserByEmail(@Param("email") String email);

    /**
     * L'utente con i ruoli dal database, non dalla cache di secondo livello.
     *
     * @param userId id dell'utente
     * @return l'utente con i ruoli caricati, vuoto se non esiste
     */
    @Query("select u from User u left join fetch u.authorities where u.id = :userId")
    Optional<User> findWithAuthorities(@Param("userId") Long userId);

    /**
     * Id degli utenti attivi che hanno il ruolo.
     *
     * @param authority nome del ruolo, per esempio {@code ROLE_ADMIN}
     * @return gli id, vuoto se non ce ne sono
     */
    @Query("select u.id from User u join u.authorities a where a.name = :authority and u.activated = true")
    List<Long> findActiveUserIdsByAuthority(@Param("authority") String authority);

    /**
     * Come {@link #findActiveUserIdsByAuthority}, solo con quel valore nella colonna della password. Serve a trovare
     * un segnaposto scritto a mano (B10), non a confrontare una password: quella si verifica con il {@code PasswordEncoder}.
     *
     * @param authority nome del ruolo, per esempio {@code ROLE_ADMIN}
     * @param passwordHash valore salvato, uguale carattere per carattere
     * @return gli id in ordine crescente, vuoto se non ce ne sono
     */
    @Query(
        "select u.id from User u join u.authorities a " +
            "where a.name = :authority and u.activated = true and u.password = :passwordHash order by u.id"
    )
    List<Long> findActiveUserIdsByAuthorityAndPassword(@Param("authority") String authority, @Param("passwordHash") String passwordHash);

    /**
     * Blocca la riga del ruolo fino a fine transazione: le modifiche che la chiedono si mettono in fila.
     *
     * @param authority nome del ruolo
     * @return il ruolo bloccato; vuoto se non esiste, e allora non si blocca nulla
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Authority a where a.name = :authority")
    Optional<Authority> lockAuthority(@Param("authority") String authority);
}
