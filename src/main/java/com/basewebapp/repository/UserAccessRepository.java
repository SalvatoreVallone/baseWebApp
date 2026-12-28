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
    /**
     * Una riga per ogni permesso di ogni ruolo, e una con {@code permission} nullo per un ruolo senza permessi; una sola
     * riga con {@code authority} nulla se l'utente non ha ruoli.
     */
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

        /**
         * Se il ruolo della riga è amministratore, cioè in radice nell'albero (B9b).
         *
         * @return vero per {@code ROLE_ADMIN} e per i ruoli creati senza padre
         */
        boolean getAdministrator();

        /**
         * Uno dei permessi salvati nel ruolo della riga (B9b).
         *
         * @return il codice, che nel catalogo può non esistere più; {@code null} se il ruolo non ne ha
         */
        String getPermission();
    }

    /**
     * Stato, ruoli e permessi di un utente, anche disattivato, con una sola query.
     *
     * @param userId id dell'utente
     * @return una riga per ruolo e permesso, vuota se l'utente non esiste
     */
    @Transactional(readOnly = true)
    @Query(
        "select u.login as login, u.activated as activated, a.name as authority, " +
            "case when " +
            AppRoleRepository.IS_ADMINISTRATOR +
            " then true else false end as administrator, p as permission " +
            "from User u left join u.authorities a left join AppRole r on r.code = a.name left join r.permissions p " +
            "where u.id = :userId"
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
     * Id degli amministratori attivi: chi ha {@code ROLE_ADMIN} o un altro ruolo in radice (B9b).
     *
     * @return gli id in ordine crescente, vuoto se non ce ne sono
     */
    @Query(
        "select distinct u.id from User u join u.authorities a join AppRole r on r.code = a.name " +
            "where u.activated = true and " +
            AppRoleRepository.IS_ADMINISTRATOR +
            " order by u.id"
    )
    List<Long> findActiveAdminIds();

    /**
     * Come {@link #findActiveAdminIds}, senza contare un ruolo: chi resterebbe amministratore se quel ruolo non lo fosse più.
     *
     * @param code codice del ruolo da non contare
     * @return gli id in ordine crescente, vuoto se non ne resterebbe nessuno
     */
    @Query(
        "select distinct u.id from User u join u.authorities a join AppRole r on r.code = a.name " +
            "where u.activated = true and r.code <> :code and " +
            AppRoleRepository.IS_ADMINISTRATOR +
            " order by u.id"
    )
    List<Long> findActiveAdminIdsWithoutRole(@Param("code") String code);

    /**
     * Come {@link #findActiveAdminIds}, solo con quel valore nella colonna della password. Serve a trovare
     * un segnaposto scritto a mano (B10), non a confrontare una password: quella si verifica con il {@code PasswordEncoder}.
     *
     * @param passwordHash valore salvato, uguale carattere per carattere
     * @return gli id in ordine crescente, vuoto se non ce ne sono
     */
    @Query(
        "select distinct u.id from User u join u.authorities a join AppRole r on r.code = a.name " +
            "where u.activated = true and u.password = :passwordHash and " +
            AppRoleRepository.IS_ADMINISTRATOR +
            " order by u.id"
    )
    List<Long> findActiveAdminIdsByPassword(@Param("passwordHash") String passwordHash);

    /**
     * Blocca, in ordine di id, gli utenti che hanno un ruolo, anche disattivati (B9b).
     *
     * @param authority codice del ruolo
     * @return gli utenti bloccati fino a fine transazione, con i ruoli ancora da caricare
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id in (select x.id from User x join x.authorities a where a.name = :authority) order by u.id")
    List<User> lockUsersByAuthority(@Param("authority") String authority);

    /**
     * Gli utenti che hanno un ruolo, con tutti i loro ruoli dal database e non dalla cache di secondo livello (B9b).
     *
     * @param authority codice del ruolo
     * @return gli utenti in ordine di id, vuoto se nessuno lo ha
     */
    @Query(
        "select distinct u from User u left join fetch u.authorities " +
            "where u.id in (select x.id from User x join x.authorities a where a.name = :authority) order by u.id"
    )
    List<User> findAllWithAuthoritiesByAuthority(@Param("authority") String authority);

    /**
     * Blocca la riga del ruolo fino a fine transazione: le modifiche che la chiedono si mettono in fila. Quella di
     * {@code ROLE_ADMIN} la prende chi cambia l'albero dei ruoli o i ruoli di un utente (B9b), sempre prima degli utenti.
     *
     * @param authority nome del ruolo
     * @return il ruolo bloccato; vuoto se non esiste, e allora non si blocca nulla
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Authority a where a.name = :authority")
    Optional<Authority> lockAuthority(@Param("authority") String authority);
}
