package com.basewebapp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.basewebapp.IntegrationTest;
import com.basewebapp.config.ApplicationProperties;
import com.basewebapp.domain.User;
import com.basewebapp.repository.AuthorityRepository;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.repository.UserRepository;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.access.UserAccessService;
import com.basewebapp.service.dto.AdminUserDTO;
import com.basewebapp.service.dto.RoleChangeDTO;
import com.basewebapp.web.rest.vm.LoginVM;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * Account predefiniti in produzione (B10, AC1-AC12), con commit veri. Nei test il profilo {@code prod} è spento: il
 * controllo si crea qui, con i bean e il proxy transazionale dell'app. Il database è condiviso con gli altri IT: alla
 * fine gli utenti 1 e 2 tornano come prima.
 */
@AutoConfigureMockMvc
@IntegrationTest
@TestPropertySource(
    properties = {
        // Le istanze insieme tengono aperte più transazioni: il pool dei test ha una sola connessione.
        "spring.datasource.hikari.maximum-pool-size=5",
        // Come in application.yml: la riga bloccata va letta dal database e non dalla cache di Hibernate.
        "spring.jpa.properties.hibernate.cache.use_second_level_cache=true",
    }
)
class DefaultAccountsGuardIT {

    private static final String MISSING = "The administrator still has the default password: set INITIAL_ADMIN_PASSWORD";

    private static final String WAITING = "An administrator is waiting for a new password: set INITIAL_ADMIN_PASSWORD";

    private static final String INVALID =
        "INITIAL_ADMIN_PASSWORD must have at least 12 characters, at most 72 bytes and no control characters such as line endings";

    private static final String INITIAL = "b10-initial-password";

    private static final String OWN = "b10-own-password";

    private static final String OTHER_ADMIN = "b10-other-admin";

    private static final long ADMIN_ID = 1;

    private static final long USER_ID = 2;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper om;

    @Autowired
    private AutowireCapableBeanFactory beanFactory;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuthorityRepository authorityRepository;

    @Autowired
    private UserAccessRepository userAccessRepository;

    @Autowired
    private UserAccessService userAccessService;

    @Autowired
    private UserService userService;

    @Autowired
    private RoleService roleService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final Logger logger = (Logger) LoggerFactory.getLogger("com.basewebapp");

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    private Level initialLevel;

    private TransactionTemplate transaction;

    private List<Map<String, Object>> initialUsers;

    private int logins;

    @BeforeEach
    void setup() {
        transaction = new TransactionTemplate(transactionManager);
        initialUsers = users();
        initialLevel = logger.getLevel();
        logger.setLevel(Level.TRACE);
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void cleanup() {
        logger.detachAppender(appender);
        logger.setLevel(initialLevel);
        initialUsers.forEach(user ->
            update(
                "update jhi_user set login = ?, password_hash = ?, activated = ?, reset_key = ?, reset_date = ? where id = ?",
                user.get("login"),
                user.get("password_hash"),
                user.get("activated"),
                user.get("reset_key"),
                user.get("reset_date"),
                user.get("id")
            )
        );
        List.of(ADMIN_ID, USER_ID).forEach(userAccessService::evictAfterTransaction);
        userRepository.findOneByLogin(OTHER_ADMIN).ifPresent(user -> userService.deleteUser(user.getLogin()));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", "              " })
    void missingPasswordShouldStopTheStartupWithoutChanges(String password) {
        assertThatIllegalStateException()
            .isThrownBy(() -> start(password))
            .withMessageStartingWith(MISSING);

        assertThat(users()).isEqualTo(initialUsers);
    }

    // 11 caratteri; 73 byte in 72 caratteri; un fine riga alla fine e uno in mezzo.
    @ParameterizedTest
    @ValueSource(
        strings = {
            "Zx9-secret-",
            "Zx9-secret-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaè",
            "Zx9-secret-aaaa\r",
            "Zx9-secret\naaaa",
        }
    )
    void invalidPasswordShouldStopTheStartupWithoutChangesOrLogs(String password) {
        assertThatIllegalStateException()
            .isThrownBy(() -> start(password))
            .withMessage(INVALID);

        assertThat(users()).isEqualTo(initialUsers);
        assertThat(logs()).noneMatch(message -> message.contains(password));
    }

    // 12 caratteri; 72 byte.
    @ParameterizedTest
    @ValueSource(strings = { "Zx9-secret-a", "Zx9-secret-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa" })
    void passwordAtTheLimitsShouldBeAccepted(String password) throws Exception {
        start(password);

        assertThat(login("admin", password)).isEqualTo(200);
    }

    @Test
    void initialPasswordShouldReplaceTheDefaultOnes() throws Exception {
        assertThat(login("admin", "admin")).isEqualTo(200);
        update("update jhi_user set reset_key = 'b10-reset-key', reset_date = now() where id in (1, 2)");
        // In cache: il controllo deve toglierlo, come ogni modifica di stato e ruoli.
        assertThat(userAccessService.findActiveUser(USER_ID)).isPresent();
        List<Map<String, Object>> authorities = authorities();

        start(INITIAL);

        assertThat(login("admin", "admin")).isEqualTo(401);
        assertThat(login("user", "user")).isEqualTo(401);
        assertThat(login("admin", INITIAL)).isEqualTo(200);
        assertThat(isActive(ADMIN_ID)).isTrue();
        assertThat(isActive(USER_ID)).isFalse();
        assertThat(userAccessService.findActiveUser(USER_ID)).isEmpty();
        assertThat(authorities()).isEqualTo(authorities);
        assertThat(users())
            .extracting(user -> user.get("reset_key"))
            .containsOnlyNulls();
        assertThat(users())
            .extracting(user -> user.get("created_by"))
            .isEqualTo(
                initialUsers
                    .stream()
                    .map(user -> user.get("created_by"))
                    .toList()
            );
        assertThat(logs())
            .anyMatch(message -> message.contains("user id 1"))
            .noneMatch(message -> message.contains(INITIAL));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "short", "another-valid-password" })
    void laterStartupShouldChangeNothing(String password) {
        start(INITIAL);
        List<Map<String, Object>> afterFirstStartup = users();

        start(password);

        assertThat(users()).isEqualTo(afterFirstStartup);
    }

    @Test
    void anotherAdministratorShouldLetTheDefaultOneBeDeactivated() {
        createOtherAdmin();

        start(null);

        assertThat(isActive(ADMIN_ID)).isFalse();
        assertThat(isActive(USER_ID)).isFalse();
        assertThat(passwordEncoder.matches("admin", hash(ADMIN_ID))).isFalse();
        assertThat(userRepository.findOneByLogin(OTHER_ADMIN)).get().extracting(User::isActivated).isEqualTo(true);
    }

    /** B9b: chi ha un altro ruolo in radice è amministratore come chi ha {@code ROLE_ADMIN}. */
    @Test
    void administratorWithARootRoleShouldCountAndBeAbleToWaitForAPassword() throws Exception {
        String code = roleService.create(new RoleChangeDTO("Owner", null, null, Set.of(), true, false, null)).code();
        try {
            User other = createOtherAdmin();
            update("update jhi_user_authority set authority_name = ? where user_id = ?", code, other.getId());

            start(null);
            assertThat(isActive(ADMIN_ID)).isFalse();

            update("update jhi_user set password_hash = 'RESET' where id = ?", other.getId());
            assertThatIllegalStateException()
                .isThrownBy(() -> start(null))
                .withMessageStartingWith(WAITING);
            start(OWN);
            assertThat(login(OTHER_ADMIN, OWN)).isEqualTo(200);
            // Da qui l'unico amministratore attivo è quello con il ruolo in radice.
            assertThat(logs()).noneMatch(message -> message.startsWith("There is no active administrator"));
        } finally {
            update("update jhi_user set activated = true where id = 1");
            roleService.delete(code, true);
        }
    }

    @Test
    void initialPasswordShouldKeepTheDefaultAdministratorEvenWithAnotherOne() {
        createOtherAdmin();

        start(INITIAL);

        assertThat(isActive(ADMIN_ID)).isTrue();
        assertThat(passwordEncoder.matches(INITIAL, hash(ADMIN_ID))).isTrue();
    }

    @Test
    void startupWithoutActiveAdministratorsShouldWarn() {
        start(INITIAL);
        assertThat(logs()).noneMatch(message -> message.startsWith("There is no active administrator"));
        update("update jhi_user set activated = false where id = 1");

        start(null);

        assertThat(appender.list)
            .filteredOn(event -> event.getFormattedMessage().startsWith("There is no active administrator"))
            .extracting(ILoggingEvent::getLevel)
            .containsExactly(Level.WARN);
    }

    @Test
    void renamedAdministratorShouldBeRecognized() throws Exception {
        update("update jhi_user set login = 'b10-renamed' where id = 1");

        assertThatIllegalStateException()
            .isThrownBy(() -> start(null))
            .withMessageStartingWith(MISSING);

        start(INITIAL);
        assertThat(login("b10-renamed", "admin")).isEqualTo(401);
        assertThat(login("b10-renamed", INITIAL)).isEqualTo(200);
    }

    @Test
    void recreatedAccountShouldBeRecognizedByLogin() {
        update("update jhi_user set password_hash = ? where id = 1", passwordEncoder.encode(OWN));
        update("update jhi_user set login = 'b10-renamed', password_hash = ? where id = 2", passwordEncoder.encode(OWN));
        User other = createOtherAdmin();
        update("update jhi_user set login = 'user', password_hash = ? where id = ?", passwordEncoder.encode("user"), other.getId());
        try {
            start(null);

            assertThat(isActive(other.getId())).isFalse();
            assertThat(isActive(USER_ID)).isTrue();
        } finally {
            update("update jhi_user set login = ? where id = ?", OTHER_ADMIN, other.getId());
        }
    }

    @Test
    void reactivatedAccountShouldNotOpenAgainWithTheDefaultPassword() throws Exception {
        update("update jhi_user set activated = false where id = 2");
        start(INITIAL);

        AdminUserDTO user = new AdminUserDTO(userAccessRepository.findWithAuthorities(USER_ID).orElseThrow());
        user.setActivated(true);
        userService.updateUser(user);

        assertThat(isActive(USER_ID)).isTrue();
        assertThat(login("user", "user")).isEqualTo(401);
    }

    @Test
    void administratorWaitingForAPasswordShouldReceiveTheInitialOne() throws Exception {
        start(INITIAL);
        update("update jhi_user set password_hash = 'RESET' where id = 1");
        assertThat(login("admin", "RESET")).isEqualTo(401);

        assertThatIllegalStateException()
            .isThrownBy(() -> start(null))
            .withMessageStartingWith(WAITING);
        assertThatIllegalStateException()
            .isThrownBy(() -> start("short"))
            .withMessage(INVALID);
        assertThat(hash(ADMIN_ID)).isEqualTo("RESET");

        start(OWN);
        assertThat(login("admin", OWN)).isEqualTo(200);
    }

    @Test
    void onlyActiveAdministratorsShouldBeAbleToWaitForAPassword() {
        start(INITIAL);
        update("update jhi_user set password_hash = 'RESET', activated = true where id = 2");

        start(OWN);

        assertThat(hash(USER_ID)).isEqualTo("RESET");
    }

    @Test
    void instancesStartingTogetherShouldAgreeOnOnePassword() {
        CompletableFuture<Void> first = CompletableFuture.runAsync(() -> start(INITIAL));
        CompletableFuture<Void> second = CompletableFuture.runAsync(() -> start(OWN));

        assertThatCode(() -> CompletableFuture.allOf(first, second).get(20, TimeUnit.SECONDS)).doesNotThrowAnyException();
        String hash = hash(ADMIN_ID);
        assertThat(List.of(INITIAL, OWN))
            .filteredOn(password -> passwordEncoder.matches(password, hash))
            .hasSize(1);
        assertThat(logs())
            .filteredOn(message -> message.contains("password set from"))
            .hasSize(1);
        assertThat(isActive(USER_ID)).isFalse();
    }

    /** Un'altra istanza sta salvando la password scelta dall'admin: senza lock sull'utente andrebbe persa. */
    @Test
    void passwordChangedMeanwhileShouldNotBeOverwritten() throws Exception {
        CompletableFuture<Void> startup = transaction.execute(status -> {
            jdbcTemplate.update("update jhi_user set password_hash = ? where id = 1", passwordEncoder.encode(OWN));
            return startBlocked(INITIAL);
        });
        startup.get(10, TimeUnit.SECONDS);

        assertThat(passwordEncoder.matches(OWN, hash(ADMIN_ID))).isTrue();
    }

    /** L'altro admin sta per essere disattivato: senza il lock dell'ultimo admin non ne resterebbe nessuno. */
    @Test
    void administratorRemovedMeanwhileShouldNotCount() {
        AdminUserDTO other = new AdminUserDTO(createOtherAdmin());
        other.setActivated(false);

        CompletableFuture<Void> startup = transaction.execute(status -> {
            userService.updateUser(other);
            userRepository.flush();
            return startBlocked(null);
        });

        assertThatThrownBy(() -> startup.get(10, TimeUnit.SECONDS))
            .hasCauseInstanceOf(IllegalStateException.class)
            .hasMessageContaining(MISSING);
        assertThat(isActive(ADMIN_ID)).isTrue();
    }

    /**
     * Quello che fa l'avvio in produzione: il controllo, dentro il proxy transazionale dell'app.
     *
     * @param password valore di INITIAL_ADMIN_PASSWORD, null se manca
     */
    private void start(String password) {
        ApplicationProperties properties = new ApplicationProperties();
        properties.getSecurity().setInitialAdminPassword(password);
        DefaultAccountsGuard guard = new DefaultAccountsGuard(userAccessRepository, userAccessService, passwordEncoder, properties);
        (
            (SmartInitializingSingleton) beanFactory.applyBeanPostProcessorsAfterInitialization(guard, "defaultAccountsGuard")
        ).afterSingletonsInstantiated();
    }

    /** Avvia il controllo in un altro thread e verifica che aspetti la fine della transazione in corso. */
    private CompletableFuture<Void> startBlocked(String password) {
        CompletableFuture<Void> running = CompletableFuture.runAsync(() -> start(password));
        assertThatThrownBy(() -> running.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
        return running;
    }

    private User createOtherAdmin() {
        User user = new User();
        user.setLogin(OTHER_ADMIN);
        user.setEmail(OTHER_ADMIN + "@example.com");
        user.setPassword(passwordEncoder.encode(OWN));
        user.setActivated(true);
        user.setAuthorities(new HashSet<>(authorityRepository.findAllById(Set.of(AuthoritiesConstants.ADMIN))));
        return userRepository.saveAndFlush(user);
    }

    private int login(String username, String password) throws Exception {
        LoginVM credentials = new LoginVM();
        credentials.setUsername(username);
        credentials.setPassword(password);
        // Un indirizzo per tentativo: il limite del login conta quelli falliti per client.
        String address = "203.0.113." + ++logins;
        return mvc
            .perform(
                post("/api/authenticate")
                    .with(request -> {
                        request.setRemoteAddr(address);
                        return request;
                    })
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(om.writeValueAsBytes(credentials))
            )
            .andReturn()
            .getResponse()
            .getStatus();
    }

    private void update(String sql, Object... values) {
        transaction.executeWithoutResult(status -> jdbcTemplate.update(sql, values));
    }

    private List<Map<String, Object>> users() {
        return jdbcTemplate.queryForList("select * from jhi_user where id in (1, 2) order by id");
    }

    private List<Map<String, Object>> authorities() {
        return jdbcTemplate.queryForList("select * from jhi_user_authority where user_id in (1, 2) order by user_id, authority_name");
    }

    private String hash(long id) {
        return jdbcTemplate.queryForObject("select password_hash from jhi_user where id = ?", String.class, id);
    }

    private boolean isActive(long id) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("select activated from jhi_user where id = ?", Boolean.class, id));
    }

    private List<String> logs() {
        return List.copyOf(appender.list).stream().map(ILoggingEvent::getFormattedMessage).toList();
    }
}
