package com.basewebapp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.basewebapp.IntegrationTest;
import com.basewebapp.domain.Authority;
import com.basewebapp.repository.AppInitialRoleRepository;
import com.basewebapp.repository.AppRoleRepository;
import com.basewebapp.repository.AuthorityRepository;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.access.InitialRole;
import com.basewebapp.security.access.PermissionCatalog;
import com.basewebapp.security.access.PermissionContributor;
import com.basewebapp.service.dto.RoleChangeDTO;
import com.basewebapp.service.dto.RoleDTO;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Ruoli iniziali (B9b: R9, AC9) e avvisi all'avvio (R13), con commit veri. Un avvio dell'app si simula creando il
 * componente con le dichiarazioni volute ed eseguendolo in una transazione.
 */
@IntegrationTest
@Import(InitialRolesIT.TestPermissions.class)
@TestPropertySource(properties = "spring.datasource.hikari.maximum-pool-size=5")
class InitialRolesIT {

    private static final InitialRole STAFF = InitialRole.of("staff", "Staff", "base-test.read", "base-test.write").withDescription(
        "Everyone"
    );

    private static final InitialRole COOK = InitialRole.of("cook", "Cook", "base-test.read").withParent("staff");

    @TestConfiguration(proxyBeanMethods = false)
    static class TestPermissions {

        @Bean
        PermissionContributor testPermissions() {
            return registry -> registry.area("base-test").permission("read").permission("write");
        }
    }

    /** Quello dell'app: rimette i ruoli iniziali di un consumer, che gli altri test possono usare. */
    @Autowired
    private InitialRoles initialRoles;

    @Autowired
    private RoleService roleService;

    @Autowired
    private PermissionCatalog permissionCatalog;

    @Autowired
    private AppInitialRoleRepository appInitialRoleRepository;

    @Autowired
    private AppRoleRepository appRoleRepository;

    @Autowired
    private AuthorityRepository authorityRepository;

    @Autowired
    private UserAccessRepository userAccessRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final Logger logger = (Logger) LoggerFactory.getLogger(InitialRoles.class);

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    private TransactionTemplate transaction;

    @BeforeEach
    void init() {
        transaction = new TransactionTemplate(transactionManager);
        deleteRoles();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void cleanup() {
        logger.detachAppender(appender);
        deleteRoles();
        initialRoles.afterSingletonsInstantiated();
    }

    /** Anche prima di ogni prova: un'app può avere dei ruoli iniziali, creati all'avvio del contesto. */
    private void deleteRoles() {
        transaction.executeWithoutResult(status -> {
            jdbcTemplate.update("delete from app_initial_role");
            jdbcTemplate.update("delete from app_role_permission");
            jdbcTemplate.update("update app_role set parent_code = null");
            jdbcTemplate.update("delete from app_role where system = false");
        });
        authorityRepository
            .findAll()
            .stream()
            .filter(authority -> authority.getName().startsWith("ROLE_C_") || authority.getName().startsWith("base-test."))
            .forEach(authorityRepository::delete);
    }

    @Test
    void shouldCreateTheRolesWithTheirParentsWhateverTheOrder() {
        start(COOK, STAFF);

        RoleDTO staff = role("Staff").orElseThrow();
        assertThat(staff.parentCode()).isEqualTo(AuthoritiesConstants.ADMIN);
        assertThat(staff.administrator()).isFalse();
        assertThat(staff.system()).isFalse();
        assertThat(staff.description()).isEqualTo("Everyone");
        assertThat(staff.permissions()).containsExactly("base-test.read", "base-test.write");
        RoleDTO cook = role("Cook").orElseThrow();
        assertThat(cook.parentCode()).isEqualTo(staff.code());
        assertThat(cook.permissions()).containsExactly("base-test.read");
        assertThat(logs()).isEmpty();
    }

    @Test
    void deletedOrChangedRoleShouldStayAsTheAdministratorLeftIt() {
        start(STAFF, InitialRole.of("driver", "Driver"));
        roleService.delete(role("Staff").orElseThrow().code(), false);
        RoleDTO driver = role("Driver").orElseThrow();
        roleService.update(
            driver.code(),
            new RoleChangeDTO("Rider", null, AuthoritiesConstants.ADMIN, Set.of("base-test.read"), false, false, driver.version())
        );

        // Riavvio, poi un aggiornamento che cambia la dichiarazione e aggiunge un ruolo.
        start(STAFF, InitialRole.of("driver", "Driver"));
        start(STAFF.withDescription("New"), InitialRole.of("driver", "Driver", "base-test.write"), InitialRole.of("host", "Host"));

        assertThat(customRoles()).containsExactly("Host", "Rider");
        assertThat(role("Rider").orElseThrow().permissions()).containsExactly("base-test.read");
    }

    /** Il padre dichiarato non c'è più: il figlio non deve finire in radice, dove sarebbe amministratore, né altrove. */
    @Test
    void roleWithoutItsParentShouldBeSkippedOnceWithAWarning() {
        start(STAFF);
        roleService.delete(role("Staff").orElseThrow().code(), false);

        start(STAFF, COOK);
        assertThat(customRoles()).isEmpty();
        assertThat(logs()).singleElement().asString().contains("Initial role 'cook' not created");

        start(STAFF, COOK);
        assertThat(logs()).hasSize(1);
    }

    @Test
    void nameAlreadyUsedShouldNotStopTheStartup() {
        roleService.create(new RoleChangeDTO("STAFF", null, AuthoritiesConstants.ADMIN, Set.of(), false, false, null));

        start(STAFF);

        assertThat(customRoles()).containsExactly("STAFF");
        assertThat(logs()).singleElement().asString().contains("Initial role 'staff' not created");
    }

    /** L'amministratore ha tolto un permesso al padre: il figlio aggiunto dopo non può averlo. */
    @Test
    void newChildShouldHaveOnlyThePermissionsLeftToItsParent() {
        start(STAFF);
        RoleDTO staff = role("Staff").orElseThrow();
        roleService.update(
            staff.code(),
            new RoleChangeDTO("Staff", null, AuthoritiesConstants.ADMIN, Set.of("base-test.write"), false, false, staff.version())
        );

        start(STAFF, COOK);

        assertThat(role("Cook").orElseThrow().permissions()).isEmpty();
    }

    @Test
    void instancesStartingTogetherShouldCreateTheRolesOnce() {
        CompletableFuture<Void> first = CompletableFuture.runAsync(() -> start(STAFF, COOK));
        CompletableFuture<Void> second = CompletableFuture.runAsync(() -> start(STAFF, COOK));
        CompletableFuture.allOf(first, second).orTimeout(20, TimeUnit.SECONDS).join();

        assertThat(customRoles()).containsExactly("Cook", "Staff");
        assertThat(logs()).isEmpty();
    }

    static Stream<Arguments> wrongDeclarations() {
        return Stream.of(
            Arguments.of(List.of(STAFF, STAFF), "Duplicate initial role 'staff'"),
            Arguments.of(List.of(COOK), "Initial roles with a missing or circular parent: [cook]"),
            Arguments.of(
                List.of(InitialRole.of("a", "A").withParent("b"), InitialRole.of("b", "B").withParent("a")),
                "Initial roles with a missing or circular parent: [a, b]"
            ),
            Arguments.of(
                List.of(InitialRole.of("a", "A", "base-test.gone")),
                "Initial role 'a' has permissions that its parent does not have: [base-test.gone]"
            ),
            Arguments.of(
                List.of(InitialRole.of("a", "A", "base-test.read"), InitialRole.of("b", "B", "base-test.write").withParent("a")),
                "Initial role 'b' has permissions that its parent does not have: [base-test.write]"
            ),
            Arguments.of(List.of(InitialRole.of("ROLE_ADMIN", "A")), "Invalid initial role key 'ROLE_ADMIN'")
        );
    }

    @ParameterizedTest
    @MethodSource("wrongDeclarations")
    void wrongDeclarationShouldStopTheStartup(List<InitialRole> declared, String message) {
        assertThatIllegalStateException()
            .isThrownBy(() -> start(declared.toArray(InitialRole[]::new)))
            .withMessageStartingWith(message);
        assertThat(customRoles()).isEmpty();
    }

    @Test
    void invalidNameShouldStopTheStartupWithoutChanges() {
        assertThatThrownBy(() -> start(STAFF, InitialRole.of("bad", "A\u0007B"))).isInstanceOf(ConstraintViolationException.class);

        assertThat(customRoles()).isEmpty();
        assertThat(appInitialRoleRepository.count()).isZero();
    }

    @Test
    void namesThatGiveNoAccessShouldBeReported() {
        start(STAFF);
        assertThat(logs()).isEmpty();
        String code = role("Staff").orElseThrow().code();
        transaction.executeWithoutResult(status ->
            jdbcTemplate.update("insert into app_role_permission (role_code, permission) values (?, 'old.gone')", code)
        );
        authorityRepository.saveAndFlush(new Authority().name("base-test.write"));

        start(STAFF);

        assertThat(logs()).containsExactly(
            "Permissions stored in some roles no longer exist and are ignored: [old.gone]",
            "Authorities with the name of a permission are ignored, assign a role with the permission instead: [base-test.write]"
        );
    }

    private void start(InitialRole... declared) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        for (int i = 0; i < declared.length; i++) {
            beans.addBean("role" + i, declared[i]);
        }
        InitialRoles initialRoles = new InitialRoles(
            beans.getBeanProvider(InitialRole.class),
            permissionCatalog,
            roleService,
            appInitialRoleRepository,
            appRoleRepository,
            authorityRepository,
            userAccessRepository
        );
        transaction.executeWithoutResult(status -> initialRoles.afterSingletonsInstantiated());
    }

    private Optional<RoleDTO> role(String name) {
        return roleService
            .findAll()
            .stream()
            .filter(role -> role.name().equals(name))
            .findFirst();
    }

    private List<String> customRoles() {
        return roleService
            .findAll()
            .stream()
            .filter(role -> !role.system())
            .map(RoleDTO::name)
            .toList();
    }

    private List<String> logs() {
        return appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }
}
