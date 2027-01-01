package com.basewebapp.repository;

import com.basewebapp.domain.UserExternalIdentity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Identità esterne collegate agli utenti (B13). */
public interface UserExternalIdentityRepository extends JpaRepository<UserExternalIdentity, Long> {
    /**
     * Cerca l'identità con ciò che il provider garantisce stabile.
     *
     * @param provider identificatore del provider
     * @param subject identificatore della persona presso il provider
     * @return l'identità, vuoto se non è collegata a nessuno
     */
    @Query("select i from UserExternalIdentity i where i.provider = :provider and i.subject = :subject")
    Optional<UserExternalIdentity> findIdentity(@Param("provider") String provider, @Param("subject") String subject);

    /**
     * Le identità di un utente.
     *
     * @param userId id dell'utente
     * @return le identità in ordine di provider, vuoto se non ne ha
     */
    @Query("select i from UserExternalIdentity i where i.userId = :userId order by i.provider")
    List<UserExternalIdentity> findAllOfUser(@Param("userId") Long userId);

    /**
     * Scollega un provider da un utente.
     *
     * @param userId id dell'utente
     * @param provider identificatore del provider
     * @return il numero di righe cancellate, zero se non era collegato
     */
    @Modifying
    @Query("delete from UserExternalIdentity i where i.userId = :userId and i.provider = :provider")
    int deleteIdentity(@Param("userId") Long userId, @Param("provider") String provider);

    /**
     * Mette in fila fino a fine transazione chi lavora sulla stessa identità, anche se non esiste ancora: due primi accessi
     * insieme non violano il vincolo unico, il cui errore scriverebbe il {@code subject} nei log.
     *
     * @param identityKey numero ricavato da provider e {@code subject}
     * @return un testo vuoto, senza significato
     */
    @Query("select cast(function('pg_advisory_xact_lock', :identityKey) as String)")
    String lockIdentity(@Param("identityKey") long identityKey);
}
