package com.basewebapp.security.access;

import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.repository.UserAccessRepository.UserAccessRow;
import com.basewebapp.security.AuthoritiesConstants;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Stato, ruoli e permessi degli utenti per autorizzare le richieste (B9): dal database, con una cache di 60
 * secondi svuotata a ogni modifica dell'utente o dei ruoli. Vedi docs/sicurezza.md §4.2.
 *
 * <p>La chiave è l'id e non il login: un login può cambiare o essere riusato, l'id no.</p>
 */
@Service
public class UserAccessService {

    public static final String USER_ACCESS_CACHE = "userAccess";

    private final UserAccessRepository userAccessRepository;

    private final CacheManager cacheManager;

    private final PermissionCatalog permissionCatalog;

    private final Object lock = new Object();

    /** Numero di svuotamenti, protetto da {@link #lock}: dice se una lettura è iniziata prima di uno di essi. */
    private long evictions;

    public UserAccessService(UserAccessRepository userAccessRepository, CacheManager cacheManager, PermissionCatalog permissionCatalog) {
        this.userAccessRepository = userAccessRepository;
        this.cacheManager = cacheManager;
        this.permissionCatalog = permissionCatalog;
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
        afterTransaction(() -> cache().evict(userId));
    }

    /**
     * Come {@link #evictAfterTransaction}, per tutti gli utenti: serve quando cambia un ruolo, che può averne molti (B9b).
     */
    public void evictAllAfterTransaction() {
        afterTransaction(() -> cache().clear());
    }

    /**
     * Legge l'utente dal database, senza guardare né riempire la cache.
     *
     * @param userId id dell'utente
     * @return l'utente, anche se disattivato; vuoto se non esiste
     */
    public Optional<UserAccess> read(Long userId) {
        List<UserAccessRow> rows = userAccessRepository.findAccessRows(userId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(toUserAccess(userId, rows));
    }

    /**
     * Applica ai dati salvati le regole dei permessi (B9b): un ruolo in radice vale come {@code ROLE_ADMIN} e ha tutti i
     * permessi; quelli che non esistono nel codice si ignorano.
     *
     * @param userId id dell'utente
     * @param rows le righe dell'utente, almeno una
     * @return ruoli e permessi effettivi
     */
    private UserAccess toUserAccess(Long userId, List<UserAccessRow> rows) {
        // Prima di B9b un admin poteva creare un'authority col nome di un permesso: non deve darlo fuori dall'albero.
        Set<String> roles = rows
            .stream()
            .map(UserAccessRow::getAuthority)
            .filter(authority -> authority != null && !permissionCatalog.codes().contains(authority))
            .collect(Collectors.toCollection(HashSet::new));
        boolean administrator = rows.stream().anyMatch(UserAccessRow::getAdministrator);
        if (administrator) {
            roles.add(AuthoritiesConstants.ADMIN);
        }
        Set<String> permissions = administrator
            ? permissionCatalog.codes()
            : permissionCatalog.known(rows.stream().map(UserAccessRow::getPermission).filter(Objects::nonNull).collect(Collectors.toSet()));
        return new UserAccess(userId, rows.getFirst().getLogin(), rows.getFirst().getActivated(), roles, permissions);
    }

    /**
     * Svuota la cache alla fine della transazione in corso, o subito se non ce n'è una.
     *
     * @param eviction lo svuotamento da fare
     */
    private void afterTransaction(Runnable eviction) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            evict(eviction);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(
            new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    evict(eviction);
                }
            }
        );
    }

    /**
     * Svuota subito e segna lo svuotamento, così una lettura già iniziata non rimette in cache il valore vecchio.
     *
     * @param eviction lo svuotamento da fare
     */
    private void evict(Runnable eviction) {
        synchronized (lock) {
            evictions++;
            eviction.run();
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
        Optional<UserAccess> access = read(userId);
        synchronized (lock) {
            // Uno svuotamento durante la lettura: il valore può essere precedente alla modifica, non si conserva.
            if (evictions == evictionsBeforeRead) {
                access.ifPresent(user -> cache().put(userId, user));
            }
        }
        return access;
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
