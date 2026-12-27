package com.basewebapp.security.access;

import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.repository.UserAccessRepository.UserAccessRow;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Stato e ruoli degli utenti per autorizzare le richieste (B9): dal database, con una cache di 60
 * secondi svuotata a ogni modifica dell'utente. Vedi docs/sicurezza.md §4.2.
 *
 * <p>La chiave è l'id e non il login: un login può cambiare o essere riusato, l'id no.</p>
 */
@Service
public class UserAccessService {

    public static final String USER_ACCESS_CACHE = "userAccess";

    private final UserAccessRepository userAccessRepository;

    private final CacheManager cacheManager;

    private final Object lock = new Object();

    /** Numero di svuotamenti, protetto da {@link #lock}: dice se una lettura è iniziata prima di uno di essi. */
    private long evictions;

    public UserAccessService(UserAccessRepository userAccessRepository, CacheManager cacheManager) {
        this.userAccessRepository = userAccessRepository;
        this.cacheManager = cacheManager;
    }

    /**
     * Stato e ruoli dell'utente, dalla cache se ci sono. In cache va anche un utente disattivato, che qui non si
     * restituisce; uno inesistente si cerca ogni volta nel database.
     *
     * @param userId id dell'utente
     * @return l'utente, vuoto se non esiste o non è attivo
     */
    public Optional<UserAccess> findActiveUser(Long userId) {
        UserAccess cached = cache().get(userId, UserAccess.class);
        return Optional.ofNullable(cached)
            .or(() -> load(userId))
            .filter(UserAccess::activated);
    }

    /**
     * Svuota la voce dell'utente alla fine della transazione in corso (subito, se non ce n'è una).
     * Farlo prima del commit non basta: una richiesta concorrente rimetterebbe in cache lo stato
     * vecchio. Vale anche dopo un rollback, perché l'esito di un commit fallito può essere incerto.
     *
     * @param userId id dell'utente modificato o cancellato
     */
    public void evictAfterTransaction(Long userId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            evict(userId);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(
            new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    evict(userId);
                }
            }
        );
    }

    /**
     * Svuota subito la voce e segna lo svuotamento, così una lettura già iniziata non la rimette in cache.
     *
     * @param userId id dell'utente
     */
    private void evict(Long userId) {
        synchronized (lock) {
            evictions++;
            cache().evict(userId);
        }
    }

    /**
     * Legge l'utente dal database e lo mette in cache, tranne se nel frattempo c'è stato uno svuotamento, anche di
     * un altro utente. La lettura è fuori dal lock, per non mettere in fila le richieste.
     *
     * @param userId id dell'utente
     * @return l'utente, anche se disattivato; vuoto se non esiste
     */
    private Optional<UserAccess> load(Long userId) {
        long evictionsBeforeRead;
        synchronized (lock) {
            evictionsBeforeRead = evictions;
        }
        List<UserAccessRow> rows = userAccessRepository.findAccessRows(userId);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        UserAccess access = new UserAccess(
            userId,
            rows.getFirst().getLogin(),
            rows.getFirst().getActivated(),
            rows.stream().map(UserAccessRow::getAuthority).filter(Objects::nonNull).collect(Collectors.toSet())
        );
        synchronized (lock) {
            // Uno svuotamento durante la lettura: il valore può essere precedente alla modifica, non si conserva.
            if (evictions == evictionsBeforeRead) {
                cache().put(userId, access);
            }
        }
        return Optional.of(access);
    }

    /**
     * La cache dichiarata in {@code CacheConfiguration}.
     *
     * @return la cache di stato e ruoli
     * @throws NullPointerException se la cache non è dichiarata
     */
    private Cache cache() {
        return Objects.requireNonNull(cacheManager.getCache(USER_ACCESS_CACHE));
    }
}
