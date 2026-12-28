package com.basewebapp.security.access;

import static com.basewebapp.security.jwt.JwtAuthenticationTestUtils.BEARER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.basewebapp.IntegrationTest;
import com.basewebapp.domain.User;
import com.basewebapp.repository.AuthorityRepository;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.repository.UserAccessRepository.UserAccessRow;
import com.basewebapp.repository.UserRepository;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.service.LastAdminException;
import com.basewebapp.service.UserService;
import com.basewebapp.service.dto.AdminUserDTO;
import com.basewebapp.web.rest.vm.LoginVM;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * Effetto immediato di ruoli e stato dell'account (B9: AC1, AC2, AC4) e protezione dell'ultimo admin
 * (AC3), con token emessi da {@code POST /api/authenticate} e modifiche con commit vero: niente
 * {@code @Transactional} né {@code @WithMockUser}.
 */
@AutoConfigureMockMvc
@IntegrationTest
@TestPropertySource(
    properties = {
        // Le prove di concorrenza tengono aperte più transazioni: il pool dei test ha una sola connessione.
        "spring.datasource.hikari.maximum-pool-size=5",
        // B11: come in application.yml, che nei test non si legge: senza, i dati vecchi non si vedrebbero.
        "spring.jpa.properties.hibernate.cache.use_second_level_cache=true",
    }
)
class UserAccessIT {

    private static final String PREFIX = "b9-";
    private static final String ALICE = PREFIX + "alice";
    private static final String BOB = PREFIX + "bob";
    private static final String PASSWORD = "b9-password";
    private static final String RESET_KEY = "b9-reset-key";
    private static final String ACTIVATION_KEY = "b9-activation-key";
    private static final String ADMIN_ONLY = "/api/admin/users";
    private static final String AUTHENTICATED = "/api/authenticate";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper om;

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuthorityRepository authorityRepository;

    @Autowired
    private UserAccessRepository userAccessRepository;

    @Autowired
    private UserAccessService userAccessService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate transaction;

    private List<Long> initialAdmins;

    @BeforeEach
    void init() {
        transaction = new TransactionTemplate(transactionManager);
        initialAdmins = userAccessRepository.findActiveAdminIds();
    }

    @AfterEach
    void cleanup() {
        // Prima gli admin iniziali: gli utenti di prova potrebbero essere gli ultimi rimasti.
        setActivated(initialAdmins, true);
        userRepository
            .findAll()
            .stream()
            .map(User::getLogin)
            .filter(login -> login.startsWith(PREFIX))
            .forEach(userService::deleteUser);
    }

    // --- AC1, AC2: stesso token prima e dopo la modifica

    @Test
    void removedRoleShouldTakeEffectOnTheNextRequest() throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER);
        String token = login(ALICE);
        call(ADMIN_ONLY, token).andExpect(status().isOk());

        update(alice, dto -> dto.setAuthorities(Set.of(AuthoritiesConstants.USER)));

        call(ADMIN_ONLY, token).andExpect(status().isForbidden());
        call(AUTHENTICATED, token).andExpect(status().isNoContent());
    }

    @Test
    void addedRoleShouldTakeEffectOnTheNextRequest() throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.USER);
        String token = login(ALICE);
        call(ADMIN_ONLY, token).andExpect(status().isForbidden());

        update(alice, dto -> dto.setAuthorities(Set.of(AuthoritiesConstants.USER, AuthoritiesConstants.ADMIN)));

        call(ADMIN_ONLY, token).andExpect(status().isOk());
    }

    @Test
    void deactivatedAccountShouldBeUnauthorizedUntilReactivated() throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.USER);
        String token = login(ALICE);
        call(AUTHENTICATED, token).andExpect(status().isNoContent());

        update(alice, dto -> dto.setActivated(false));
        call(AUTHENTICATED, token)
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        update(alice, dto -> dto.setActivated(true));
        call(AUTHENTICATED, token).andExpect(status().isNoContent());
    }

    @Test
    void activationWithTheKeyShouldTakeEffectOnTheNextRequest() throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.USER);
        String token = login(ALICE);
        setActivated(List.of(alice.getId()), false);
        saveActivationKey(alice, ACTIVATION_KEY, Instant.now());
        call(AUTHENTICATED, token).andExpect(status().isUnauthorized());

        userService.activateRegistration(ACTIVATION_KEY);

        call(AUTHENTICATED, token).andExpect(status().isNoContent());
    }

    @Test
    void deletedAccountShouldBeUnauthorized() throws Exception {
        createUser(ALICE, AuthoritiesConstants.ADMIN);
        String token = login(ALICE);
        call(ADMIN_ONLY, token).andExpect(status().isOk());

        userService.deleteUser(ALICE);

        call(ADMIN_ONLY, token).andExpect(status().isUnauthorized());
    }

    @Test
    void changedLoginShouldInvalidateTheTokenAndFreeTheOldLogin() throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.USER);
        String token = login(ALICE);
        call(AUTHENTICATED, token).andExpect(status().isNoContent());

        update(alice, dto -> {
            dto.setLogin(BOB);
            dto.setEmail(BOB + "@example.com");
        });

        call(AUTHENTICATED, token).andExpect(status().isUnauthorized());
        call(AUTHENTICATED, login(BOB)).andExpect(status().isNoContent());
        // Il login liberato va a un altro account: il token vecchio non gli appartiene.
        createUser(ALICE, AuthoritiesConstants.ADMIN);
        call(AUTHENTICATED, token).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenShouldNotPassToANewAccountWithTheSameLogin() throws Exception {
        createUser(ALICE, AuthoritiesConstants.USER);
        String token = login(ALICE);
        call(AUTHENTICATED, token).andExpect(status().isNoContent());

        userService.deleteUser(ALICE);
        createUser(ALICE, AuthoritiesConstants.ADMIN);

        call(AUTHENTICATED, token).andExpect(status().isUnauthorized());
        call(ADMIN_ONLY, token).andExpect(status().isUnauthorized());
        call(ADMIN_ONLY, login(ALICE)).andExpect(status().isOk());
    }

    @Test
    void staleTokenShouldNotBlockANewLogin() throws Exception {
        createUser(ALICE, AuthoritiesConstants.USER);
        String staleToken = login(ALICE);
        userService.deleteUser(ALICE);
        createUser(ALICE, AuthoritiesConstants.USER);

        // Come il frontend, che allega il token salvato anche alla richiesta di login.
        mvc.perform(
            post(AUTHENTICATED)
                .header(AUTHORIZATION, BEARER + staleToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsBytes(credentials(ALICE)))
        ).andExpect(status().isOk());
    }

    @Test
    void expiredRegistrationShouldBeRemovedAndUnauthorized() throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.USER);
        String token = login(ALICE);
        call(AUTHENTICATED, token).andExpect(status().isNoContent());
        setActivated(List.of(alice.getId()), false);
        saveActivationKey(alice, "b9-expired-key", Instant.now().minus(4, ChronoUnit.DAYS));

        userService.removeNotActivatedUsers();

        assertThat(userRepository.findOneByLogin(ALICE)).isEmpty();
        call(AUTHENTICATED, token).andExpect(status().isUnauthorized());
    }

    /** B11: la pulizia notturna ha già letto l'utente quando questi apre il link. */
    @Test
    void activationShouldWinOverConcurrentCleanup() throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.USER);
        setActivated(List.of(alice.getId()), false);
        saveActivationKey(alice, ACTIVATION_KEY, Instant.now().minus(4, ChronoUnit.DAYS));

        CompletableFuture<Void> cleanup = transaction.execute(status -> {
            assertThat(userService.activateRegistration(ACTIVATION_KEY)).isPresent();
            userRepository.flush();
            return startBlocked(() -> {
                userService.removeNotActivatedUsers();
                return null;
            });
        });
        cleanup.get(10, TimeUnit.SECONDS);

        assertStored(alice, true, AuthoritiesConstants.USER);
    }

    // --- Cache: numero di letture (AC4) e richieste durante la modifica (R3)

    @Test
    void tenRequestsShouldReadTheDatabaseAtMostOnce() throws Exception {
        createUser(ALICE, AuthoritiesConstants.USER);
        String token = login(ALICE);
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            for (int i = 0; i < 10; i++) {
                // GET /api/authenticate non legge altro: ogni istruzione SQL è del controllo degli accessi.
                call(AUTHENTICATED, token).andExpect(status().isNoContent());
            }
            assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }

    @Test
    void requestDuringTheUpdateShouldNotKeepTheOldRoleInCache() throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.ADMIN);
        String token = login(ALICE);

        transaction.executeWithoutResult(status -> {
            update(alice, dto -> dto.setAuthorities(Set.of(AuthoritiesConstants.USER)));
            userRepository.flush();
            // Un altro thread, quindi un'altra transazione: prima del commit vede ancora il ruolo vecchio.
            inAnotherTransaction(() -> assertThat(statusOf(ADMIN_ONLY, token)).isEqualTo(200));
        });

        call(ADMIN_ONLY, token).andExpect(status().isForbidden());
    }

    // --- Scritture concorrenti: una disattivazione non si annulla

    static Stream<Arguments> userWrites() {
        BiConsumer<UserService, User> changePassword = (service, user) -> service.changePassword(PASSWORD, "b9-new-password");
        BiConsumer<UserService, User> updateAccount = (service, user) -> service.updateUser("New", "Name", user.getEmail(), "it", null);
        BiConsumer<UserService, User> completeReset = (service, user) ->
            assertThat(service.completePasswordReset("b9-new-password", RESET_KEY)).isPresent();
        return Stream.of(
            Arguments.of("changePassword", changePassword),
            Arguments.of("updateUser", updateAccount),
            Arguments.of("completePasswordReset", completeReset)
        );
    }

    /**
     * L'utente ha già letto il proprio account quando l'admin lo disattiva e gli toglie un ruolo; poi fa
     * il commit. Se riscrivesse tutte le colonne, tornerebbe attivo.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("userWrites")
    void userWriteShouldNotUndoAConcurrentDeactivation(String name, BiConsumer<UserService, User> write) throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER);
        String token = login(ALICE);
        transaction.executeWithoutResult(status -> {
            User stored = userRepository.findById(alice.getId()).orElseThrow();
            stored.setResetKey(RESET_KEY);
            stored.setResetDate(Instant.now());
        });

        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(ALICE, null));
        try {
            transaction.executeWithoutResult(status -> {
                write.accept(userService, alice);
                inAnotherTransaction(() ->
                    update(alice, dto -> {
                        dto.setActivated(false);
                        dto.setAuthorities(Set.of(AuthoritiesConstants.USER));
                    })
                );
            });
        } finally {
            SecurityContextHolder.clearContext();
        }

        assertStored(alice, false, AuthoritiesConstants.USER);
        call(AUTHENTICATED, token).andExpect(status().isUnauthorized());
    }

    /** Come sopra, ma la richiesta di reset blocca la riga (B11): la disattivazione aspetta e poi vale. */
    @Test
    void resetRequestShouldNotUndoAConcurrentDeactivation() throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER);
        String token = login(ALICE);
        AdminUserDTO deactivated = dto(alice);
        deactivated.setActivated(false);
        deactivated.setAuthorities(Set.of(AuthoritiesConstants.USER));

        CompletableFuture<Optional<AdminUserDTO>> deactivation = transaction.execute(status -> {
            assertThat(userService.requestPasswordReset(alice.getEmail())).isPresent();
            return startBlocked(() -> userService.updateUser(deactivated));
        });

        assertThat(deactivation.get(10, TimeUnit.SECONDS)).isPresent();
        assertStored(alice, false, AuthoritiesConstants.USER);
        call(AUTHENTICATED, token).andExpect(status().isUnauthorized());
    }

    @Test
    void activationShouldWinOverConcurrentRegistration() throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.USER);
        setActivated(List.of(alice.getId()), false);
        saveActivationKey(alice, ACTIVATION_KEY, Instant.now());
        AdminUserDTO again = dto(alice);
        CompletableFuture<User> second = transaction.execute(status -> {
            assertThat(userService.activateRegistration(ACTIVATION_KEY)).isPresent();
            userRepository.flush();
            return startBlocked(() -> userService.registerUser(again, "attacker-password"));
        });
        assertThatThrownBy(() -> second.get(10, TimeUnit.SECONDS)).hasMessageContaining("already used");
        assertStored(alice, true, AuthoritiesConstants.USER);
    }

    @Test
    void registrationLinkShouldNotReactivateADeactivatedAccount() {
        User alice = createUser(ALICE, AuthoritiesConstants.USER);
        setActivated(List.of(alice.getId()), false);
        saveActivationKey(alice, ACTIVATION_KEY, Instant.now());

        // Attivato dall'admin senza usare il link, poi disattivato.
        update(alice, dto -> dto.setActivated(true));
        update(alice, dto -> dto.setActivated(false));

        assertThat(userService.activateRegistration(ACTIVATION_KEY)).isEmpty();
        assertStored(alice, false, AuthoritiesConstants.USER);
    }

    @Test
    void pendingRegistrationEditedByAnAdminShouldStillBeActivable() {
        User alice = createUser(ALICE, AuthoritiesConstants.USER);
        setActivated(List.of(alice.getId()), false);
        saveActivationKey(alice, ACTIVATION_KEY, Instant.now());

        update(alice, dto -> {
            dto.setActivated(false);
            dto.setFirstName("Alice");
        });

        assertThat(userService.activateRegistration(ACTIVATION_KEY)).isPresent();
    }

    /** Secondo clic sul link, o disattivazione dell'admin, mentre la prima attivazione non ha ancora fatto il commit. */
    @Test
    void concurrentActivationShouldNotWinOverLaterChanges() throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.USER);
        setActivated(List.of(alice.getId()), false);
        saveActivationKey(alice, ACTIVATION_KEY, Instant.now());

        CompletableFuture<Optional<User>> secondClick = transaction.execute(status -> {
            assertThat(userService.activateRegistration(ACTIVATION_KEY)).isPresent();
            return startBlocked(() -> userService.activateRegistration(ACTIVATION_KEY));
        });
        assertThat(secondClick.get(10, TimeUnit.SECONDS)).isEmpty();

        setActivated(List.of(alice.getId()), false);
        saveActivationKey(alice, ACTIVATION_KEY, Instant.now());
        CompletableFuture<Optional<AdminUserDTO>> deactivation = transaction.execute(status -> {
            assertThat(userService.activateRegistration(ACTIVATION_KEY)).isPresent();
            AdminUserDTO dto = dto(alice);
            dto.setActivated(false);
            return startBlocked(() -> userService.updateUser(dto));
        });
        assertThat(deactivation.get(10, TimeUnit.SECONDS)).isPresent();
        assertStored(alice, false, AuthoritiesConstants.USER);
    }

    // --- Dati dell'account sempre dal database

    @Test
    void readDuringTheUpdateShouldNotKeepTheOldUser() throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.USER);
        String token = login(ALICE);

        transaction.executeWithoutResult(status -> {
            update(alice, dto -> dto.setFirstName("New"));
            userRepository.flush();
            inAnotherTransaction(() -> assertThat(statusOf("/api/account", token)).isEqualTo(200));
        });

        call("/api/account", token).andExpect(jsonPath("$.firstName").value("New"));
    }

    /** B11: una modifica fatta da un'altra istanza, o a mano nel database, si vede alla richiesta successiva. */
    @Test
    void accountShouldShowAChangeMadeOutsideTheApplication() throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER);
        String token = login(ALICE);
        for (String path : List.of("/api/account", "/api/admin/users/" + ALICE)) {
            call(path, token).andExpect(status().isOk()).andExpect(jsonPath("$.authorities.length()").value(2));
        }

        transaction.executeWithoutResult(status -> {
            jdbcTemplate.update("update jhi_user set first_name = 'Outside' where id = ?", alice.getId());
            jdbcTemplate.update(
                "delete from jhi_user_authority where user_id = ? and authority_name = ?",
                alice.getId(),
                AuthoritiesConstants.USER
            );
        });

        for (String path : List.of("/api/account", "/api/admin/users/" + ALICE)) {
            call(path, token).andExpect(jsonPath("$.firstName").value("Outside")).andExpect(jsonPath("$.authorities.length()").value(1));
        }
    }

    /** Il login non legge le cache: nemmeno quella di Hibernate fa passare password o stato precedenti. */
    @Test
    void staleCacheShouldNotAcceptOldCredentials() throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.USER);
        assertThat(userRepository.findById(alice.getId())).isPresent();
        transaction.executeWithoutResult(status ->
            jdbcTemplate.update(
                "update jhi_user set password_hash = ? where id = ?",
                passwordEncoder.encode("b9-new-password"),
                alice.getId()
            )
        );

        // Scrittura diretta: la cache di secondo livello ha ancora la password vecchia.
        assertThat(passwordEncoder.matches(PASSWORD, userRepository.findById(alice.getId()).orElseThrow().getPassword())).isTrue();
        tryLogin(ALICE, PASSWORD).andExpect(status().isUnauthorized());
        tryLogin(alice.getEmail(), PASSWORD).andExpect(status().isUnauthorized());
        tryLogin(alice.getEmail(), "b9-new-password").andExpect(status().isOk());

        setActivated(List.of(alice.getId()), false);
        tryLogin(ALICE, "b9-new-password").andExpect(status().isUnauthorized());
        // Azzera i tentativi falliti contati dal rate limit, condiviso con gli altri test.
        setActivated(List.of(alice.getId()), true);
        tryLogin(ALICE, "b9-new-password").andExpect(status().isOk());
    }

    // --- AC3: ultimo admin attivo

    @Test
    void lastAdminShouldBeKeptOnEveryRoute() throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER);
        // Un admin disattivato non conta.
        User bob = createUser(BOB, AuthoritiesConstants.ADMIN);
        setActivated(List.of(bob.getId()), false);
        setActivated(initialAdmins, false);
        String token = login(ALICE);

        AdminUserDTO demoted = dto(alice);
        demoted.setAuthorities(Set.of(AuthoritiesConstants.USER));
        expectLastAdminProblem(putUser(demoted, token));

        AdminUserDTO deactivated = dto(alice);
        deactivated.setActivated(false);
        expectLastAdminProblem(putUser(deactivated, token));

        // B11: senza ruoli nel corpo restano quelli attuali, quindi anche il controllo.
        deactivated.setAuthorities(null);
        expectLastAdminProblem(putUser(deactivated, token));

        expectLastAdminProblem(mvc.perform(delete("/api/admin/users/{login}", ALICE).header(AUTHORIZATION, BEARER + token)));

        // B9b: le scritture sulle authority sono chiuse, ROLE_ADMIN non si elimina nemmeno da /api/v1/roles.
        mvc.perform(delete("/api/authorities/{id}", AuthoritiesConstants.ADMIN).header(AUTHORIZATION, BEARER + token)).andExpect(
            status().isMethodNotAllowed()
        );
        mvc.perform(delete("/api/v1/roles/{code}", AuthoritiesConstants.ADMIN).header(AUTHORIZATION, BEARER + token)).andExpect(
            status().isConflict()
        );

        assertThat(activeAdmins()).containsExactly(alice.getId());
        call(ADMIN_ONLY, token).andExpect(status().isOk());
    }

    /** B9c: le due modifiche mirate non passano da {@code updateUser}, quindi il controllo va provato anche lì. */
    @Test
    void lastAdminShouldBeKeptByTheServiceOfManagedUsers() {
        User alice = createUser(ALICE, AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER);
        setActivated(initialAdmins, false);
        Set<String> onlyUser = Set.of(AuthoritiesConstants.USER);

        assertThatThrownBy(() -> userService.deactivateUser(alice.getId())).isInstanceOf(LastAdminException.class);
        assertThatThrownBy(() -> userService.replaceRoles(alice.getId(), onlyUser)).isInstanceOf(LastAdminException.class);

        assertStored(alice, true, AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER);
    }

    @Test
    void lastAdminShouldStillBeEditable() throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.ADMIN);
        setActivated(initialAdmins, false);
        AdminUserDTO renamed = dto(alice);
        renamed.setFirstName("Alice");

        putUser(renamed, login(ALICE)).andExpect(status().isOk());
    }

    @Test
    void otherUsersShouldBeEditableWithASingleAdmin() {
        createUser(ALICE, AuthoritiesConstants.ADMIN);
        User bob = createUser(BOB, AuthoritiesConstants.USER);
        setActivated(initialAdmins, false);

        update(bob, dto -> dto.setActivated(false));
        userService.deleteUser(BOB);

        assertThat(userRepository.findOneByLogin(BOB)).isEmpty();
    }

    static Stream<Arguments> adminRemovals() {
        BiConsumer<UserService, AdminUserDTO> demote = (service, user) -> {
            user.setAuthorities(Set.of(AuthoritiesConstants.USER));
            service.updateUser(user);
        };
        BiConsumer<UserService, AdminUserDTO> deactivate = (service, user) -> {
            user.setActivated(false);
            service.updateUser(user);
        };
        BiConsumer<UserService, AdminUserDTO> delete = (service, user) -> service.deleteUser(user.getLogin());
        return Stream.of(
            Arguments.of("demote/demote", demote, demote),
            Arguments.of("deactivate/demote", deactivate, demote),
            Arguments.of("delete/delete", delete, delete),
            Arguments.of("demote/delete", demote, delete)
        );
    }

    /**
     * Due transazioni sovrapposte che tolgono ciascuna l'altro admin: la seconda parte quando la prima
     * ha già passato il controllo ma non ha fatto il commit. Senza lock passerebbero entrambe.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("adminRemovals")
    void twoAdminsRemovingEachOtherShouldLeaveOne(
        String name,
        BiConsumer<UserService, AdminUserDTO> first,
        BiConsumer<UserService, AdminUserDTO> second
    ) throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.ADMIN);
        User bob = createUser(BOB, AuthoritiesConstants.ADMIN);
        AdminUserDTO aliceDto = dto(alice);
        AdminUserDTO bobDto = dto(bob);
        setActivated(initialAdmins, false);

        CompletableFuture<Void> secondRemoval = transaction.execute(status -> {
            first.accept(userService, bobDto);
            userRepository.flush();
            return startBlocked(() -> {
                second.accept(userService, aliceDto);
                return null;
            });
        });

        assertThatThrownBy(() -> secondRemoval.get(10, TimeUnit.SECONDS)).hasCauseInstanceOf(LastAdminException.class);
        assertThat(activeAdmins()).containsExactly(alice.getId());
    }

    // --- Supporto

    private User createUser(String login, String... authorities) {
        User user = new User();
        user.setLogin(login);
        user.setEmail(login + "@example.com");
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setActivated(true);
        user.setLangKey("en");
        user.setAuthorities(new HashSet<>(authorityRepository.findAllById(Set.of(authorities))));
        return userRepository.saveAndFlush(user);
    }

    private static AdminUserDTO dto(User user) {
        return new AdminUserDTO(user);
    }

    private void update(User user, Consumer<AdminUserDTO> change) {
        AdminUserDTO dto = dto(user);
        change.accept(dto);
        assertThat(userService.updateUser(dto)).isPresent();
    }

    /** Scrittura diretta, per preparare lo stato iniziale senza passare dai controlli di UserService. */
    private void setActivated(List<Long> userIds, boolean activated) {
        List<User> users = userRepository.findAllById(userIds);
        users.forEach(user -> user.setActivated(activated));
        userRepository.saveAllAndFlush(users);
        cleanAccessCache(userIds);
    }

    private void saveActivationKey(User user, String key, Instant createdDate) {
        User stored = userRepository.findById(user.getId()).orElseThrow();
        stored.setActivationKey(key);
        userRepository.saveAndFlush(stored);
        // created_date non è aggiornabile dall'entità.
        transaction.executeWithoutResult(status ->
            jdbcTemplate.update("update jhi_user set created_date = ? where id = ?", Timestamp.from(createdDate), user.getId())
        );
    }

    private void cleanAccessCache(List<Long> userIds) {
        userIds.forEach(userAccessService::evictAfterTransaction);
    }

    private List<Long> activeAdmins() {
        return userAccessRepository.findActiveAdminIds();
    }

    private static LoginVM credentials(String login) {
        LoginVM credentials = new LoginVM();
        credentials.setUsername(login);
        credentials.setPassword(PASSWORD);
        return credentials;
    }

    private String login(String login) throws Exception {
        String body = mvc
            .perform(
                post(AUTHENTICATED)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(om.writeValueAsBytes(credentials(login)))
            )
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
        return JsonPath.read(body, "$.id_token");
    }

    private ResultActions call(String path, String token) throws Exception {
        return mvc.perform(get(path).header(AUTHORIZATION, BEARER + token));
    }

    private int statusOf(String path, String token) {
        try {
            return call(path, token).andReturn().getResponse().getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private ResultActions putUser(AdminUserDTO dto, String token) throws Exception {
        return mvc.perform(
            put("/api/admin/users")
                .header(AUTHORIZATION, BEARER + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsBytes(dto))
        );
    }

    private static void expectLastAdminProblem(ResultActions result) throws Exception {
        result
            .andExpect(status().isConflict())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://www.jhipster.tech/problem/last-admin"))
            .andExpect(jsonPath("$.message").value("error.lastAdmin"));
    }

    /** Avvia l'azione in un altro thread e verifica che resti in attesa del lock della transazione in corso. */
    private static <T> CompletableFuture<T> startBlocked(Supplier<T> action) {
        CountDownLatch started = new CountDownLatch(1);
        CompletableFuture<T> running = CompletableFuture.supplyAsync(() -> {
            started.countDown();
            return action.get();
        });
        assertThat(awaitUninterruptibly(started)).isTrue();
        assertThatThrownBy(() -> running.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
        return running;
    }

    /** Un altro thread, quindi un'altra transazione, conclusa prima di tornare. */
    private static void inAnotherTransaction(Runnable action) {
        CompletableFuture.runAsync(action).orTimeout(10, TimeUnit.SECONDS).join();
    }

    private void assertStored(User user, boolean activated, String... authorities) {
        List<UserAccessRow> rows = userAccessRepository.findAccessRows(user.getId());
        assertThat(rows).extracting(UserAccessRow::getAuthority).containsExactlyInAnyOrder(authorities);
        assertThat(rows).extracting(UserAccessRow::getActivated).containsOnly(activated);
    }

    private ResultActions tryLogin(String username, String password) throws Exception {
        LoginVM credentials = new LoginVM();
        credentials.setUsername(username);
        credentials.setPassword(password);
        return mvc.perform(post(AUTHENTICATED).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(credentials)));
    }

    private static boolean awaitUninterruptibly(CountDownLatch latch) {
        try {
            return latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
