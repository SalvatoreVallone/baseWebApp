package com.basewebapp.service;

import com.basewebapp.config.ApplicationProperties;
import com.basewebapp.domain.User;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.access.UserAccessService;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tech.jhipster.config.JHipsterConstants;
import tech.jhipster.security.RandomUtil;

/**
 * In produzione non lascia attivo nessun account con le password note di {@code data/user.csv} (B10).
 *
 * <p>È un {@link SmartInitializingSingleton}: gira a ogni avvio dopo Liquibase e prima che il server web apra
 * la porta. Se lancia un'eccezione l'app non parte e la transazione non cambia nulla. Vedi docs/deploy.md §1.5.</p>
 */
@Component
@Profile(JHipsterConstants.SPRING_PROFILE_PRODUCTION)
public class DefaultAccountsGuard implements SmartInitializingSingleton {

    /** Valore scritto a mano al posto dell'hash per chiedere una nuova password: non è un hash, nessuno entra. */
    static final String RESET_MARKER = "RESET";

    static final int PASSWORD_MIN_LENGTH = 12;

    /** Il massimo di BCrypt, come {@code ManagedUserVM.PASSWORD_MAX_LENGTH}, che da qui non si può usare. */
    static final int PASSWORD_MAX_BYTES = 72;

    private static final Logger LOG = LoggerFactory.getLogger(DefaultAccountsGuard.class);

    /** Id e login di {@code data/user.csv}; le password sono uguali ai login. */
    private static final List<Long> DEFAULT_IDS = List.of(1L, 2L);

    private static final List<String> DEFAULT_LOGINS = List.of("admin", "user");

    private final UserAccessRepository userAccessRepository;

    private final UserAccessService userAccessService;

    private final PasswordEncoder passwordEncoder;

    private final ApplicationProperties applicationProperties;

    public DefaultAccountsGuard(
        UserAccessRepository userAccessRepository,
        UserAccessService userAccessService,
        PasswordEncoder passwordEncoder,
        ApplicationProperties applicationProperties
    ) {
        this.userAccessRepository = userAccessRepository;
        this.userAccessService = userAccessService;
        this.passwordEncoder = passwordEncoder;
        this.applicationProperties = applicationProperties;
    }

    @Override
    @Transactional
    public void afterSingletonsInstantiated() {
        // Lo stesso lock dell'ultimo admin (B9a): mette in fila le istanze che partono insieme e le modifiche degli admin.
        userAccessRepository.lockAuthority(AuthoritiesConstants.ADMIN);
        List<User> defaultAccounts = lockDefaultAccounts();
        List<User> waitingAdmins = lockAdminsWaitingForPassword();
        List<Long> activeAdminIds = userAccessRepository.findActiveUserIdsByAuthority(AuthoritiesConstants.ADMIN);
        if (activeAdminIds.isEmpty()) {
            LOG.warn("There is no active administrator: nobody can manage the users. See docs/deploy.md");
        }
        Optional<User> defaultAdmin = defaultAccounts
            .stream()
            .filter(user -> activeAdminIds.contains(user.getId()))
            .findFirst();

        if (!hasInitialPassword()) {
            if (!waitingAdmins.isEmpty()) {
                throw new IllegalStateException(
                    "An administrator is waiting for a new password: set INITIAL_ADMIN_PASSWORD, " +
                        "check that it reaches the application and start again. See docs/deploy.md"
                );
            }
            List<Long> defaultIds = defaultAccounts.stream().map(User::getId).toList();
            if (defaultAdmin.isPresent() && defaultIds.containsAll(activeAdminIds)) {
                throw new IllegalStateException(
                    "The administrator still has the default password: set INITIAL_ADMIN_PASSWORD, " +
                        "check that it reaches the application and start again. See docs/deploy.md"
                );
            }
            defaultAccounts.forEach(this::disable);
            return;
        }
        waitingAdmins.forEach(this::setInitialPassword);
        defaultAdmin.ifPresent(this::setInitialPassword);
        defaultAccounts
            .stream()
            .filter(user -> defaultAdmin.filter(user::equals).isEmpty())
            .forEach(this::disable);
    }

    /**
     * Gli account di {@code data/user.csv}, anche rinominati o disattivati, che hanno ancora una password nota.
     *
     * @return gli utenti, bloccati fino a fine transazione e in ordine di id; vuoto se le password sono tutte cambiate
     */
    private List<User> lockDefaultAccounts() {
        return Stream.concat(
            DEFAULT_IDS.stream().map(userAccessRepository::lockUser),
            DEFAULT_LOGINS.stream().map(userAccessRepository::lockUserByLogin)
        )
            .flatMap(Optional::stream)
            .distinct()
            .filter(user -> DEFAULT_LOGINS.stream().anyMatch(password -> passwordEncoder.matches(password, user.getPassword())))
            .sorted(Comparator.comparing(User::getId))
            .toList();
    }

    /**
     * Gli amministratori attivi con {@link #RESET_MARKER} al posto dell'hash (recupero, docs/deploy.md §1.5).
     *
     * @return gli utenti, bloccati fino a fine transazione; vuoto se nessuno aspetta una nuova password
     */
    private List<User> lockAdminsWaitingForPassword() {
        return userAccessRepository
            .findActiveUserIdsByAuthorityAndPassword(AuthoritiesConstants.ADMIN, RESET_MARKER)
            .stream()
            .map(userAccessRepository::lockUser)
            .flatMap(Optional::stream)
            .toList();
    }

    /**
     * Se la configurazione ha una password iniziale, anche non valida.
     *
     * @return falso se manca, è vuota o ha solo spazi
     */
    private boolean hasInitialPassword() {
        return StringUtils.hasText(applicationProperties.getSecurity().getInitialAdminPassword());
    }

    /**
     * Dà all'utente la password iniziale della configurazione. Il valore si controlla solo qui: un valore non
     * valido rimasto nella configurazione non deve fermare un'app che non ne ha più bisogno.
     *
     * @param user amministratore attivo, bloccato
     * @throws IllegalStateException se la password è troppo corta, troppo lunga o ha caratteri di controllo; il messaggio non la contiene
     */
    private void setInitialPassword(User user) {
        String password = applicationProperties.getSecurity().getInitialAdminPassword();
        if (
            password.length() < PASSWORD_MIN_LENGTH ||
            password.getBytes(StandardCharsets.UTF_8).length > PASSWORD_MAX_BYTES ||
            // Un fine riga rimasto dal file del segreto: nel form non si può scrivere, l'admin resterebbe fuori.
            password.chars().anyMatch(Character::isISOControl)
        ) {
            throw new IllegalStateException(
                "INITIAL_ADMIN_PASSWORD must have at least 12 characters, at most 72 bytes and no control characters such as line endings"
            );
        }
        changePassword(user, password);
        LOG.info("Administrator with user id {}: password set from INITIAL_ADMIN_PASSWORD", user.getId());
    }

    /**
     * Disattiva l'account e gli dà una password casuale, che nessuno conosce: riattivarlo non riapre quella nota.
     *
     * @param user account con una password nota, bloccato; può essere già disattivato
     */
    private void disable(User user) {
        changePassword(user, RandomUtil.generatePassword());
        user.setActivated(false);
        LOG.warn("User id {} had a default password: deactivated", user.getId());
    }

    /**
     * Cambia la password e annulla una richiesta di reset in corso, che permetterebbe di sceglierne un'altra.
     *
     * @param user utente bloccato: la modifica si salva con la transazione
     * @param password nuova password in chiaro, al massimo 72 byte
     */
    private void changePassword(User user, String password) {
        user.setPassword(passwordEncoder.encode(password));
        user.setResetKey(null);
        user.setResetDate(null);
        userAccessService.evictAfterTransaction(user.getId());
    }
}
