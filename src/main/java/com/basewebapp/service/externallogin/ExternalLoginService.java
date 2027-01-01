package com.basewebapp.service.externallogin;

import com.basewebapp.domain.ExternalLoginAttempt.Purpose;
import com.basewebapp.domain.User;
import com.basewebapp.domain.UserExternalIdentity;
import com.basewebapp.management.SecurityMetersService;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.security.DomainUserDetailsService.UserWithId;
import com.basewebapp.security.access.UserAccessService;
import com.basewebapp.service.dto.ExternalIdentityDTO;
import com.basewebapp.service.externallogin.ExternalIdentityLinker.Link;
import com.basewebapp.service.externallogin.ExternalLoginException.Reason;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Esito di un accesso con un provider esterno (B13), dal ritorno alla consegna. Ogni esito si conta una volta, dove si
 * decide: un accesso riuscito solo quando la pagina lo ritira, un collegamento quando lo si conferma. Non è transazionale:
 * lo sono i servizi che usa.
 */
@Service
public class ExternalLoginService {

    private static final Logger LOG = LoggerFactory.getLogger(ExternalLoginService.class);

    private static final String CONCURRENT_CHANGE = "concurrent_change";

    private final ExternalLoginAttempts attempts;

    private final ExternalIdentityLinker identityLinker;

    private final UserAccessRepository userAccessRepository;

    private final UserAccessService userAccessService;

    private final SecurityMetersService securityMetersService;

    public ExternalLoginService(
        ExternalLoginAttempts attempts,
        ExternalIdentityLinker identityLinker,
        UserAccessRepository userAccessRepository,
        UserAccessService userAccessService,
        SecurityMetersService securityMetersService
    ) {
        this.attempts = attempts;
        this.identityLinker = identityLinker;
        this.userAccessRepository = userAccessRepository;
        this.userAccessService = userAccessService;
        this.securityMetersService = securityMetersService;
    }

    /**
     * Registra un'identità confermata dal provider. Un accesso si decide subito. Un collegamento si conserva soltanto: al
     * ritorno non si sa chi sta usando il browser, e lo deve confermare l'utente che lo ha avviato.
     *
     * @param attempt il tentativo, preso al ritorno
     * @param identity l'identità, con firma, scadenza e {@code nonce} già controllati
     */
    public void confirm(ReturningAttempt attempt, ExternalIdentity identity) {
        String subject = identity.subject();
        if (!StringUtils.hasText(subject) || subject.length() > UserExternalIdentity.SUBJECT_MAX_LENGTH) {
            fail(attempt, ExternalLoginOutcome.FAILED, "invalid_subject");
            return;
        }
        if (attempt.purpose() == Purpose.LINK) {
            if (!attempts.holdLink(attempt.id(), subject)) {
                expire(identity.provider());
            }
            return;
        }
        ExternalLoginOutcome outcome;
        try {
            outcome = tryTwice(() -> identityLinker.signIn(attempt, identity));
        } catch (ExternalLoginException e) {
            expire(identity.provider());
            return;
        } catch (DataIntegrityViolationException | ConcurrencyFailureException e) {
            fail(attempt, ExternalLoginOutcome.FAILED, CONCURRENT_CHANGE);
            return;
        }
        if (outcome != ExternalLoginOutcome.SIGNED_IN) {
            refuse(identity.provider(), outcome);
        }
    }

    /**
     * Esegue un'operazione e, se si scontra con una modifica fatta insieme, la ripete una volta su ciò che c'è adesso.
     *
     * @param <T> il tipo del risultato
     * @param operation un'operazione con una transazione sua, che in caso d'errore non lascia modifiche
     * @return il risultato
     * @throws DataIntegrityViolationException se anche la seconda volta un'altra richiesta ha scritto gli stessi dati
     * @throws ConcurrencyFailureException se anche la seconda volta il database ha interrotto la transazione
     */
    private static <T> T tryTwice(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (DataIntegrityViolationException | ConcurrencyFailureException e) {
            // Senza l'eccezione: il messaggio del database può contenere l'email.
            LOG.debug("External login decided again after a concurrent change");
            return operation.get();
        }
    }

    /**
     * Registra un ritorno senza un'identità: annullato, o senza una risposta valida del provider.
     *
     * @param attempt il tentativo, preso al ritorno
     * @param outcome {@link ExternalLoginOutcome#CANCELLED} o {@link ExternalLoginOutcome#FAILED}
     * @param errorCode codice dell'errore per il log, mai la sua descrizione: può contenere i dati della persona
     */
    public void fail(ReturningAttempt attempt, ExternalLoginOutcome outcome, String errorCode) {
        String provider = attempt.authorization().provider();
        attempts.finish(attempt.id(), outcome.status(), null);
        if (outcome == ExternalLoginOutcome.FAILED) {
            warn(provider, errorCode);
        }
        track(provider, outcome);
    }

    /**
     * Scrive la causa di un errore.
     *
     * @param provider identificatore del provider
     * @param errorCode codice dell'errore, mai la sua descrizione
     */
    private static void warn(String provider, String errorCode) {
        LOG.warn("External login failed: provider={} error={}", provider, errorCode);
    }

    /**
     * Registra un ritorno a cui non corrisponde nessun tentativo valido.
     *
     * @param provider identificatore di un provider attivo
     */
    public void expire(String provider) {
        refuse(provider, ExternalLoginOutcome.EXPIRED);
    }

    /**
     * Consegna l'esito alla pagina, una volta sola; un collegamento in attesa resta, per {@link #completeLink}. Chi entra
     * si valuta con stato e ruoli di adesso, non con quelli del ritorno.
     *
     * @param ticket valore del cookie, {@code null} se manca
     * @return l'esito, se positivo
     * @throws ExternalLoginException con il motivo, se non lo è
     */
    public ExternalLoginCompletion complete(String ticket) {
        FinishedAttempt attempt = attempts.consume(ticket).orElseThrow(() -> new ExternalLoginException(Reason.EXPIRED));
        return switch (attempt.status()) {
            case SIGNED_IN -> new ExternalLoginCompletion(attempt.provider(), signedInUser(attempt), attempt.rememberMe());
            case LINK_PENDING -> new ExternalLoginCompletion(attempt.provider(), null, attempt.rememberMe());
            case CANCELLED -> throw new ExternalLoginException(Reason.CANCELLED);
            case NOT_ALLOWED -> throw new ExternalLoginException(Reason.NOT_ALLOWED);
            case FAILED, STARTED -> throw new ExternalLoginException(Reason.FAILED);
        };
    }

    /**
     * Conclude un collegamento, se a confermarlo è l'utente che lo ha avviato. Il tentativo si consuma comunque: su un
     * computer condiviso, chi trova quello di un altro lo annulla.
     *
     * @param ticket valore del cookie, {@code null} se manca
     * @param userId l'utente della richiesta
     * @return l'account collegato
     * @throws ExternalLoginException con il motivo del rifiuto
     */
    public ExternalIdentityDTO completeLink(String ticket, Long userId) {
        PendingLink pending = attempts.consumeLink(ticket).orElseThrow(() -> new ExternalLoginException(Reason.EXPIRED));
        String provider = pending.identity().provider();
        if (!pending.userId().equals(userId)) {
            refuse(provider, ExternalLoginOutcome.OTHER_USER);
            throw new ExternalLoginException(Reason.OTHER_USER);
        }
        Link link;
        try {
            link = tryTwice(() -> identityLinker.link(userId, pending.identity()));
        } catch (DataIntegrityViolationException | ConcurrencyFailureException e) {
            warn(provider, CONCURRENT_CHANGE);
            track(provider, ExternalLoginOutcome.FAILED);
            throw new ExternalLoginException(Reason.FAILED);
        }
        if (link.outcome() != ExternalLoginOutcome.LINKED) {
            refuse(provider, link.outcome());
            throw new ExternalLoginException(linkRefusal(link.outcome()));
        }
        track(provider, link.outcome());
        return new ExternalIdentityDTO(provider, link.linkedAt());
    }

    /**
     * Il motivo da dire a chi non può collegare: è il suo utente, quindi si può essere precisi.
     *
     * @param outcome la causa
     * @return il motivo
     */
    private static Reason linkRefusal(ExternalLoginOutcome outcome) {
        return switch (outcome) {
            case IN_USE -> Reason.IN_USE;
            case ALREADY_LINKED -> Reason.ALREADY_LINKED;
            case ADMINISTRATOR -> Reason.ADMINISTRATOR;
            default -> Reason.NOT_ALLOWED;
        };
    }

    /**
     * L'utente per cui emettere il token.
     *
     * @param attempt un accesso riuscito
     * @return l'utente, attivo e con i ruoli letti dal database
     * @throws ExternalLoginException se nel frattempo è stato disattivato, cancellato o promosso amministratore
     */
    private UserWithId signedInUser(FinishedAttempt attempt) {
        // Prima l'utente, poi il controllo: se cambia nel mezzo si rifiuta.
        Optional<User> user = userAccessRepository.findWithAuthorities(attempt.userId());
        ExternalLoginOutcome outcome = ExternalIdentityLinker.refusal(userAccessService.read(attempt.userId())).orElse(
            ExternalLoginOutcome.SIGNED_IN
        );
        if (user.isEmpty() || outcome != ExternalLoginOutcome.SIGNED_IN) {
            refuse(attempt.provider(), outcome);
            throw new ExternalLoginException(Reason.NOT_ALLOWED);
        }
        track(attempt.provider(), outcome);
        return UserWithId.fromUser(user.orElseThrow());
    }

    /**
     * Scrive la causa di un rifiuto, che la risposta non dice, e lo conta.
     *
     * @param provider identificatore del provider
     * @param outcome la causa
     */
    private void refuse(String provider, ExternalLoginOutcome outcome) {
        LOG.info("External login refused: provider={} cause={}", provider, outcome.tag());
        track(provider, outcome);
    }

    /**
     * Conta un esito.
     *
     * @param provider identificatore del provider
     * @param outcome l'esito
     */
    private void track(String provider, ExternalLoginOutcome outcome) {
        securityMetersService.trackExternalLogin(provider, outcome.tag());
    }
}
