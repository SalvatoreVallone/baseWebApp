package com.basewebapp.service.externallogin;

import com.basewebapp.domain.User;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.repository.UserExternalIdentityRepository;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.ExternalLoginProviders;
import com.basewebapp.security.SecurityUtils;
import com.basewebapp.security.access.AccessAudit;
import com.basewebapp.security.access.UserAccess;
import com.basewebapp.security.access.UserAccessService;
import com.basewebapp.service.InvalidPasswordException;
import com.basewebapp.service.dto.ExternalIdentitiesDTO;
import com.basewebapp.service.dto.ExternalIdentityDTO;
import com.basewebapp.service.externallogin.ExternalLoginException.Reason;
import java.util.List;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Account esterni dell'utente corrente (B13). L'utente è sempre quello della richiesta, mai un parametro. Collegare e
 * scollegare chiedono la password attuale: chi trova un computer lasciato aperto non si prende l'utente, e chi non conosce la
 * propria password non resta senza modo di entrare.
 */
@Service
@Transactional
public class ExternalIdentityService {

    private final UserExternalIdentityRepository identityRepository;

    private final UserAccessRepository userAccessRepository;

    private final UserAccessService userAccessService;

    private final PasswordEncoder passwordEncoder;

    private final ExternalLoginProviders providers;

    private final AccessAudit accessAudit;

    public ExternalIdentityService(
        UserExternalIdentityRepository identityRepository,
        UserAccessRepository userAccessRepository,
        UserAccessService userAccessService,
        PasswordEncoder passwordEncoder,
        ExternalLoginProviders providers,
        AccessAudit accessAudit
    ) {
        this.identityRepository = identityRepository;
        this.userAccessRepository = userAccessRepository;
        this.userAccessService = userAccessService;
        this.passwordEncoder = passwordEncoder;
        this.providers = providers;
        this.accessAudit = accessAudit;
    }

    /**
     * Gli account collegati all'utente corrente.
     *
     * @return gli account, e se ne può collegare
     * @throws AuthenticationCredentialsNotFoundException se la richiesta non è di un utente attivo
     */
    @Transactional(readOnly = true)
    public ExternalIdentitiesDTO findMine() {
        UserAccess user = currentUser();
        List<ExternalIdentityDTO> identities = identityRepository
            .findAllOfUser(user.userId())
            .stream()
            .map(identity -> new ExternalIdentityDTO(identity.getProvider(), identity.getCreatedDate()))
            .toList();
        return new ExternalIdentitiesDTO(!isAdministrator(user), identities);
    }

    /**
     * Controlla che l'utente corrente possa iniziare un collegamento. La conferma ricontrolla tutto, tranne la password.
     *
     * @param provider identificatore del provider
     * @param currentPassword la password attuale
     * @return l'id dell'utente
     * @throws ExternalLoginException se il provider è spento, l'utente è amministratore o ha già un account di quel provider
     * @throws InvalidPasswordException se la password è sbagliata
     * @throws AuthenticationCredentialsNotFoundException se la richiesta non è di un utente attivo
     */
    @Transactional(readOnly = true)
    public Long checkLink(String provider, String currentPassword) {
        checkActive(provider);
        UserAccess user = currentUser();
        if (isAdministrator(user)) {
            throw new ExternalLoginException(Reason.ADMINISTRATOR);
        }
        checkPassword(user, currentPassword);
        if (
            identityRepository
                .findAllOfUser(user.userId())
                .stream()
                .anyMatch(identity -> identity.getProvider().equals(provider))
        ) {
            throw new ExternalLoginException(Reason.ALREADY_LINKED);
        }
        return user.userId();
    }

    /**
     * L'utente corrente, per confermare un collegamento.
     *
     * @return il suo id
     * @throws AuthenticationCredentialsNotFoundException se la richiesta non è di un utente attivo
     */
    @Transactional(readOnly = true)
    public Long currentUserId() {
        return currentUser().userId();
    }

    /**
     * Scollega un account dall'utente corrente, anche amministratore; se non era collegato non fa nulla. I token già emessi
     * restano validi.
     *
     * @param provider identificatore del provider
     * @param currentPassword la password attuale
     * @throws ExternalLoginException se il provider è spento
     * @throws InvalidPasswordException se la password è sbagliata
     * @throws AuthenticationCredentialsNotFoundException se la richiesta non è di un utente attivo
     */
    public void unlink(String provider, String currentPassword) {
        checkActive(provider);
        UserAccess user = currentUser();
        checkPassword(user, currentPassword);
        if (identityRepository.deleteIdentity(user.userId(), provider) > 0) {
            accessAudit.externalIdentityUnlinked(user.login(), provider);
        }
    }

    /**
     * Rifiuta un provider che non si può usare.
     *
     * @param provider identificatore ricevuto dal client
     * @throws ExternalLoginException se non esiste o è spento
     */
    private void checkActive(String provider) {
        if (!providers.isActive(provider)) {
            throw new ExternalLoginException(Reason.UNKNOWN_PROVIDER);
        }
    }

    /**
     * L'utente della richiesta, con stato e ruoli letti dal database.
     *
     * @return l'utente, attivo
     * @throws AuthenticationCredentialsNotFoundException se la richiesta non ha un token dell'app o l'utente non è attivo
     */
    private UserAccess currentUser() {
        return SecurityUtils.getCurrentUserId()
            .flatMap(userAccessService::read)
            .filter(UserAccess::activated)
            .orElseThrow(() -> new AuthenticationCredentialsNotFoundException("No active user for the current request"));
    }

    /**
     * Confronta la password con quella salvata, letta dal database e non dalla cache.
     *
     * @param user l'utente
     * @param currentPassword la password ricevuta
     * @throws InvalidPasswordException se non è la sua
     */
    private void checkPassword(UserAccess user, String currentPassword) {
        boolean matches = userAccessRepository
            .findWithAuthorities(user.userId())
            .map(User::getPassword)
            .filter(passwordHash -> passwordEncoder.matches(currentPassword, passwordHash))
            .isPresent();
        if (!matches) {
            throw new InvalidPasswordException();
        }
    }

    /**
     * Dice se un utente entra solo con la password.
     *
     * @param user l'utente
     * @return vero con {@code ROLE_ADMIN} o con un altro ruolo in radice
     */
    private static boolean isAdministrator(UserAccess user) {
        return user.roles().contains(AuthoritiesConstants.ADMIN);
    }
}
