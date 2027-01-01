package com.basewebapp.service.externallogin;

import com.basewebapp.domain.User;
import com.basewebapp.domain.UserExternalIdentity;
import com.basewebapp.management.SecurityMetersService;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.security.DomainUserDetailsService.UserWithId;
import com.basewebapp.security.access.UserAccessService;
import com.basewebapp.service.externallogin.ExternalLoginException.Reason;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Esito di un accesso con un provider esterno (B13), dal ritorno alla consegna. Ogni esito si conta una volta, dove si
 * decide: un accesso riuscito solo quando la pagina lo ritira. Non è transazionale: lo sono i servizi che usa.
 */
@Service
public class ExternalLoginService {

    private static final Logger LOG = LoggerFactory.getLogger(ExternalLoginService.class);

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
     * Registra un'identità confermata dal provider. Se nel frattempo un'altra richiesta ha scritto gli stessi dati, per
     * esempio una registrazione con la stessa email, decide di nuovo su ciò che c'è adesso.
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
        ExternalLoginOutcome outcome;
        try {
            outcome = applyTwice(attempt, identity);
        } catch (ExternalLoginException e) {
            expire(attempt.authorization().provider());
            return;
        } catch (DataIntegrityViolationException | ConcurrencyFailureException e) {
            fail(attempt, ExternalLoginOutcome.FAILED, "concurrent_change");
            return;
        }
        if (outcome == ExternalLoginOutcome.LINKED) {
            track(identity.provider(), outcome);
        } else if (outcome != ExternalLoginOutcome.SIGNED_IN) {
            refuse(identity.provider(), outcome);
        }
    }

    /**
     * Applica un'identità e, se si scontra con una modifica fatta insieme, ci riprova una volta.
     *
     * @param attempt il tentativo, preso al ritorno
     * @param identity l'identità già verificata
     * @return l'esito
     * @throws ExternalLoginException se il tentativo non c'è più
     */
    private ExternalLoginOutcome applyTwice(ReturningAttempt attempt, ExternalIdentity identity) {
        try {
            return identityLinker.apply(attempt, identity);
        } catch (DataIntegrityViolationException | ConcurrencyFailureException e) {
            // Senza l'eccezione: il messaggio del database può contenere l'email.
            LOG.debug("External login decided again after a concurrent change");
            return identityLinker.apply(attempt, identity);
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
        attempts.finish(attempt.id(), outcome.status(attempt.purpose()), null);
        if (outcome == ExternalLoginOutcome.FAILED) {
            LOG.warn("External login failed: provider={} error={}", provider, errorCode);
        }
        track(provider, outcome);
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
     * Consegna l'esito alla pagina, una volta sola. Chi entra si valuta con stato e ruoli di adesso, non con quelli del
     * ritorno.
     *
     * @param ticket valore del cookie, {@code null} se manca
     * @return l'esito, se positivo
     * @throws ExternalLoginException con il motivo, se non lo è
     */
    public ExternalLoginCompletion complete(String ticket) {
        FinishedAttempt attempt = attempts.consume(ticket).orElseThrow(() -> new ExternalLoginException(Reason.EXPIRED));
        return switch (attempt.status()) {
            case SIGNED_IN -> new ExternalLoginCompletion(attempt.provider(), signedInUser(attempt), attempt.rememberMe());
            case LINKED -> new ExternalLoginCompletion(attempt.provider(), null, attempt.rememberMe());
            case CANCELLED -> throw new ExternalLoginException(Reason.CANCELLED);
            case NOT_ALLOWED -> throw new ExternalLoginException(Reason.NOT_ALLOWED);
            case IN_USE -> throw new ExternalLoginException(Reason.IN_USE);
            case ALREADY_LINKED -> throw new ExternalLoginException(Reason.ALREADY_LINKED);
            case ADMINISTRATOR -> throw new ExternalLoginException(Reason.ADMINISTRATOR);
            case FAILED, STARTED -> throw new ExternalLoginException(Reason.FAILED);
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
