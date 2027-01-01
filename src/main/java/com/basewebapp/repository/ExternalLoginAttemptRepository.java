package com.basewebapp.repository;

import com.basewebapp.domain.ExternalLoginAttempt;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

/**
 * Accessi esterni in corso (B13). Ogni lettura blocca la riga fino a fine transazione: chi aspetta rivaluta la condizione e
 * non trova più un tentativo appena preso o consegnato.
 */
public interface ExternalLoginAttemptRepository extends JpaRepository<ExternalLoginAttempt, Long> {
    /**
     * Il tentativo a cui appartiene un ritorno: devono coincidere cookie, {@code state} e provider del percorso.
     *
     * @param ticketHash impronta del valore del cookie
     * @param state valore ricevuto nell'indirizzo di ritorno
     * @param provider provider del percorso
     * @return il tentativo bloccato, vuoto se non c'è o se è già stato preso
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from ExternalLoginAttempt a where a.ticketHash = :ticketHash and a.state = :state and a.provider = :provider")
    Optional<ExternalLoginAttempt> lockReturning(
        @Param("ticketHash") String ticketHash,
        @Param("state") String state,
        @Param("provider") String provider
    );

    /**
     * Il tentativo di un browser.
     *
     * @param ticketHash impronta del valore del cookie
     * @return il tentativo bloccato, vuoto se non c'è
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from ExternalLoginAttempt a where a.ticketHash = :ticketHash")
    Optional<ExternalLoginAttempt> lockByTicketHash(@Param("ticketHash") String ticketHash);

    /**
     * Un tentativo già preso, per scriverne l'esito.
     *
     * @param id id del tentativo
     * @return il tentativo bloccato, vuoto se nel frattempo è stato cancellato
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from ExternalLoginAttempt a where a.id = :id")
    Optional<ExternalLoginAttempt> lockById(@Param("id") Long id);

    /**
     * I tentativi scaduti che nessun altro sta usando: quelli bloccati si saltano ({@code SKIP LOCKED}, il valore
     * {@code -2}), così due pulizie insieme non si aspettano.
     *
     * @param now il momento attuale
     * @param limit quanti al massimo
     * @return i tentativi bloccati, dal più vecchio
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("select a from ExternalLoginAttempt a where a.expiresAt <= :now order by a.expiresAt")
    List<ExternalLoginAttempt> lockExpired(@Param("now") Instant now, Limit limit);
}
