package com.basewebapp.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Conteggi per client in finestre temporali a lunghezza fissa, in memoria: la logica comune a
 * {@link LoginRateLimiter} e {@link AccountRateLimiter}, che hanno ciascuno i propri.
 *
 * <p>Soglia, durata e tetto arrivano a ogni chiamata dalla configurazione del limite.</p>
 */
class RequestWindows {

    private final Clock clock;

    private final ConcurrentMap<String, Window> windows = new ConcurrentHashMap<>();

    RequestWindows(Clock clock) {
        this.clock = clock;
    }

    /**
     * Quanto il client deve attendere, se ha raggiunto la soglia. Una finestra scaduta si rimuove.
     *
     * @param clientId chiave del client
     * @param threshold conteggio da cui il client è bloccato
     * @param length durata della finestra
     * @return il tempo che manca alla fine della finestra, vuoto se il client è sotto la soglia
     */
    Optional<Duration> retryAfter(String clientId, int threshold, Duration length) {
        Window window = windows.get(clientId);
        if (window == null) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        if (isExpired(window, length, now)) {
            windows.remove(clientId, window);
            return Optional.empty();
        }
        if (window.count() < threshold) {
            return Optional.empty();
        }
        Duration remaining = length.minus(Duration.between(window.startedAt(), now));
        return Optional.of(remaining.isNegative() ? Duration.ZERO : remaining);
    }

    /**
     * Aggiunge uno al conteggio del client. Il primo, o il primo dopo la scadenza, apre una finestra nuova; i
     * successivi non la prolungano.
     *
     * @param clientId chiave del client
     * @param length durata della finestra
     * @param maxTracked tetto ai client in memoria; zero o negativo per non averne
     * @return il conteggio del client, compreso questo
     */
    int increment(String clientId, Duration length, int maxTracked) {
        Instant now = clock.instant();
        Window updated = windows.compute(clientId, (key, window) ->
            window == null || isExpired(window, length, now) ? new Window(now, 1) : new Window(window.startedAt(), window.count() + 1)
        );
        evictIfNeeded(length, maxTracked, now);
        return updated.count();
    }

    /**
     * Azzera il conteggio del client.
     *
     * @param clientId chiave del client
     */
    void reset(String clientId) {
        windows.remove(clientId);
    }

    /**
     * Numero di client in memoria.
     *
     * @return il numero, comprese le finestre scadute e non ancora rimosse
     */
    int size() {
        return windows.size();
    }

    /**
     * Se la finestra è finita: l'istante finale è già fuori.
     *
     * @param window finestra del client
     * @param length durata della finestra
     * @param now istante della richiesta
     * @return vero se il conteggio non vale più
     */
    private static boolean isExpired(Window window, Duration length, Instant now) {
        return !now.isBefore(window.startedAt().plus(length));
    }

    /**
     * Mantiene la mappa sotto il tetto: prima scarta le finestre scadute, poi, se non basta, quelle iniziate
     * da più tempo (le più vicine alla scadenza).
     *
     * @param length durata della finestra
     * @param maxTracked tetto ai client; zero o negativo per non averne
     * @param now istante con cui valutare le scadenze
     */
    private void evictIfNeeded(Duration length, int maxTracked, Instant now) {
        if (maxTracked <= 0 || windows.size() <= maxTracked) {
            return;
        }
        windows.entrySet().removeIf(entry -> isExpired(entry.getValue(), length, now));
        int excess = windows.size() - maxTracked;
        if (excess <= 0) {
            return;
        }
        windows
            .entrySet()
            .stream()
            .sorted(Comparator.comparing(entry -> entry.getValue().startedAt()))
            .limit(excess)
            .map(Map.Entry::getKey)
            .toList()
            .forEach(windows::remove);
    }

    /** Finestra di conteggio immutabile: istante di inizio e richieste contate. */
    private record Window(Instant startedAt, int count) {}
}
