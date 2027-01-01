package com.basewebapp.service.externallogin;

import com.basewebapp.domain.ExternalLoginAttempt;
import com.basewebapp.domain.ExternalLoginAttempt.Purpose;
import com.basewebapp.domain.ExternalLoginAttempt.Status;
import com.basewebapp.repository.ExternalLoginAttemptRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.data.domain.Limit;
import org.springframework.security.crypto.keygen.Base64StringKeyGenerator;
import org.springframework.security.crypto.keygen.StringKeyGenerator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Accessi esterni in corso (B13): partenza, ritorno, esito, consegna. Ogni passaggio è una transazione breve che blocca la
 * riga: nessuna resta aperta mentre si aspetta il provider.
 */
@Service
@Transactional
public class ExternalLoginAttempts {

    /** Tempo per scegliere l'account nella pagina del provider; anche la durata del cookie. */
    public static final Duration START_VALIDITY = Duration.ofMinutes(10);

    /** Tempo per consegnare l'esito dopo il ritorno: la pagina lo chiede subito. */
    static final Duration RETURN_VALIDITY = Duration.ofMinutes(2);

    /** Righe scadute tolte a ogni avvio: più di quella che si aggiunge, ma con un costo limitato per la richiesta. */
    private static final int CLEANUP_LIMIT = 100;

    private static final int TICKET_BYTES = 32;

    /** La forma dei valori che l'app genera; altro non si cerca nemmeno: PostgreSQL rifiuta, per esempio, il carattere zero. */
    private static final Pattern STATE = Pattern.compile("[A-Za-z0-9_=-]{1,100}");

    private final ExternalLoginAttemptRepository attemptRepository;

    private final StringKeyGenerator ticketGenerator = new Base64StringKeyGenerator(Base64.getUrlEncoder().withoutPadding(), TICKET_BYTES);

    public ExternalLoginAttempts(ExternalLoginAttemptRepository attemptRepository) {
        this.attemptRepository = attemptRepository;
    }

    /**
     * Registra una partenza e toglie i tentativi scaduti. La pulizia sta qui e non in un lavoro notturno, che con
     * un'istanza spenta quando non serve può non partire.
     *
     * @param authorization i valori da ritrovare al ritorno, completi
     * @param purpose che cosa chiede la persona
     * @param userId l'utente a cui collegare l'identità, {@code null} per un accesso
     * @param rememberMe vero se la persona vuole restare collegata
     * @param langKey lingua della pagina, {@code null} se sconosciuta
     * @return il valore casuale da mettere nel cookie; nel database resta solo la sua impronta
     * @throws IllegalArgumentException se manca un valore
     */
    public String createTicket(ExternalAuthorization authorization, Purpose purpose, Long userId, boolean rememberMe, String langKey) {
        if (!authorization.isComplete()) {
            throw new IllegalArgumentException("Incomplete authorization request");
        }
        Instant now = Instant.now();
        String ticket = ticketGenerator.generateKey();
        ExternalLoginAttempt attempt = new ExternalLoginAttempt();
        attempt.setTicketHash(hash(ticket));
        attempt.setProvider(authorization.provider());
        attempt.setPurpose(purpose);
        attempt.setUserId(userId);
        attempt.setRememberMe(rememberMe);
        attempt.setLangKey(langKey);
        attempt.setState(authorization.state());
        attempt.setNonce(authorization.nonce());
        attempt.setCodeVerifier(authorization.codeVerifier());
        attempt.setRedirectUri(authorization.redirectUri());
        attempt.setExpiresAt(now.plus(START_VALIDITY));
        // Prima l'inserimento, che aspetta chi sta cancellando l'utente, poi la pulizia: al contrario, tenendo una riga scaduta
        // dello stesso utente, i due si aspetterebbero a vicenda.
        attemptRepository.saveAndFlush(attempt);
        attemptRepository.deleteAllInBatch(attemptRepository.lockExpired(now, Limit.of(CLEANUP_LIMIT)));
        return ticket;
    }

    /**
     * Prende il tentativo a cui appartiene un ritorno, una volta sola. Se qualcosa non coincide non cambia nulla: un ritorno
     * sbagliato non fa perdere un accesso in corso nello stesso browser.
     *
     * @param ticket valore del cookie
     * @param state valore ricevuto nell'indirizzo di ritorno
     * @param provider provider del percorso
     * @return il tentativo, vuoto se non c'è, è scaduto, è già stato preso o è incompleto
     */
    public Optional<ReturningAttempt> take(String ticket, String state, String provider) {
        if (ticket == null || state == null || !STATE.matcher(state).matches()) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        return attemptRepository
            .lockReturning(hash(ticket), state, provider)
            .filter(attempt -> attempt.getStatus() == Status.STARTED && attempt.getExpiresAt().isAfter(now))
            .map(attempt -> {
                var authorization = new ExternalAuthorization(
                    attempt.getProvider(),
                    attempt.getState(),
                    attempt.getNonce(),
                    attempt.getCodeVerifier(),
                    attempt.getRedirectUri()
                );
                attempt.clearSecrets(now.plus(RETURN_VALIDITY));
                return new ReturningAttempt(attempt.getId(), attempt.getPurpose(), attempt.getLangKey(), authorization);
            })
            .filter(attempt -> attempt.authorization().isComplete());
    }

    /**
     * Scrive l'esito di un tentativo preso con {@link #take}, da consegnare entro {@link #RETURN_VALIDITY}.
     *
     * @param attemptId id del tentativo
     * @param status l'esito
     * @param userId l'utente entrato, {@code null} per lasciare quello che c'è
     * @return falso se il tentativo non c'è più, per esempio perché l'utente è stato cancellato
     */
    public boolean finish(Long attemptId, Status status, Long userId) {
        Optional<ExternalLoginAttempt> found = attemptRepository.lockById(attemptId);
        found.ifPresent(attempt -> {
            attempt.setStatus(status);
            if (userId != null) {
                attempt.setUserId(userId);
            }
            attempt.setExpiresAt(Instant.now().plus(RETURN_VALIDITY));
        });
        return found.isPresent();
    }

    /**
     * Conserva l'identità di un collegamento preso con {@link #take}, da confermare entro {@link #RETURN_VALIDITY}.
     *
     * @param attemptId id del tentativo
     * @param subject identificatore della persona presso il provider, già verificato
     * @return falso se il tentativo non c'è più, per esempio perché l'utente è stato cancellato
     */
    public boolean holdLink(Long attemptId, String subject) {
        Optional<ExternalLoginAttempt> found = attemptRepository.lockById(attemptId);
        found.ifPresent(attempt -> {
            attempt.setStatus(Status.LINK_PENDING);
            attempt.setSubject(subject);
            attempt.setExpiresAt(Instant.now().plus(RETURN_VALIDITY));
        });
        return found.isPresent();
    }

    /**
     * Consegna l'esito e cancella il tentativo: la seconda volta non c'è più. Restano com'è uno in attesa del ritorno e un
     * collegamento da confermare con {@link #consumeLink}.
     *
     * @param ticket valore del cookie, {@code null} se manca
     * @return il tentativo finito, vuoto se non c'è, è scaduto o non è ancora finito
     */
    public Optional<FinishedAttempt> consume(String ticket) {
        if (ticket == null) {
            return Optional.empty();
        }
        return attemptRepository
            .lockByTicketHash(hash(ticket))
            .filter(attempt -> attempt.getStatus() != Status.STARTED)
            .filter(attempt -> {
                boolean valid = attempt.getExpiresAt().isAfter(Instant.now());
                if (!valid || attempt.getStatus() != Status.LINK_PENDING) {
                    attemptRepository.delete(attempt);
                }
                return valid;
            })
            .map(attempt -> new FinishedAttempt(attempt.getProvider(), attempt.getStatus(), attempt.getUserId(), attempt.isRememberMe()));
    }

    /**
     * Toglie un collegamento in attesa, chiunque lo chieda: il confronto con l'utente spetta a chi chiama. Un tentativo in un
     * altro stato resta com'è.
     *
     * @param ticket valore del cookie, {@code null} se manca
     * @return il collegamento, vuoto se non c'è o è scaduto
     */
    public Optional<PendingLink> consumeLink(String ticket) {
        if (ticket == null) {
            return Optional.empty();
        }
        return attemptRepository
            .lockByTicketHash(hash(ticket))
            .filter(attempt -> attempt.getStatus() == Status.LINK_PENDING)
            .filter(attempt -> {
                attemptRepository.delete(attempt);
                return attempt.getExpiresAt().isAfter(Instant.now());
            })
            .map(attempt ->
                new PendingLink(
                    attempt.getUserId(),
                    new ExternalIdentity(attempt.getProvider(), attempt.getSubject(), null, false, null, null)
                )
            );
    }

    /**
     * L'impronta con cui si cerca un tentativo: chi legge il database non ricava il cookie. Basta SHA-256, perché il valore è
     * casuale e di 256 bit.
     *
     * @param ticket valore del cookie
     * @return l'impronta SHA-256 in esadecimale, 64 caratteri
     */
    private static String hash(String ticket) {
        return HexFormat.of().formatHex(sha256(ticket));
    }

    /**
     * Calcola SHA-256 di un testo.
     *
     * @param text il testo
     * @return i 32 byte dell'impronta
     * @throws IllegalStateException se la JVM non ha SHA-256, che è obbligatorio in Java
     */
    static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
