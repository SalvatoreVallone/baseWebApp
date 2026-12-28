package com.basewebapp.service;

import com.basewebapp.config.Constants;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

/**
 * Lingue in cui l'app sa parlare (B11), ricavate dai file {@code i18n/messages_<lingua>.properties}: una lingua
 * aggiunta con JHipster vale subito, senza un elenco da aggiornare a mano.
 *
 * <p>Una lingua sconosciuta si corregge e non si rifiuta: un'app mobile con il telefono in francese deve
 * poter registrare un utente.</p>
 */
@Component
public class SupportedLanguages {

    private static final String FILE_PREFIX = "messages_";

    private static final String FILE_SUFFIX = ".properties";

    private static final int SCRIPT_LENGTH = 4;

    private final Set<String> languages;

    // @Autowired esplicito: l'altro costruttore serve ai test.
    @Autowired
    public SupportedLanguages() {
        this(messageFiles());
    }

    SupportedLanguages(Collection<String> messageFiles) {
        this.languages = messageFiles
            .stream()
            .map(name -> canonical(name.substring(FILE_PREFIX.length(), name.length() - FILE_SUFFIX.length())))
            .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * La lingua da usare al posto di quella ricevuta: la stessa se c'è, altrimenti quella di base
     * ({@code it-IT} diventa {@code it}), altrimenti quella di default.
     *
     * @param langKey lingua ricevuta o salvata, senza distinzione fra maiuscole e minuscole; può essere {@code null}
     * @return una lingua presente nell'app, scritta come nelle chiavi di JHipster, per esempio {@code pt-br}
     */
    public String resolve(String langKey) {
        String candidate = langKey == null ? "" : canonical(langKey);
        while (!candidate.isEmpty()) {
            if (languages.contains(candidate)) {
                return candidate;
            }
            candidate = candidate.substring(0, Math.max(0, candidate.lastIndexOf('-')));
        }
        return Constants.DEFAULT_LANGUAGE;
    }

    /**
     * Scrive una lingua come fa JHipster: tutto minuscolo tranne l'alfabeto, per esempio {@code uz-Cyrl-uz}.
     *
     * @param language lingua con le parti separate da {@code -} o da {@code _}
     * @return la lingua con il separatore {@code -}
     */
    private static String canonical(String language) {
        return Arrays.stream(language.split("[-_]"))
            .map(part -> part.toLowerCase(Locale.ENGLISH))
            .map(part -> part.length() == SCRIPT_LENGTH ? part.substring(0, 1).toUpperCase(Locale.ENGLISH) + part.substring(1) : part)
            .collect(Collectors.joining("-"));
    }

    /**
     * Cerca i file dei messaggi, anche dentro i jar.
     *
     * @return i nomi dei file, senza quello di riserva {@code messages.properties}
     * @throws UncheckedIOException se il classpath non si può leggere
     */
    private static Collection<String> messageFiles() {
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver().getResources(
                "classpath*:i18n/" + FILE_PREFIX + "*" + FILE_SUFFIX
            );
            return Arrays.stream(resources).map(Resource::getFilename).filter(Objects::nonNull).toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to read the languages of the application", e);
        }
    }
}
