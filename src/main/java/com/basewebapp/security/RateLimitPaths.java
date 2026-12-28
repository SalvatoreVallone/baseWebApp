package com.basewebapp.security;

import java.util.List;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

/** Percorsi configurati per i rate limit, controllati all'avvio (B11). */
final class RateLimitPaths {

    private RateLimitPaths() {}

    /**
     * Verifica che ogni percorso si possa usare: uno sbagliato, per esempio senza {@code /} iniziale o con una graffa non chiusa, farebbe
     * fallire ogni richiesta {@code POST} dell'app.
     *
     * @param property nome della proprietà, da citare nell'errore
     * @param paths i percorsi configurati, {@code null} se non ce ne sono
     * @throws IllegalStateException se un percorso non è valido: l'app non parte
     */
    static void validate(String property, List<String> paths) {
        for (String path : orEmpty(paths)) {
            if (path == null) {
                throw new IllegalStateException("Empty path in " + property);
            }
            try {
                PathPatternRequestMatcher.withDefaults().matcher(path);
            } catch (IllegalArgumentException e) {
                // Senza la causa: per una graffa non chiusa Spring Boot mostrerebbe solo quella, che non cita la proprietà.
                throw new IllegalStateException("Invalid path '" + path + "' in " + property + ": " + e.getMessage());
            }
        }
    }

    /**
     * Un elenco mai nullo.
     *
     * @param paths i percorsi configurati, {@code null} se non ce ne sono
     * @return gli stessi percorsi, o un elenco vuoto
     */
    static List<String> orEmpty(List<String> paths) {
        return paths == null ? List.of() : paths;
    }
}
