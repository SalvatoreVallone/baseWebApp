package com.basewebapp.service;

import com.basewebapp.config.Constants;
import com.basewebapp.domain.Authority;
import com.basewebapp.domain.User;
import com.basewebapp.repository.AuthorityRepository;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.repository.UserRepository;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.SecurityUtils;
import com.basewebapp.security.access.UserAccessService;
import com.basewebapp.service.dto.AdminUserDTO;
import com.basewebapp.service.dto.UserDTO;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.CacheManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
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

    private final CacheManager cacheManager;

    private final UserAccessRepository userAccessRepository;

    private final UserAccessService userAccessService;

    public UserService(
        UserRepository userRepository,
        PasswordEncoder passwordEncoder,
        AuthorityRepository authorityRepository,
        CacheManager cacheManager,
        UserAccessRepository userAccessRepository,
        UserAccessService userAccessService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authorityRepository = authorityRepository;
        this.cacheManager = cacheManager;
        this.userAccessRepository = userAccessRepository;
        this.userAccessService = userAccessService;
    }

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

    public Optional<User> requestPasswordReset(String mail) {
        return userRepository
            .findOneByEmailIgnoreCase(mail)
            .filter(User::isActivated)
            .map(user -> {
                user.setResetKey(RandomUtil.generateResetKey());
                user.setResetDate(Instant.now());
                this.clearUserCaches(user);
                return user;
            });
    }

    public User registerUser(AdminUserDTO userDTO, String password) {
        // B9: con lock, altrimenti cancellerebbe un account attivato nel frattempo.
        userAccessRepository.lockUserByLogin(userDTO.getLogin().toLowerCase()).ifPresent(existingUser -> {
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
        newUser.setLogin(userDTO.getLogin().toLowerCase());
        // new user gets initially a generated password
        newUser.setPassword(encryptedPassword);
        newUser.setFirstName(userDTO.getFirstName());
        newUser.setLastName(userDTO.getLastName());
        if (userDTO.getEmail() != null) {
            newUser.setEmail(userDTO.getEmail().toLowerCase());
        }
        newUser.setImageUrl(userDTO.getImageUrl());
        newUser.setLangKey(userDTO.getLangKey());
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
     * Libera login ed email di una registrazione mai confermata. Un account disattivato dall'admin non ha
     * la chiave di attivazione e resta: altrimenti chiunque potrebbe cancellarlo registrandosi al suo
     * posto (B9, docs/sicurezza.md §4.2).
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

    public User createUser(AdminUserDTO userDTO) {
        User user = new User();
        user.setLogin(userDTO.getLogin().toLowerCase());
        user.setFirstName(userDTO.getFirstName());
        user.setLastName(userDTO.getLastName());
        if (userDTO.getEmail() != null) {
            user.setEmail(userDTO.getEmail().toLowerCase());
        }
        user.setImageUrl(userDTO.getImageUrl());
        if (userDTO.getLangKey() == null) {
            user.setLangKey(Constants.DEFAULT_LANGUAGE); // default language
        } else {
            user.setLangKey(userDTO.getLangKey());
        }
        String encryptedPassword = passwordEncoder.encode(RandomUtil.generatePassword());
        user.setPassword(encryptedPassword);
        user.setResetKey(RandomUtil.generateResetKey());
        user.setResetDate(Instant.now());
        user.setActivated(true);
        if (userDTO.getAuthorities() != null) {
            Set<Authority> authorities = userDTO
                .getAuthorities()
                .stream()
                .map(authorityRepository::findById)
                .filter(Optional::isPresent)
                .map(Optional::get)
                .collect(Collectors.toSet());
            user.setAuthorities(authorities);
        }
        userRepository.save(user);
        this.clearUserCaches(user);
        LOG.debug("Created Information for User: {}", user);
        return user;
    }

    /**
     * Update all information for a specific user, and return the modified user.
     *
     * @param userDTO user to update.
     * @return updated user.
     * @throws LastAdminException if the update would leave no active administrator.
     */
    public Optional<AdminUserDTO> updateUser(AdminUserDTO userDTO) {
        if (!userDTO.isActivated() || !userDTO.getAuthorities().contains(AuthoritiesConstants.ADMIN)) {
            // Prima di leggere l'utente: chi aspetta il lock deve vedere le modifiche di chi lo aveva.
            checkNotLastAdmin(userDTO.getId());
        }
        // B9: stato e ruoli attuali, bloccati fino al commit: su una lettura vecchia Hibernate non scriverebbe
        // una modifica che gli sembra già fatta (disattivazione o ruolo tolto).
        return userAccessRepository
            .lockUser(userDTO.getId())
            .flatMap(user -> userAccessRepository.findWithAuthorities(user.getId()))
            .map(user -> {
                this.clearUserCaches(user);
                user.setLogin(userDTO.getLogin().toLowerCase());
                user.setFirstName(userDTO.getFirstName());
                user.setLastName(userDTO.getLastName());
                if (userDTO.getEmail() != null) {
                    user.setEmail(userDTO.getEmail().toLowerCase());
                }
                user.setImageUrl(userDTO.getImageUrl());
                if (user.isActivated() || userDTO.isActivated()) {
                    // B9: l'attivazione è avvenuta: il link della registrazione non deve riattivare l'account.
                    user.setActivationKey(null);
                }
                user.setActivated(userDTO.isActivated());
                user.setLangKey(userDTO.getLangKey());
                Set<Authority> managedAuthorities = user.getAuthorities();
                managedAuthorities.clear();
                userDTO
                    .getAuthorities()
                    .stream()
                    .map(authorityRepository::findById)
                    .filter(Optional::isPresent)
                    .map(Optional::get)
                    .forEach(managedAuthorities::add);
                userRepository.save(user);
                this.clearUserCaches(user);
                LOG.debug("Changed Information for User: {}", user);
                return user;
            })
            .map(AdminUserDTO::new);
    }

    public void deleteUser(String login) {
        userRepository
            .findOneByLogin(login)
            .map(User::getId)
            .ifPresent(id -> {
                checkNotLastAdmin(id);
                // B9: con lock, altrimenti un cambio di ruoli concorrente fa fallire la cancellazione.
                userAccessRepository.lockUser(id).ifPresent(user -> {
                    userRepository.delete(user);
                    this.clearUserCaches(user);
                    LOG.debug("Deleted User: {}", user);
                });
            });
    }

    /**
     * Update basic information (first name, last name, email, language) for the current user.
     *
     * @param firstName first name of user.
     * @param lastName  last name of user.
     * @param email     email of user.
     * @param langKey   language key.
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
                    user.setEmail(email.toLowerCase());
                }
                user.setLangKey(langKey);
                user.setImageUrl(imageUrl);
                userRepository.save(user);
                this.clearUserCaches(user);
                LOG.debug("Changed Information for User: {}", user);
            });
    }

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

    @Transactional(readOnly = true)
    public Page<AdminUserDTO> getAllManagedUsers(Pageable pageable) {
        return userRepository.findAll(pageable).map(AdminUserDTO::new);
    }

    @Transactional(readOnly = true)
    public Page<UserDTO> getAllPublicUsers(Pageable pageable) {
        return userRepository.findAllByIdNotNullAndActivatedIsTrue(pageable).map(UserDTO::new);
    }

    @Transactional(readOnly = true)
    public Optional<User> getUserWithAuthoritiesByLogin(String login) {
        return userRepository.findOneWithAuthoritiesByLogin(login);
    }

    @Transactional(readOnly = true)
    public Optional<User> getUserWithAuthorities() {
        return SecurityUtils.getCurrentUserLogin().flatMap(userRepository::findOneWithAuthoritiesByLogin);
    }

    /**
     * Not activated users should be automatically deleted after 3 days.
     * <p>
     * This is scheduled to get fired every day, at 01:00 (am).
     */
    @Scheduled(cron = "0 0 1 * * ?")
    public void removeNotActivatedUsers() {
        userRepository
            .findAllByActivatedIsFalseAndActivationKeyIsNotNullAndCreatedDateBefore(Instant.now().minus(3, ChronoUnit.DAYS))
            .forEach(user -> {
                LOG.debug("Deleting not activated user {}", user.getLogin());
                userRepository.delete(user);
                this.clearUserCaches(user);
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
     * B9: rifiuta una modifica che toglierebbe l'ultimo amministratore attivo. Il lock sulla riga di
     * {@code ROLE_ADMIN} mette in fila le modifiche simultanee fino al commit: senza, due admin che si
     * declassano a vicenda passerebbero entrambi il controllo. Vedi docs/sicurezza.md §4.2.
     */
    private void checkNotLastAdmin(Long userId) {
        userAccessRepository.lockAuthority(AuthoritiesConstants.ADMIN);
        List<Long> activeAdminIds = userAccessRepository.findActiveUserIdsByAuthority(AuthoritiesConstants.ADMIN);
        if (activeAdminIds.size() == 1 && activeAdminIds.getFirst().equals(userId)) {
            throw new LastAdminException();
        }
    }

    private void clearUserCaches(User user) {
        // B9: stato e ruoli usati per autorizzare le richieste, svuotati solo a fine transazione.
        userAccessService.evictAfterTransaction(user.getId());
        String login = user.getLogin();
        String email = user.getEmail();
        evictUser(login, email);
        // B9: di nuovo a fine transazione, perché una richiesta concorrente può rimetterci lo stato vecchio.
        TransactionSynchronizationManager.registerSynchronization(
            new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    evictUser(login, email);
                }
            }
        );
    }

    private void evictUser(String login, String email) {
        Objects.requireNonNull(cacheManager.getCache(UserRepository.USERS_BY_LOGIN_CACHE)).evictIfPresent(login);
        if (email != null) {
            Objects.requireNonNull(cacheManager.getCache(UserRepository.USERS_BY_EMAIL_CACHE)).evictIfPresent(email);
        }
    }
}
