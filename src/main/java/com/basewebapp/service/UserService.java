package com.basewebapp.service;

import com.basewebapp.config.ApplicationProperties;
import com.basewebapp.domain.Authority;
import com.basewebapp.domain.User;
import com.basewebapp.repository.AppRoleRepository;
import com.basewebapp.repository.AuthorityRepository;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.repository.UserRepository;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.SecurityUtils;
import com.basewebapp.security.access.AccessAudit;
import com.basewebapp.security.access.UserAccessService;
import com.basewebapp.service.dto.AccountDTO;
import com.basewebapp.service.dto.AdminUserDTO;
import com.basewebapp.service.dto.UserDTO;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.jhipster.security.RandomUtil;

/**
 * Service class for managing users.
 */
@Service
@Transactional
public class UserService {

    private static final Logger LOG = LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;

    private final PasswordEncoder passwordEncoder;

    private final AuthorityRepository authorityRepository;

    private final UserAccessRepository userAccessRepository;

    private final UserAccessService userAccessService;

    private final AppRoleRepository appRoleRepository;

    private final AccessAudit accessAudit;

    private final SupportedLanguages supportedLanguages;

    private final ApplicationProperties applicationProperties;

    public UserService(
        UserRepository userRepository,
        PasswordEncoder passwordEncoder,
        AuthorityRepository authorityRepository,
        UserAccessRepository userAccessRepository,
        UserAccessService userAccessService,
        AppRoleRepository appRoleRepository,
        AccessAudit accessAudit,
        SupportedLanguages supportedLanguages,
        ApplicationProperties applicationProperties
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authorityRepository = authorityRepository;
        this.userAccessRepository = userAccessRepository;
        this.userAccessService = userAccessService;
        this.appRoleRepository = appRoleRepository;
        this.accessAudit = accessAudit;
        this.supportedLanguages = supportedLanguages;
        this.applicationProperties = applicationProperties;
    }

    /**
     * Activates the account of a registration. The key works only once.
     *
     * @param key the activation key received by email.
     * @return the activated user, empty if nobody has the key.
     */
    public Optional<User> activateRegistration(String key) {
        // La activation key non va nei log: chi li legge potrebbe attivare l'account al posto
        // dell'utente. Vedi docs/sicurezza.md §5.2 (triage CodeQL, step B3b).
        LOG.debug("Activating user from the submitted activation key");
        // B9: con lock, altrimenti un doppio clic sul link potrebbe riattivare un account disattivato nel frattempo.
        return userAccessRepository.lockUserByActivationKey(key).map(user -> {
            // activate given user for the registration key.
            user.setActivated(true);
            user.setActivationKey(null);
            this.clearUserCaches(user);
            LOG.debug("Activated user: {}", user);
            return user;
        });
    }

    /**
     * Sets the new password chosen with the reset link. The key works only once and for 24 hours.
     *
     * @param newPassword the new password in clear text, already checked by the caller.
     * @param key the reset key received by email, not null.
     * @return the user, empty if nobody has the key or it has expired.
     */
    public Optional<User> completePasswordReset(String newPassword, String key) {
        // La reset key non va nei log: chi li legge potrebbe reimpostare la password
        // dell'utente. Vedi docs/sicurezza.md §5.2 (triage CodeQL, step B3b).
        LOG.debug("Completing password reset from the submitted reset key");
        return userRepository
            .findOneByResetKey(key)
            .filter(user -> user.getResetDate().isAfter(Instant.now().minus(1, ChronoUnit.DAYS)))
            .map(user -> {
                user.setPassword(passwordEncoder.encode(newPassword));
                user.setResetKey(null);
                user.setResetDate(null);
                this.clearUserCaches(user);
                return user;
            });
    }

    /**
     * Creates a new reset key, which replaces the previous one. Sending it by email is up to the caller. If a key was created a
     * short time ago (see {@code application.security.password-reset-interval}) nothing changes: the link already sent stays
     * valid.
     *
     * @param mail the email of the user, not null; upper and lower case make no difference.
     * @return the user with the new key, empty if there is no activated user with this email or it is too early for another one.
     */
    public Optional<User> requestPasswordReset(String mail) {
        // B11: con lock, altrimenti due richieste insieme manderebbero due email e varrebbe solo l'ultimo link.
        return userAccessRepository
            .lockUserByEmail(mail)
            .filter(User::isActivated)
            .filter(user -> !hasRecentResetKey(user))
            .map(user -> {
                user.setResetKey(RandomUtil.generateResetKey());
                user.setResetDate(Instant.now());
                this.clearUserCaches(user);
                return user;
            });
    }

    /**
     * Tells if the last reset key, not used yet, is more recent than the minimum interval between two emails. A date in the
     * future, left by a clock that was ahead, is ignored: otherwise the user would wait until then.
     *
     * @param user the user who asks for the reset, locked by the caller.
     * @return true if another email must not be sent yet.
     */
    private boolean hasRecentResetKey(User user) {
        Duration interval = applicationProperties.getSecurity().getPasswordResetInterval();
        Instant now = Instant.now();
        Instant resetDate = user.getResetDate();
        return user.getResetKey() != null && resetDate != null && !resetDate.isAfter(now) && resetDate.plus(interval).isAfter(now);
    }

    /**
     * Registers a user, not activated and with only {@code ROLE_USER}: any authorities and state in the DTO are ignored. A
     * previous registration never confirmed, with the same login or email, is deleted. Sending the activation email is up to
     * the caller.
     *
     * @param userDTO the data of the user, with the login; without a language of the application the default one is used.
     * @param password the password in clear text, already checked by the caller.
     * @return the saved user, with its activation key.
     * @throws UsernameAlreadyUsedException if the login belongs to an activated or deactivated account.
     * @throws EmailAlreadyUsedException if the email belongs to an activated or deactivated account.
     */
    public User registerUser(AdminUserDTO userDTO, String password) {
        // B9: con lock, altrimenti cancellerebbe un account attivato nel frattempo.
        userAccessRepository.lockUserByLogin(userDTO.getLogin().toLowerCase(Locale.ENGLISH)).ifPresent(existingUser -> {
            boolean removed = removeNonActivatedUser(existingUser);
            if (!removed) {
                throw new UsernameAlreadyUsedException();
            }
        });
        Optional.ofNullable(userDTO.getEmail())
            .flatMap(userAccessRepository::lockUserByEmail)
            .ifPresent(existingUser -> {
                boolean removed = removeNonActivatedUser(existingUser);
                if (!removed) {
                    throw new EmailAlreadyUsedException();
                }
            });
        User newUser = new User();
        String encryptedPassword = passwordEncoder.encode(password);
        newUser.setLogin(userDTO.getLogin().toLowerCase(Locale.ENGLISH));
        // new user gets initially a generated password
        newUser.setPassword(encryptedPassword);
        newUser.setFirstName(userDTO.getFirstName());
        newUser.setLastName(userDTO.getLastName());
        if (userDTO.getEmail() != null) {
            newUser.setEmail(userDTO.getEmail().toLowerCase(Locale.ENGLISH));
        }
        newUser.setImageUrl(userDTO.getImageUrl());
        newUser.setLangKey(supportedLanguages.resolve(userDTO.getLangKey()));
        // new user is not active
        newUser.setActivated(false);
        // new user gets registration key
        newUser.setActivationKey(RandomUtil.generateActivationKey());
        Set<Authority> authorities = new HashSet<>();
        authorityRepository.findById(AuthoritiesConstants.USER).ifPresent(authorities::add);
        newUser.setAuthorities(authorities);
        userRepository.save(newUser);
        this.clearUserCaches(newUser);
        LOG.debug("Created Information for User: {}", newUser);
        return newUser;
    }

    /**
     * Creates the user of the first sign-in with an external provider (B13): already activated, because the provider verified
     * the email, with only {@code ROLE_USER} and a random password that nobody knows. A registration never confirmed with the
     * same email is deleted.
     *
     * @param login the login, in lower case and accepted by the application.
     * @param email the email verified by the provider, in lower case.
     * @param firstName the first name, null if unknown.
     * @param lastName the last name, null if unknown.
     * @param langKey the language, null if unknown; without a language of the application the default one is used.
     * @return the saved user, empty if the email belongs to an activated or deactivated account.
     * @throws DataIntegrityViolationException if another request has just taken the login or the email.
     */
    public Optional<User> createExternalUser(String login, String email, String firstName, String lastName, String langKey) {
        boolean emailInUse = userAccessRepository
            .lockUserByEmail(email)
            .filter(existingUser -> !removeNonActivatedUser(existingUser))
            .isPresent();
        if (emailInUse) {
            return Optional.empty();
        }
        User newUser = new User();
        newUser.setLogin(login);
        newUser.setPassword(passwordEncoder.encode(RandomUtil.generatePassword()));
        newUser.setFirstName(firstName);
        newUser.setLastName(lastName);
        newUser.setEmail(email);
        newUser.setLangKey(supportedLanguages.resolve(langKey));
        newUser.setActivated(true);
        Set<Authority> authorities = new HashSet<>();
        authorityRepository.findById(AuthoritiesConstants.USER).ifPresent(authorities::add);
        newUser.setAuthorities(authorities);
        userRepository.saveAndFlush(newUser);
        this.clearUserCaches(newUser);
        LOG.debug("Created Information for User: {}", newUser);
        return Optional.of(newUser);
    }

    /**
     * Libera login ed email di una registrazione mai confermata. Un account disattivato dall'admin non ha
     * la chiave di attivazione e resta: altrimenti chiunque potrebbe cancellarlo registrandosi al suo
     * posto (B9, docs/sicurezza.md §4.2).
     *
     * @param existingUser l'utente che ha già il login o l'email, bloccato dal chiamante
     * @return vero se è stato cancellato, falso se l'account resta e la registrazione va rifiutata
     */
    private boolean removeNonActivatedUser(User existingUser) {
        if (existingUser.isActivated() || existingUser.getActivationKey() == null) {
            return false;
        }
        userRepository.delete(existingUser);
        userRepository.flush();
        this.clearUserCaches(existingUser);
        return true;
    }

    /**
     * Creates a user on behalf of an administrator or of someone who manages users (B9c): already activated, with a random
     * password and a reset key to choose the real one. Sending the email with the link is up to the caller, who also checks
     * that login and email are free and that the authorities can be given.
     *
     * @param userDTO the data of the user; without a language of the application the default one is used.
     * @return the saved user, with its reset key.
     * @throws RoleException if one of the authorities does not exist.
     */
    public User createUser(AdminUserDTO userDTO) {
        User user = new User();
        user.setLogin(userDTO.getLogin().toLowerCase(Locale.ENGLISH));
        user.setFirstName(userDTO.getFirstName());
        user.setLastName(userDTO.getLastName());
        if (userDTO.getEmail() != null) {
            user.setEmail(userDTO.getEmail().toLowerCase(Locale.ENGLISH));
        }
        user.setImageUrl(userDTO.getImageUrl());
        user.setLangKey(supportedLanguages.resolve(userDTO.getLangKey()));
        String encryptedPassword = passwordEncoder.encode(RandomUtil.generatePassword());
        user.setPassword(encryptedPassword);
        user.setResetKey(RandomUtil.generateResetKey());
        user.setResetDate(Instant.now());
        user.setActivated(true);
        if (userDTO.getAuthorities() != null) {
            // B9b: con lock, altrimenti un ruolo eliminato nel frattempo farebbe fallire il salvataggio.
            lockRoles();
            user.setAuthorities(findAuthorities(userDTO.getAuthorities()));
        }
        userRepository.save(user);
        this.clearUserCaches(user);
        accessAudit.userRolesChanged(user.getLogin(), Set.of(), authorityNames(user));
        LOG.debug("Created Information for User: {}", user);
        return user;
    }

    /**
     * Update all information for a specific user, and return the modified user. A null email, language or set of authorities
     * leaves the current one.
     *
     * @param userDTO user to update, found by id.
     * @return updated user, empty if the id does not exist.
     * @throws RoleException if one of the authorities does not exist.
     * @throws LastAdminException if the update would leave no active administrator.
     */
    public Optional<AdminUserDTO> updateUser(AdminUserDTO userDTO) {
        if (!userDTO.isActivated() || userDTO.getAuthorities() != null) {
            // Prima di leggere utente e ruoli: chi aspetta il lock deve vedere le modifiche di chi lo aveva.
            lockRoles();
        }
        Set<Authority> authorities = userDTO.getAuthorities() == null ? null : findAuthorities(userDTO.getAuthorities());
        if (!userDTO.isActivated() || (authorities != null && !containsAdministrator(authorities))) {
            checkNotLastAdmin(userDTO.getId());
        }
        // B9: stato e ruoli attuali, bloccati fino al commit: su una lettura vecchia Hibernate non scriverebbe
        // una modifica che gli sembra già fatta (disattivazione o ruolo tolto).
        return userAccessRepository
            .lockUser(userDTO.getId())
            .flatMap(user -> userAccessRepository.findWithAuthorities(user.getId()))
            .map(user -> {
                this.clearUserCaches(user);
                user.setLogin(userDTO.getLogin().toLowerCase(Locale.ENGLISH));
                user.setFirstName(userDTO.getFirstName());
                user.setLastName(userDTO.getLastName());
                if (userDTO.getEmail() != null) {
                    user.setEmail(userDTO.getEmail().toLowerCase(Locale.ENGLISH));
                }
                user.setImageUrl(userDTO.getImageUrl());
                if (user.isActivated() || userDTO.isActivated()) {
                    // B9: l'attivazione è avvenuta: il link della registrazione non deve riattivare l'account.
                    user.setActivationKey(null);
                }
                user.setActivated(userDTO.isActivated());
                if (userDTO.getLangKey() != null) {
                    user.setLangKey(supportedLanguages.resolve(userDTO.getLangKey()));
                }
                if (authorities != null) {
                    replaceAuthorities(user, authorities);
                }
                userRepository.save(user);
                this.clearUserCaches(user);
                LOG.debug("Changed Information for User: {}", user);
                return user;
            })
            .map(AdminUserDTO::new);
    }

    /**
     * Replaces the roles of a user and changes nothing else (B9c). Who may assign them is up to the caller.
     *
     * @param userId the id of the user.
     * @param roles the codes of all the new roles.
     * @return the user with the new roles, empty if the id does not exist.
     * @throws RoleException if one of the roles does not exist.
     * @throws LastAdminException if the change would leave no active administrator.
     */
    public Optional<User> replaceRoles(Long userId, Set<String> roles) {
        lockRoles();
        Set<Authority> authorities = findAuthorities(roles);
        if (!containsAdministrator(authorities)) {
            checkNotLastAdmin(userId);
        }
        return userAccessRepository
            .lockUser(userId)
            .flatMap(user -> userAccessRepository.findWithAuthorities(user.getId()))
            .map(user -> {
                replaceAuthorities(user, authorities);
                this.clearUserCaches(user);
                return user;
            });
    }

    /**
     * Deactivates a user and changes nothing else (B9c). The link of its registration, if it was never confirmed, no longer
     * works.
     *
     * @param userId the id of the user.
     * @return true if the user exists, even if it was already deactivated.
     * @throws LastAdminException if the user is the only active administrator.
     */
    public boolean deactivateUser(Long userId) {
        lockRoles();
        checkNotLastAdmin(userId);
        Optional<User> found = userAccessRepository.lockUser(userId);
        found.ifPresent(user -> {
            if (user.isActivated()) {
                accessAudit.userDeactivated(user.getLogin());
            }
            user.setActivated(false);
            user.setActivationKey(null);
            this.clearUserCaches(user);
        });
        return found.isPresent();
    }

    /**
     * Deletes a user; if the login does not exist it does nothing.
     *
     * @param login the login of the user, in lower case as it is saved.
     * @throws LastAdminException if the user is the only active administrator.
     */
    public void deleteUser(String login) {
        userRepository
            .findOneByLogin(login)
            .map(User::getId)
            .ifPresent(id -> {
                lockRoles();
                checkNotLastAdmin(id);
                // B9: con lock, altrimenti un cambio di ruoli concorrente fa fallire la cancellazione.
                userAccessRepository.lockUser(id).ifPresent(user -> {
                    accessAudit.userRolesChanged(user.getLogin(), authorityNames(user), Set.of());
                    userRepository.delete(user);
                    this.clearUserCaches(user);
                    LOG.debug("Deleted User: {}", user);
                });
            });
    }

    /**
     * Update basic information (first name, last name, email, language) for the current user. It does nothing if the user is
     * not authenticated or no longer exists.
     *
     * @param firstName first name of user.
     * @param lastName  last name of user.
     * @param email     email of user, null to keep the current one.
     * @param langKey   language key, null to keep the current one.
     * @param imageUrl  image URL of user.
     */
    public void updateUser(String firstName, String lastName, String email, String langKey, String imageUrl) {
        SecurityUtils.getCurrentUserLogin()
            .flatMap(userRepository::findOneByLogin)
            .ifPresent(user -> {
                this.clearUserCaches(user);
                user.setFirstName(firstName);
                user.setLastName(lastName);
                if (email != null) {
                    user.setEmail(email.toLowerCase(Locale.ENGLISH));
                }
                if (langKey != null) {
                    user.setLangKey(supportedLanguages.resolve(langKey));
                }
                user.setImageUrl(imageUrl);
                userRepository.save(user);
                this.clearUserCaches(user);
                LOG.debug("Changed Information for User: {}", user);
            });
    }

    /**
     * Changes the password of the current user. It does nothing if the user is not authenticated or no longer exists. The
     * tokens already issued stay valid.
     *
     * @param currentClearTextPassword the current password in clear text.
     * @param newPassword the new password in clear text, already checked by the caller.
     * @throws InvalidPasswordException if the current password is wrong.
     */
    @Transactional
    public void changePassword(String currentClearTextPassword, String newPassword) {
        SecurityUtils.getCurrentUserLogin()
            .flatMap(userRepository::findOneByLogin)
            .ifPresent(user -> {
                String currentEncryptedPassword = user.getPassword();
                if (!passwordEncoder.matches(currentClearTextPassword, currentEncryptedPassword)) {
                    throw new InvalidPasswordException();
                }
                String encryptedPassword = passwordEncoder.encode(newPassword);
                user.setPassword(encryptedPassword);
                this.clearUserCaches(user);
                LOG.debug("Changed password for User: {}", user);
            });
    }

    /**
     * Gets the users with all their data, deactivated ones included.
     *
     * @param pageable the page and sort to apply; the caller checks the sort properties.
     * @return the requested page.
     */
    @Transactional(readOnly = true)
    public Page<AdminUserDTO> getAllManagedUsers(Pageable pageable) {
        return userRepository.findAll(pageable).map(AdminUserDTO::new);
    }

    /**
     * Gets the activated users, with only id and login.
     *
     * @param pageable the page and sort to apply; the caller checks the sort properties.
     * @return the requested page.
     */
    @Transactional(readOnly = true)
    public Page<UserDTO> getAllPublicUsers(Pageable pageable) {
        return userRepository.findAllByIdNotNullAndActivatedIsTrue(pageable).map(UserDTO::new);
    }

    /**
     * Gets a user with its authorities, always from the database.
     *
     * @param login the login, in lower case as it is saved.
     * @return the user, empty if it does not exist.
     */
    @Transactional(readOnly = true)
    public Optional<User> getUserWithAuthoritiesByLogin(String login) {
        return userRepository.findOneWithAuthoritiesByLogin(login);
    }

    /**
     * Gets the current user with its authorities, always from the database.
     *
     * @return the user, empty if it is not authenticated or no longer exists.
     */
    @Transactional(readOnly = true)
    public Optional<User> getUserWithAuthorities() {
        return SecurityUtils.getCurrentUserLogin().flatMap(userRepository::findOneWithAuthoritiesByLogin);
    }

    /**
     * Gets the current user with its effective roles and permissions, always from the database (B9b).
     *
     * @return the user, empty if it is not authenticated or no longer exists.
     */
    @Transactional(readOnly = true)
    public Optional<AccountDTO> getAccount() {
        return getUserWithAuthorities().flatMap(user -> userAccessService.read(user.getId()).map(access -> new AccountDTO(user, access)));
    }

    /**
     * Not activated users should be automatically deleted after 3 days. Users deactivated by an administrator, who have no
     * activation key, are kept, and so are those who activate their account during the deletion.
     * <p>
     * This is scheduled to get fired every day, at 01:00 (am).
     */
    @Scheduled(cron = "0 0 1 * * ?")
    public void removeNotActivatedUsers() {
        userRepository
            .findAllByActivatedIsFalseAndActivationKeyIsNotNullAndCreatedDateBefore(Instant.now().minus(3, ChronoUnit.DAYS))
            .forEach(user -> {
                // B11: con lock e di nuovo per chiave, altrimenti cancellerebbe un account attivato nel frattempo.
                userAccessRepository.lockUserByActivationKey(user.getActivationKey()).ifPresent(pending -> {
                    LOG.debug("Deleting not activated user {}", pending.getLogin());
                    userRepository.delete(pending);
                    this.clearUserCaches(pending);
                });
            });
    }

    /**
     * Gets a list of all the authorities.
     * @return a list of all the authorities.
     */
    @Transactional(readOnly = true)
    public List<String> getAuthorities() {
        return authorityRepository.findAll().stream().map(Authority::getName).toList();
    }

    /**
     * B9: mette in fila fino al commit le modifiche simultanee di ruoli e amministratori, con il lock sulla riga di
     * {@code ROLE_ADMIN}. Senza, due admin che si declassano a vicenda passerebbero entrambi il controllo dell'ultimo
     * amministratore, e un ruolo appena spostato conterebbe ancora come prima. Vedi docs/sicurezza.md §4.2.
     */
    private void lockRoles() {
        userAccessRepository.lockAuthority(AuthoritiesConstants.ADMIN);
    }

    /**
     * B9: rifiuta una modifica che toglierebbe l'ultimo amministratore attivo, con qualsiasi ruolo in radice (B9b). Il
     * chiamante ha già preso il lock con {@link #lockRoles()}.
     *
     * @param userId id dell'utente da cancellare, disattivare o privare del ruolo
     * @throws LastAdminException se l'utente è l'unico amministratore attivo
     */
    private void checkNotLastAdmin(Long userId) {
        List<Long> activeAdminIds = userAccessRepository.findActiveAdminIds();
        if (activeAdminIds.size() == 1 && activeAdminIds.getFirst().equals(userId)) {
            throw new LastAdminException();
        }
    }

    /**
     * Se fra i ruoli ce n'è uno amministratore (B9b).
     *
     * @param authorities i ruoli da assegnare
     * @return vero con {@code ROLE_ADMIN} o con un altro ruolo in radice
     */
    private boolean containsAdministrator(Set<Authority> authorities) {
        Set<String> administratorCodes = appRoleRepository.findAdministratorCodes();
        return authorities.stream().map(Authority::getName).anyMatch(administratorCodes::contains);
    }

    /**
     * Cerca i ruoli da assegnare a un utente (B9b). Il confronto è in memoria: un testo qualsiasi non arriva al database.
     *
     * @param names codici dei ruoli
     * @return i ruoli, tutti esistenti
     * @throws RoleException se uno non esiste: ignorarlo lascerebbe l'utente con meno ruoli di quelli scelti
     */
    private Set<Authority> findAuthorities(Set<String> names) {
        Set<Authority> found = authorityRepository
            .findAll()
            .stream()
            .filter(authority -> names.contains(authority.getName()))
            .collect(Collectors.toSet());
        if (found.size() < names.size()) {
            throw new RoleException(RoleException.Reason.NOT_ASSIGNABLE, "Some of the roles do not exist");
        }
        return found;
    }

    /**
     * Sostituisce i ruoli di un utente e registra la differenza nel log di audit.
     *
     * @param user l'utente bloccato, con i ruoli attuali letti dal database
     * @param authorities i ruoli nuovi, tutti esistenti
     */
    private void replaceAuthorities(User user, Set<Authority> authorities) {
        Set<String> previousAuthorities = authorityNames(user);
        Set<Authority> managedAuthorities = user.getAuthorities();
        managedAuthorities.clear();
        managedAuthorities.addAll(authorities);
        accessAudit.userRolesChanged(user.getLogin(), previousAuthorities, authorityNames(user));
    }

    /**
     * I codici dei ruoli di un utente, per il log di audit.
     *
     * @param user l'utente, letto in questa transazione
     * @return una copia
     */
    private static Set<String> authorityNames(User user) {
        return user.getAuthorities().stream().map(Authority::getName).collect(Collectors.toSet());
    }

    /**
     * Removes the state and authorities of the user, used to authorize the requests, from their cache when the transaction in
     * progress ends. The other data of the users are not cached, except by Hibernate, which updates its own cache.
     *
     * @param user the user changed, already saved if it is new: the id is needed.
     */
    private void clearUserCaches(User user) {
        userAccessService.evictAfterTransaction(user.getId());
    }
}
