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

    /** L'utente con questo id, se esiste ed è attivo. */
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

    private void evict(Long userId) {
        synchronized (lock) {
            evictions++;
            cache().evict(userId);
        }
    }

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

    private Cache cache() {
        return Objects.requireNonNull(cacheManager.getCache(USER_ACCESS_CACHE));
    }
}
