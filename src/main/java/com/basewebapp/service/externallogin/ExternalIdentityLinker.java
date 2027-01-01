package com.basewebapp.service.externallogin;

import com.basewebapp.config.ApplicationProperties;
import com.basewebapp.domain.User;
import com.basewebapp.domain.UserExternalIdentity;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.repository.UserExternalIdentityRepository;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.access.AccessAudit;
import com.basewebapp.security.access.UserAccess;
import com.basewebapp.security.access.UserAccessService;
import com.basewebapp.service.UserService;
import com.basewebapp.service.externallogin.ExternalLoginException.Reason;
import java.nio.ByteBuffer;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Decide che cosa fa un'identità appena verificata (B13): entra, crea un utente, si collega o viene rifiutata. L'utente si
 * trova solo con provider e {@code subject}, mai con l'email: chi controlla una casella non prende l'utente che la usa.
 *
 * <p>Di un accesso, esito, identità e utente nuovo si scrivono in una transazione sola. I lock si prendono sempre nello stesso
 * ordine: identità, utente, tentativo; la cancellazione di un utente blocca l'utente e poi le sue righe.</p>
 */
@Service
@Transactional
public class ExternalIdentityLinker {

    private final UserExternalIdentityRepository identityRepository;

    private final UserAccessRepository userAccessRepository;

    private final UserAccessService userAccessService;

    private final UserService userService;

    private final ExternalLoginAttempts attempts;

    private final AccessAudit accessAudit;

    private final ApplicationProperties.Security.ExternalLogin config;

    public ExternalIdentityLinker(
        UserExternalIdentityRepository identityRepository,
        UserAccessRepository userAccessRepository,
        UserAccessService userAccessService,
        UserService userService,
        ExternalLoginAttempts attempts,
        AccessAudit accessAudit,
        ApplicationProperties applicationProperties
    ) {
        this.identityRepository = identityRepository;
        this.userAccessRepository = userAccessRepository;
        this.userAccessService = userAccessService;
        this.userService = userService;
        this.attempts = attempts;
        this.accessAudit = accessAudit;
        // Il valore si controlla all'avvio solo con un provider attivo, in GoogleClientRegistration: a funzione spenta non conta.
        this.config = applicationProperties.getSecurity().getExternalLogin();
    }

    /**
     * Applica un'identità al tentativo di accesso da cui viene, e ne scrive l'esito.
     *
     * @param attempt il tentativo, preso al ritorno
     * @param identity l'identità, già verificata
     * @return l'esito, già scritto nel tentativo
     * @throws ExternalLoginException se il tentativo non c'è più: nessuna modifica resta
     * @throws DataIntegrityViolationException se un'altra richiesta ha appena scritto gli stessi dati, per esempio una
     *     registrazione con la stessa email: nessuna modifica resta e si può riprovare
     */
    public ExternalLoginOutcome signIn(ReturningAttempt attempt, ExternalIdentity identity) {
        Optional<UserExternalIdentity> linked = lockAndFind(identity);
        Decision decision = decide(attempt.langKey(), identity, linked);
        if (!attempts.finish(attempt.id(), decision.outcome().status(), decision.userId())) {
            throw new ExternalLoginException(Reason.EXPIRED);
        }
        return decision.outcome();
    }

    /**
     * Mette in fila chi lavora sulla stessa identità, e la cerca.
     *
     * @param identity l'identità verificata
     * @return il collegamento esistente, vuoto se non c'è
     */
    private Optional<UserExternalIdentity> lockAndFind(ExternalIdentity identity) {
        identityRepository.lockIdentity(identityKey(identity));
        return identityRepository.findIdentity(identity.provider(), identity.subject());
    }

    /**
     * L'esito di un accesso: con l'utente collegato o, se l'app lo ammette, con uno nuovo.
     *
     * @param langKey lingua della pagina di partenza, per l'utente nuovo
     * @param identity l'identità verificata
     * @param linked il collegamento esistente, vuoto se non c'è
     * @return la decisione, con l'utente se può entrare
     */
    private Decision decide(String langKey, ExternalIdentity identity, Optional<UserExternalIdentity> linked) {
        if (linked.isPresent()) {
            Long userId = linked.orElseThrow().getUserId();
            return refusal(userId)
                .map(Decision::refused)
                .orElseGet(() -> new Decision(ExternalLoginOutcome.SIGNED_IN, userId));
        }
        if (!config.allowsSignUp()) {
            return Decision.refused(ExternalLoginOutcome.NOT_LINKED);
        }
        return NewUserProfile.of(identity)
            .flatMap(profile ->
                userService.createExternalUser(profile.login(), profile.email(), profile.firstName(), profile.lastName(), langKey)
            )
            .map(user -> {
                saveIdentity(user, identity);
                accessAudit.externalUserCreated(user.getLogin(), identity.provider());
                return new Decision(ExternalLoginOutcome.SIGNED_IN, user.getId());
            })
            .orElseGet(() -> Decision.refused(ExternalLoginOutcome.EMAIL_NOT_USABLE));
    }

    /**
     * Collega un'identità all'utente che lo ha chiesto e confermato. Stato e ruoli si rileggono con l'utente bloccato: nel
     * frattempo può essere stato disattivato o promosso.
     *
     * @param userId l'utente
     * @param identity l'identità verificata
     * @return l'esito: collegata, o la causa del rifiuto
     * @throws DataIntegrityViolationException se un'altra richiesta ha appena scritto gli stessi dati: nessuna modifica resta
     *     e si può riprovare
     */
    public Link link(Long userId, ExternalIdentity identity) {
        Optional<UserExternalIdentity> linked = lockAndFind(identity);
        Optional<User> user = userAccessRepository.lockUser(userId);
        if (user.isEmpty()) {
            return Link.refused(ExternalLoginOutcome.DEACTIVATED);
        }
        Optional<ExternalLoginOutcome> refusal = refusal(userId);
        if (refusal.isPresent()) {
            return Link.refused(refusal.orElseThrow());
        }
        if (linked.isPresent() && !linked.orElseThrow().getUserId().equals(userId)) {
            return Link.refused(ExternalLoginOutcome.IN_USE);
        }
        if (
            identityRepository
                .findAllOfUser(userId)
                .stream()
                .anyMatch(other -> other.getProvider().equals(identity.provider()))
        ) {
            return Link.refused(ExternalLoginOutcome.ALREADY_LINKED);
        }
        Instant linkedAt = saveIdentity(user.orElseThrow(), identity);
        accessAudit.externalIdentityLinked(user.orElseThrow().getLogin(), identity.provider());
        return new Link(ExternalLoginOutcome.LINKED, linkedAt);
    }

    /**
     * Perché un utente non può usare un provider esterno, con stato e ruoli letti dal database.
     *
     * @param userId id dell'utente
     * @return il motivo, vuoto se può
     */
    private Optional<ExternalLoginOutcome> refusal(Long userId) {
        return refusal(userAccessService.read(userId));
    }

    /**
     * Perché un utente non può usare un provider esterno.
     *
     * @param access stato e ruoli letti dal database, vuoto se l'utente non esiste
     * @return il motivo, vuoto se può: non esiste o è disattivato, oppure è amministratore, con qualsiasi ruolo in radice
     */
    static Optional<ExternalLoginOutcome> refusal(Optional<UserAccess> access) {
        if (access.filter(UserAccess::activated).isEmpty()) {
            return Optional.of(ExternalLoginOutcome.DEACTIVATED);
        }
        return access.filter(user -> user.roles().contains(AuthoritiesConstants.ADMIN)).map(user -> ExternalLoginOutcome.ADMINISTRATOR);
    }

    /**
     * Salva subito il collegamento.
     *
     * @param user l'utente, già nel database
     * @param identity l'identità verificata
     * @return il momento salvato, con la precisione del database
     */
    private Instant saveIdentity(User user, ExternalIdentity identity) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        identityRepository.saveAndFlush(new UserExternalIdentity(user.getId(), identity.provider(), identity.subject(), now));
        return now;
    }

    /**
     * Il numero con cui mettere in fila chi lavora sulla stessa identità. Due identità diverse con lo stesso numero si
     * aspettano soltanto.
     *
     * @param identity l'identità
     * @return i primi 64 bit dell'impronta di provider e {@code subject}
     */
    private static long identityKey(ExternalIdentity identity) {
        return ByteBuffer.wrap(ExternalLoginAttempts.sha256(identity.provider() + ' ' + identity.subject())).getLong();
    }

    /**
     * L'esito di un collegamento.
     *
     * @param outcome l'esito
     * @param linkedAt quando è stato collegato, {@code null} per un rifiuto
     */
    public record Link(ExternalLoginOutcome outcome, Instant linkedAt) {
        /**
         * Un rifiuto.
         *
         * @param outcome il motivo
         * @return l'esito, senza data
         */
        static Link refused(ExternalLoginOutcome outcome) {
            return new Link(outcome, null);
        }
    }

    /**
     * L'esito di un accesso, con l'utente a cui si riferisce.
     *
     * @param outcome l'esito
     * @param userId l'utente entrato, {@code null} per un rifiuto
     */
    private record Decision(ExternalLoginOutcome outcome, Long userId) {
        /**
         * Un rifiuto.
         *
         * @param outcome il motivo
         * @return la decisione, senza utente
         */
        static Decision refused(ExternalLoginOutcome outcome) {
            return new Decision(outcome, null);
        }
    }
}
