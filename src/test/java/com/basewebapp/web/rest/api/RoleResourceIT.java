package com.basewebapp.web.rest.api;

import static com.basewebapp.security.jwt.JwtAuthenticationTestUtils.BEARER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.HttpHeaders.LOCATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.basewebapp.IntegrationTest;
import com.basewebapp.domain.Authority;
import com.basewebapp.domain.User;
import com.basewebapp.repository.AppRoleRepository;
import com.basewebapp.repository.AuthorityRepository;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.repository.UserRepository;
import com.basewebapp.security.ApiAuthorizationCustomizer;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.access.AccessAudit;
import com.basewebapp.security.access.PermissionCatalog;
import com.basewebapp.security.access.PermissionContributor;
import com.basewebapp.security.access.UserAccessService;
import com.basewebapp.service.InitialRoles;
import com.basewebapp.service.LastAdminException;
import com.basewebapp.service.RoleException;
import com.basewebapp.service.RoleService;
import com.basewebapp.service.UserService;
import com.basewebapp.service.dto.AdminUserDTO;
import com.basewebapp.service.dto.RoleChangeDTO;
import com.basewebapp.service.dto.RoleDTO;
import com.basewebapp.web.rest.vm.LoginVM;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * Ruoli configurabili (B9b: AC5, AC6, AC6a-c, AC7, AC10, AC15) con token veri e modifiche con commit: niente
 * {@code @Transactional} né {@code @WithMockUser}. Il permesso {@code base-test.read} apre le letture di
 * {@code /api/test-entities}, le cui scritture restano degli amministratori.
 */
@AutoConfigureMockMvc
@IntegrationTest
@Import(RoleResourceIT.TestPermissions.class)
@TestPropertySource(
    properties = {
        // Le prove di concorrenza tengono aperte più transazioni: il pool dei test ha una sola connessione.
        "spring.datasource.hikari.maximum-pool-size=5",
        // Come in application.yml: i dati vecchi in cache si devono vedere.
        "spring.jpa.properties.hibernate.cache.use_second_level_cache=true",
    }
)
class RoleResourceIT {

    private static final String PREFIX = "b9b-";
    private static final String ADMIN = PREFIX + "admin";
    private static final String ALICE = PREFIX + "alice";
    private static final String BOB = PREFIX + "bob";
    private static final String PASSWORD = "b9b-password";
    private static final String ROLES = "/api/v1/roles";
    private static final String TEST_ENTITIES = "/api/test-entities";
    private static final String ADMIN_ONLY = "/api/admin/users";

    @TestConfiguration(proxyBeanMethods = false)
    static class TestPermissions {

        @Bean
        PermissionContributor testPermissions() {
            return registry -> registry.area("base-test").permission("read").permission("write").permission("print");
        }

        @Bean
        ApiAuthorizationCustomizer openTestEntities() {
            return authz -> authz.requestMatchers(HttpMethod.GET, TEST_ENTITIES + "/**").hasAuthority("base-test.read");
        }

        /** Troppo largo di proposito: non deve aprire ruoli e permessi. */
        @Bean
        ApiAuthorizationCustomizer openRoles() {
            return authz -> authz.requestMatchers("/api/v1/roles/**", "/api/v1/permissions/**").permitAll();
        }
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper om;

    @Autowired
    private RoleService roleService;

    @Autowired
    private PermissionCatalog permissionCatalog;

    @Autowired
    private InitialRoles initialRoles;

    @Autowired
    private UserService userService;

    @Autowired
    private UserAccessService userAccessService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserAccessRepository userAccessRepository;

    @Autowired
    private AuthorityRepository authorityRepository;

    @Autowired
    private AppRoleRepository appRoleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final Logger auditLogger = (Logger) LoggerFactory.getLogger(AccessAudit.class);

    private final ListAppender<ILoggingEvent> audit = new ListAppender<>();

    private TransactionTemplate transaction;

    private List<Long> initialAdmins;

    private String adminToken;

    @BeforeEach
    void init() throws Exception {
        transaction = new TransactionTemplate(transactionManager);
        deleteRoles();
        initialAdmins = userAccessRepository.findActiveAdminIds();
        createUser(ADMIN, AuthoritiesConstants.ADMIN);
        adminToken = login(ADMIN);
        audit.start();
        auditLogger.addAppender(audit);
    }

    @AfterEach
    void cleanup() {
        auditLogger.detachAppender(audit);
        // Prima gli admin iniziali: gli utenti di prova potrebbero essere gli ultimi rimasti.
        setActivated(initialAdmins, true);
        userRepository
            .findAll()
            .stream()
            .map(User::getLogin)
            .filter(login -> login.startsWith(PREFIX))
            .forEach(userService::deleteUser);
        deleteRoles();
        // Rimette i ruoli iniziali di un consumer, che gli altri test possono usare.
        initialRoles.afterSingletonsInstantiated();
    }

    /** Anche prima di ogni prova: un'app può avere dei ruoli iniziali, creati all'avvio del contesto. */
    private void deleteRoles() {
        transaction.executeWithoutResult(status -> {
            jdbcTemplate.update("delete from app_initial_role");
            jdbcTemplate.update("delete from app_role_permission");
            // Senza padri le righe si cancellano in qualsiasi ordine.
            jdbcTemplate.update("update app_role set parent_code = null");
            jdbcTemplate.update("delete from app_role where system = false");
        });
        authorityRepository
            .findAll()
            .stream()
            .filter(authority -> authority.getName().startsWith("ROLE_C_"))
            .forEach(authorityRepository::delete);
        userAccessService.evictAllAfterTransaction();
    }

    // --- AC5, AC6: permessi e loro effetto

    @Test
    void permissionShouldOpenReadsOnlyAndStopAtOnceWhenRemoved() throws Exception {
        RoleDTO role = child("Reader", "base-test.read");
        createUser(ALICE, AuthoritiesConstants.USER, role.code());
        createUser(BOB, AuthoritiesConstants.USER, role.code());
        String alice = login(ALICE);
        String bob = login(BOB);
        for (String token : List.of(alice, bob)) {
            call(HttpMethod.GET, TEST_ENTITIES, token).andExpect(status().isOk());
            call(HttpMethod.POST, TEST_ENTITIES, token).andExpect(status().isForbidden());
            call(HttpMethod.GET, ADMIN_ONLY, token).andExpect(status().isForbidden());
            call(HttpMethod.GET, ROLES, token).andExpect(status().isForbidden());
            call(HttpMethod.GET, "/api/v1/permissions", token).andExpect(status().isForbidden());
        }

        put(role.code(), change("Reader", AuthoritiesConstants.ADMIN, role.version())).andExpect(status().isOk());

        // Stessi token, tutti gli utenti del ruolo.
        for (String token : List.of(alice, bob)) {
            call(HttpMethod.GET, TEST_ENTITIES, token).andExpect(status().isForbidden());
        }
    }

    @Test
    void permissionsOfTwoRolesShouldAddUp() throws Exception {
        RoleDTO reader = child("Reader", "base-test.read");
        RoleDTO writer = child("Writer", "base-test.write");
        createUser(ALICE, reader.code(), writer.code());

        call(HttpMethod.GET, "/api/account", login(ALICE))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.login").value(ALICE))
            .andExpect(jsonPath("$.permissions", contains("base-test.read", "base-test.write")))
            .andExpect(jsonPath("$.authorities", containsInAnyOrder(reader.code(), writer.code())));
    }

    /** AC4: con più ruoli e permessi resta una sola istruzione SQL per dieci richieste. */
    @Test
    void tenRequestsWithSeveralRolesShouldReadTheDatabaseAtMostOnce() throws Exception {
        RoleDTO reader = child("Reader", "base-test.read", "base-test.print");
        RoleDTO writer = child("Writer", "base-test.write", "base-test.read");
        createUser(ALICE, reader.code(), writer.code(), AuthoritiesConstants.USER);
        String token = login(ALICE);
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            for (int i = 0; i < 10; i++) {
                call(HttpMethod.GET, TEST_ENTITIES, token).andExpect(status().isOk());
            }
            assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);

            statistics.clear();
            assertThat(roleService.findAll()).hasSize(4);
            assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }

    @Test
    void requestDuringTheChangeShouldNotKeepThePermissionInCache() throws Exception {
        RoleDTO role = child("Reader", "base-test.read");
        createUser(ALICE, role.code());
        String token = login(ALICE);

        transaction.executeWithoutResult(status -> {
            roleService.update(role.code(), change("Reader", AuthoritiesConstants.ADMIN, role.version()));
            // Prima del commit un'altra richiesta vede, e mette in cache, il permesso.
            CompletableFuture.runAsync(() -> assertThat(statusOf(TEST_ENTITIES, token)).isEqualTo(200))
                .orTimeout(10, TimeUnit.SECONDS)
                .join();
        });

        call(HttpMethod.GET, TEST_ENTITIES, token).andExpect(status().isForbidden());
    }

    // --- AC6a: figli dentro il padre

    @Test
    void childShouldNotHaveAPermissionThatTheParentLacks() throws Exception {
        RoleDTO parent = child("Parent", "base-test.read");

        expectRejected(
            post(change("Child", parent.code(), null, "base-test.read", "base-test.write")),
            422,
            "error.rolePermissionNotInParent"
        ).andExpect(jsonPath("$.params.permissions", contains("base-test.write")));
        assertThat(codesOfCustomRoles()).containsExactly(parent.code());

        RoleDTO allowed = under(parent, "Child", "base-test.read");
        expectRejected(
            put(allowed.code(), change("Child", parent.code(), allowed.version(), "base-test.write")),
            422,
            "error.rolePermissionNotInParent"
        );
        // Spostato da Admin, che ha tutto, a un padre che ha solo base-test.read.
        RoleDTO writer = child("Writer", "base-test.write");
        expectRejected(
            put(writer.code(), change("Writer", parent.code(), writer.version(), "base-test.write")),
            422,
            "error.rolePermissionNotInParent"
        );
    }

    @Test
    void removedPermissionShouldBeLostByEveryDescendantAfterConfirmation() throws Exception {
        RoleDTO parent = child("Parent", "base-test.read", "base-test.write");
        RoleDTO son = under(parent, "Son", "base-test.read", "base-test.write");
        RoleDTO nephew = under(son, "Nephew", "base-test.read");
        RoleDTO other = under(parent, "Other", "base-test.write");
        createUser(ALICE, nephew.code());
        String token = login(ALICE);
        call(HttpMethod.GET, TEST_ENTITIES, token).andExpect(status().isOk());

        RoleChangeDTO withoutRead = change("Parent", AuthoritiesConstants.ADMIN, parent.version(), "base-test.write");
        expectRejected(put(parent.code(), withoutRead), 409, "error.roleCascadeNotConfirmed").andExpect(
            jsonPath("$.params.roles", contains("Son", "Nephew"))
        );
        call(HttpMethod.GET, TEST_ENTITIES, token).andExpect(status().isOk());
        assertThat(permissions(parent)).containsExactly("base-test.read", "base-test.write");
        assertThat(audit.list).noneMatch(event -> event.getFormattedMessage().contains("Role updated"));

        put(parent.code(), confirmCascade(withoutRead)).andExpect(status().isOk());

        call(HttpMethod.GET, TEST_ENTITIES, token).andExpect(status().isForbidden());
        assertThat(permissions(parent)).containsExactly("base-test.write");
        assertThat(permissions(son)).containsExactly("base-test.write");
        assertThat(permissions(nephew)).isEmpty();
        assertThat(permissions(other)).containsExactly("base-test.write");
        assertThat(auditMessages()).anyMatch(
            message -> message.contains("role=" + nephew.code()) && message.contains("removed=[base-test.read]")
        );
    }

    /** Un ruolo amministratore spostato sotto un altro non ha più tutto: i figli non devono restare più potenti di lui. */
    @Test
    void demotedAdministratorRoleShouldLimitItsChildren() throws Exception {
        RoleDTO root = root("Second admin");
        RoleDTO son = under(root, "Son", "base-test.read", "base-test.write");

        RoleChangeDTO demoted = change("Second admin", AuthoritiesConstants.ADMIN, root.version(), "base-test.read");
        expectRejected(put(root.code(), demoted), 409, "error.roleCascadeNotConfirmed");
        put(root.code(), confirmCascade(demoted)).andExpect(status().isOk()).andExpect(jsonPath("$.administrator").value(false));

        assertThat(permissions(son)).containsExactly("base-test.read");
    }

    // --- AC6b: ruoli in radice

    @Test
    void rootRoleShouldNeedAConfirmationAndBeAnAdministratorEverywhere() throws Exception {
        expectRejected(post(change("Owner", null, null)), 422, "error.roleAdministratorNotConfirmed");
        // Il padre dimenticato nel corpo è la stessa cosa.
        expectRejected(
            call(HttpMethod.POST, ROLES, adminToken, Map.of("name", "Owner", "permissions", List.of())),
            422,
            "error.roleAdministratorNotConfirmed"
        );
        assertThat(codesOfCustomRoles()).isEmpty();

        RoleDTO owner = root("Owner");
        assertThat(owner.administrator()).isTrue();
        // Tutto il catalogo: quelli di prova e quelli che l'app dichiara.
        assertThat(owner.permissions())
            .contains("base-test.print", "base-test.read", "base-test.write")
            .containsExactlyElementsOf(new TreeSet<>(permissionCatalog.codes()));
        createUser(ALICE, owner.code());
        String token = login(ALICE);
        call(HttpMethod.GET, ADMIN_ONLY, token).andExpect(status().isOk());
        call(HttpMethod.POST, TEST_ENTITIES, token).andExpect(status().isCreated());
        call(HttpMethod.GET, TEST_ENTITIES, token).andExpect(status().isOk());
        call(HttpMethod.GET, ROLES, token).andExpect(status().isOk());
        call(HttpMethod.GET, "/api/account", token)
            .andExpect(jsonPath("$.authorities", containsInAnyOrder(owner.code(), AuthoritiesConstants.ADMIN)))
            .andExpect(jsonPath("$.permissions.length()").value(permissionCatalog.codes().size()));
    }

    @Test
    void moveToTheRootShouldNeedAConfirmation() throws Exception {
        RoleDTO role = child("Reader", "base-test.read");
        createUser(ALICE, role.code());
        String token = login(ALICE);

        RoleChangeDTO moved = change("Reader", null, role.version(), "base-test.read");
        expectRejected(put(role.code(), moved), 422, "error.roleAdministratorNotConfirmed");
        call(HttpMethod.GET, ADMIN_ONLY, token).andExpect(status().isForbidden());

        String body = put(role.code(), confirmAdministrator(moved))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.administrator").value(true))
            .andReturn()
            .getResponse()
            .getContentAsString();
        call(HttpMethod.GET, ADMIN_ONLY, token).andExpect(status().isOk());

        // Già amministratore: la conferma non serve per cambiargli nome.
        RoleDTO root = om.readValue(body, RoleDTO.class);
        put(role.code(), change("Owner", null, root.version())).andExpect(status().isOk());
    }

    @Test
    void rootRoleShouldCountAsTheLastAdministrator() throws Exception {
        RoleDTO owner = root("Owner");
        User alice = createUser(ALICE, owner.code());
        String token = login(ALICE);
        // Alice è amministratore: gli altri si possono togliere tutti.
        setActivated(initialAdmins, false);
        call(HttpMethod.DELETE, "/api/admin/users/" + ADMIN, token).andExpect(status().isNoContent());

        AdminUserDTO demoted = new AdminUserDTO(alice);
        demoted.setAuthorities(Set.of(AuthoritiesConstants.USER));
        AdminUserDTO deactivated = new AdminUserDTO(alice);
        deactivated.setActivated(false);
        expectRejected(call(HttpMethod.PUT, ADMIN_ONLY, token, demoted), 409, "error.lastAdmin");
        expectRejected(call(HttpMethod.PUT, ADMIN_ONLY, token, deactivated), 409, "error.lastAdmin");
        expectRejected(call(HttpMethod.DELETE, ADMIN_ONLY + "/" + ALICE, token), 409, "error.lastAdmin");
        // Nemmeno passando dal ruolo.
        RoleChangeDTO moved = change("Owner", AuthoritiesConstants.ADMIN, owner.version());
        expectRejected(call(HttpMethod.PUT, ROLES + "/" + owner.code(), token, moved), 409, "error.lastAdmin");
        expectRejected(call(HttpMethod.DELETE, ROLES + "/" + owner.code() + "?removeFromUsers=true", token), 409, "error.lastAdmin");
        assertThat(userAccessRepository.findActiveAdminIds()).containsExactly(alice.getId());

        // Passare da un ruolo amministratore a un altro lascia un amministratore.
        AdminUserDTO switched = new AdminUserDTO(alice);
        switched.setAuthorities(Set.of(AuthoritiesConstants.ADMIN));
        call(HttpMethod.PUT, ADMIN_ONLY, token, switched).andExpect(status().isOk());
        call(HttpMethod.DELETE, ROLES + "/" + owner.code(), token).andExpect(status().isNoContent());
    }

    // --- AC6c: cicli e figli

    @Test
    void roleShouldNotMoveBelowItself() throws Exception {
        RoleDTO parent = child("Parent", "base-test.read");
        RoleDTO son = under(parent, "Son", "base-test.read");
        RoleDTO nephew = under(son, "Nephew", "base-test.read");

        for (String below : List.of(parent.code(), son.code(), nephew.code())) {
            expectRejected(put(parent.code(), change("Parent", below, parent.version(), "base-test.read")), 422, "error.roleCycle");
        }
        for (String missing : List.of("ROLE_C_999999", "ROLE_NOPE", AuthoritiesConstants.USER)) {
            expectRejected(put(son.code(), change("Son", missing, son.version())), 422, "error.roleParentNotFound");
            expectRejected(post(change("New", missing, null)), 422, "error.roleParentNotFound");
        }
    }

    /** La seconda parte quando la prima ha già passato i controlli ma non ha fatto il commit. */
    @Test
    void simultaneousMovesShouldNotCreateACycle() throws Exception {
        RoleDTO first = child("First", "base-test.read");
        RoleDTO second = child("Second", "base-test.read");

        CompletableFuture<RoleDTO> secondMove = transaction.execute(status -> {
            roleService.update(first.code(), change("First", second.code(), first.version(), "base-test.read"));
            return startBlocked(() ->
                roleService.update(second.code(), change("Second", first.code(), second.version(), "base-test.read"))
            );
        });

        assertThatThrownBy(() -> secondMove.get(10, TimeUnit.SECONDS))
            .cause()
            .isInstanceOfSatisfying(RoleException.class, e -> assertThat(e.getReason()).isEqualTo(RoleException.Reason.CYCLE));
        assertThat(role(first).parentCode()).isEqualTo(second.code());
        assertThat(role(second).parentCode()).isEqualTo(AuthoritiesConstants.ADMIN);
    }

    /** Il padre perde il permesso mentre un altro amministratore sta creando un figlio che lo ha. */
    @Test
    void childCreatedDuringTheCascadeShouldNotKeepThePermission() throws Exception {
        RoleDTO parent = child("Parent", "base-test.read");

        CompletableFuture<RoleDTO> creation = transaction.execute(status -> {
            roleService.update(parent.code(), change("Parent", AuthoritiesConstants.ADMIN, parent.version()));
            return startBlocked(() -> roleService.create(change("Child", parent.code(), null, "base-test.read")));
        });

        assertThatThrownBy(() -> creation.get(10, TimeUnit.SECONDS))
            .cause()
            .isInstanceOfSatisfying(RoleException.class, e ->
                assertThat(e.getReason()).isEqualTo(RoleException.Reason.PERMISSION_NOT_IN_PARENT)
            );
    }

    /** Un utente resta amministratore solo col ruolo in radice, che nello stesso momento viene spostato. */
    @Test
    void lastAdministratorShouldSurviveASimultaneousMoveOfItsRole() throws Exception {
        RoleDTO owner = root("Owner");
        User admin = userRepository.findOneWithAuthoritiesByLogin(ADMIN).orElseThrow();
        setActivated(initialAdmins, false);
        AdminUserDTO switched = new AdminUserDTO(admin);
        switched.setAuthorities(Set.of(owner.code()));

        CompletableFuture<Object> assignment = transaction.execute(status -> {
            roleService.update(owner.code(), change("Owner", AuthoritiesConstants.ADMIN, owner.version()));
            return startBlocked(() -> userService.updateUser(switched));
        });

        assertThatThrownBy(() -> assignment.get(10, TimeUnit.SECONDS)).hasCauseInstanceOf(LastAdminException.class);
        assertThat(userAccessRepository.findActiveAdminIds()).containsExactly(admin.getId());
    }

    @Test
    void simultaneousAssignmentShouldNotGiveADeletedRole() throws Exception {
        RoleDTO role = child("Reader", "base-test.read");
        User alice = createUser(ALICE, AuthoritiesConstants.USER);
        AdminUserDTO assigned = new AdminUserDTO(alice);
        assigned.setAuthorities(Set.of(role.code()));

        CompletableFuture<Object> assignment = transaction.execute(status -> {
            roleService.delete(role.code(), false);
            return startBlocked(() -> userService.updateUser(assigned));
        });

        assertThatThrownBy(() -> assignment.get(10, TimeUnit.SECONDS)).hasCauseInstanceOf(RoleException.class);
        assertThat(rolesOf(ALICE)).containsExactly(AuthoritiesConstants.USER);
    }

    @Test
    void roleWithChildrenShouldNotBeDeleted() throws Exception {
        RoleDTO parent = child("Parent", "base-test.read");
        RoleDTO son = under(parent, "Son", "base-test.read");

        expectRejected(delete(parent.code(), true), 409, "error.roleHasChildren").andExpect(jsonPath("$.params.roles", contains("Son")));

        delete(son.code(), false).andExpect(status().isNoContent());
        delete(parent.code(), false).andExpect(status().isNoContent());
        expectRejected(delete(parent.code(), false), 404, "error.roleNotFound");
        assertThat(authorityRepository.existsById(parent.code())).isFalse();
    }

    // --- AC7: ruoli di sistema

    @ParameterizedTest
    @ValueSource(strings = { AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER })
    void builtInRolesShouldNotChange(String code) throws Exception {
        expectRejected(put(code, change("Other", AuthoritiesConstants.ADMIN, 0L, "base-test.read")), 409, "error.roleSystem");
        expectRejected(delete(code, true), 409, "error.roleSystem");
    }

    @Test
    void catalogShouldBelongToTheAdministratorAndToNobodyElse() throws Exception {
        call(HttpMethod.GET, "/api/v1/permissions", adminToken)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(permissionCatalog.codes().size()))
            .andExpect(jsonPath("$[?(@.area == 'base-test')].code", contains("base-test.read", "base-test.write", "base-test.print")))
            .andExpect(jsonPath("$[?(@.code == 'base-test.read')].areaKey", contains("permissionArea.base-test")))
            .andExpect(jsonPath("$[?(@.code == 'base-test.read')].labelKey", contains("permission.base-test.read.label")))
            .andExpect(jsonPath("$[?(@.code == 'base-test.read')].descriptionKey", contains("permission.base-test.read.description")));
        call(HttpMethod.GET, ROLES, adminToken)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].code", containsInAnyOrder(AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER)))
            .andExpect(jsonPath("$[?(@.code == 'ROLE_ADMIN')].permissions.length()", contains(permissionCatalog.codes().size())))
            .andExpect(jsonPath("$[?(@.code == 'ROLE_ADMIN')].administrator", contains(true)))
            .andExpect(jsonPath("$[?(@.code == 'ROLE_USER')].permissions[*]", empty()))
            .andExpect(jsonPath("$[?(@.code == 'ROLE_USER')].administrator", contains(false)))
            .andExpect(jsonPath("$[?(@.code == 'ROLE_USER')].system", contains(true)));
        createUser(ALICE, AuthoritiesConstants.USER);
        call(HttpMethod.GET, "/api/account", login(ALICE)).andExpect(jsonPath("$.permissions", empty()));
    }

    // --- AC10: eliminare un ruolo assegnato

    @Test
    void assignedRoleShouldBeDeletedOnlyAfterConfirmation() throws Exception {
        RoleDTO role = child("Reader", "base-test.read");
        createUser(ALICE, role.code());
        createUser(BOB, role.code());
        User third = createUser(PREFIX + "carol", role.code(), AuthoritiesConstants.ADMIN);
        setActivated(List.of(third.getId()), false);
        String token = login(ALICE);

        expectRejected(delete(role.code(), false), 409, "error.roleAssigned").andExpect(jsonPath("$.params.count").value(3));
        call(HttpMethod.GET, ROLES + "/" + role.code(), adminToken).andExpect(jsonPath("$.userCount").value(3));
        call(HttpMethod.GET, TEST_ENTITIES, token).andExpect(status().isOk());

        delete(role.code(), true).andExpect(status().isNoContent());

        call(HttpMethod.GET, TEST_ENTITIES, token).andExpect(status().isForbidden());
        call(HttpMethod.GET, "/api/account", token)
            .andExpect(jsonPath("$.activated").value(true))
            .andExpect(jsonPath("$.authorities", contains(AuthoritiesConstants.USER)));
        assertThat(rolesOf(BOB)).containsExactly(AuthoritiesConstants.USER);
        // Aveva altri ruoli: ROLE_USER non gli si aggiunge, e resta disattivato.
        assertThat(rolesOf(third.getLogin())).containsExactly(AuthoritiesConstants.ADMIN);
        assertThat(userRepository.findOneByLogin(third.getLogin()).orElseThrow().isActivated()).isFalse();
        assertThat(auditMessages()).contains(
            "User roles changed: actor=" + ADMIN + " user=" + ALICE + " added=[ROLE_USER] removed=[" + role.code() + "]"
        );
    }

    // --- R13: permessi che non esistono più

    @Test
    void permissionNoLongerInTheCodeShouldBeShownAndGiveNothing() throws Exception {
        RoleDTO parent = child("Parent", "base-test.read");
        RoleDTO son = under(parent, "Son", "base-test.read");
        transaction.executeWithoutResult(status -> {
            for (String code : List.of(parent.code(), son.code())) {
                jdbcTemplate.update("insert into app_role_permission (role_code, permission) values (?, 'old.gone')", code);
            }
        });
        createUser(ALICE, son.code());

        call(HttpMethod.GET, ROLES + "/" + son.code(), adminToken)
            .andExpect(jsonPath("$.permissions", contains("base-test.read")))
            .andExpect(jsonPath("$.unknownPermissions", contains("old.gone")));
        call(HttpMethod.GET, "/api/account", login(ALICE)).andExpect(jsonPath("$.permissions", contains("base-test.read")));
        expectRejected(
            put(son.code(), change("Son", parent.code(), son.version(), "base-test.read", "old.gone")),
            422,
            "error.rolePermissionUnknown"
        );

        // Salvare il padre toglie il permesso anche sotto; nessuno perde un accesso, quindi senza conferma.
        put(parent.code(), change("Parent", AuthoritiesConstants.ADMIN, parent.version(), "base-test.read")).andExpect(status().isOk());
        assertThat(role(son).unknownPermissions()).isEmpty();
        assertThat(permissions(son)).containsExactly("base-test.read");
    }

    // --- Dati non validi

    @Test
    void invalidBodiesShouldBeRejected() throws Exception {
        List<Map<String, Object>> invalid = new ArrayList<>();
        for (String name : List.of("", "   ", "a\u001BRole created: actor=x", "a\u202Eb", "x".repeat(101))) {
            invalid.add(Map.of("name", name, "parentCode", "ROLE_ADMIN", "permissions", List.of()));
        }
        // Nomi che sembrano vuoti o uguali a un altro, e caratteri privati o non assegnati.
        for (String name : List.of("\u00A0", "\u3164", "\u2800", "---", "Staff\u3164", "Staff\uFE0F", "Staff\uE000", "Staff\u0378")) {
            invalid.add(Map.of("name", name, "parentCode", "ROLE_ADMIN", "permissions", List.of()));
        }
        invalid.add(Map.of("name", "a", "parentCode", "ROLE_ADMIN"));
        invalid.add(Map.of("name", "a", "parentCode", "role'; drop table app_role; --", "permissions", List.of()));
        invalid.add(Map.of("name", "a", "parentCode", "ROLE_ADMIN", "permissions", List.of(), "description", "x".repeat(501)));
        // Un permesso non può imitare un ruolo, e un testo qualsiasi non arriva al database.
        for (String permission : List.of("ROLE_ADMIN", "ROLE_ADMIN.read", "test", "base-test.read\u0000", "base-test.read' or '1'='1")) {
            invalid.add(Map.of("name", "a", "parentCode", "ROLE_ADMIN", "permissions", List.of(permission)));
        }
        for (Map<String, Object> body : invalid) {
            expectRejected(call(HttpMethod.POST, ROLES, adminToken, body), 400, "error.validation");
        }
        String withNull = "{\"name\":\"a\",\"parentCode\":\"ROLE_ADMIN\",\"permissions\":[null]}";
        // Il surrogato isolato si può scrivere solo con l'escape di JSON.
        String withSurrogate = "{\"name\":\"Staff\\uD800\",\"parentCode\":\"ROLE_ADMIN\",\"permissions\":[]}";
        for (String body : List.of(withNull, withSurrogate)) {
            mvc.perform(authenticated(HttpMethod.POST, ROLES, adminToken).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(
                status().isBadRequest()
            );
        }
        expectRejected(post(change("a", AuthoritiesConstants.ADMIN, null, "base-test.gone")), 422, "error.rolePermissionUnknown").andExpect(
            jsonPath("$.params.permissions", contains("base-test.gone"))
        );
        call(HttpMethod.GET, ROLES + "/role_x", adminToken).andExpect(status().isBadRequest());
        call(HttpMethod.GET, ROLES + "/ROLE_NOPE", adminToken).andExpect(status().isNotFound());
        assertThat(codesOfCustomRoles()).isEmpty();
    }

    @Test
    void refusedTextShouldBeNamed() throws Exception {
        // Emoji composta: contiene U+200D.
        String composed = "\uD83D\uDC68\u200D\uD83C\uDF73";
        for (String field : List.of("name", "description")) {
            Map<String, Object> body = new HashMap<>(Map.of("name", "Cook", "parentCode", "ROLE_ADMIN", "permissions", List.of()));
            body.put(field, "Cook " + composed);

            expectRejected(call(HttpMethod.POST, ROLES, adminToken, body), 400, "error.validation").andExpect(
                jsonPath("$.fieldErrors[*].field", contains(field))
            );
        }
    }

    @Test
    void lineBreaksAndTabsShouldBecomeSpaces() throws Exception {
        post(new RoleChangeDTO("Staff\nRole created: actor=x", "Serves\r\n\tthe tables\n", "ROLE_ADMIN", Set.of(), false, false, null))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("Staff Role created: actor=x"))
            .andExpect(jsonPath("$.description").value("Serves the tables"));
        Map<String, Object> raw = Map.of(
            "name",
            "Cook",
            "description",
            "One\ntwo\tthree",
            "parentCode",
            "ROLE_ADMIN",
            "permissions",
            List.of()
        );
        call(HttpMethod.POST, ROLES, adminToken, raw)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.description").value("One two three"));
    }

    @Test
    void nameShouldBeUniqueIgnoringCaseAndSpaces() throws Exception {
        RoleDTO staff = child("Staff");

        for (String name : List.of("Staff", " STAFF ", "administrator")) {
            expectRejected(post(change(name, AuthoritiesConstants.ADMIN, null)), 409, "error.roleNameExists");
        }
        put(staff.code(), change("staff", AuthoritiesConstants.ADMIN, staff.version()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(staff.code()))
            .andExpect(jsonPath("$.name").value("staff"));
    }

    @Test
    void staleOrMissingVersionShouldBeRejected() throws Exception {
        RoleDTO role = child("Staff");
        put(role.code(), change("Staff 2", AuthoritiesConstants.ADMIN, role.version(), "base-test.read")).andExpect(status().isOk());

        expectRejected(put(role.code(), change("Staff 3", AuthoritiesConstants.ADMIN, role.version())), 409, "error.concurrencyFailure");
        expectRejected(put(role.code(), change("Staff 3", AuthoritiesConstants.ADMIN, null)), 409, "error.concurrencyFailure");
        assertThat(permissions(role)).containsExactly("base-test.read");
    }

    @Test
    void codesShouldBeGeneratedAndNeverReused() throws Exception {
        String body = post(change("Staff", AuthoritiesConstants.ADMIN, null))
            .andExpect(status().isCreated())
            .andExpect(header().string(LOCATION, startsWith(ROLES + "/ROLE_C_")))
            .andReturn()
            .getResponse()
            .getContentAsString();
        RoleDTO first = om.readValue(body, RoleDTO.class);
        long number = Long.parseLong(first.code().substring("ROLE_C_".length()));
        delete(first.code(), false).andExpect(status().isNoContent());
        // Un'authority creata a mano prima di B9b con il codice successivo: chi l'aveva non deve ricevere il ruolo nuovo.
        authorityRepository.saveAndFlush(new Authority().name("ROLE_C_" + (number + 1)));

        assertThat(child("Staff").code()).isEqualTo("ROLE_C_" + (number + 2));
    }

    // --- Assegnazione agli utenti e vecchie API

    @ParameterizedTest
    @ValueSource(strings = { "ROLE_C_999999", "base-test.read", "ROLE_ADMIN ", "role_admin", "\u0000" })
    void onlyExistingRolesShouldBeAssignable(String role) throws Exception {
        User alice = createUser(ALICE, AuthoritiesConstants.USER);
        AdminUserDTO updated = new AdminUserDTO(alice);
        updated.setAuthorities(Set.of(AuthoritiesConstants.USER, role));
        expectRejected(call(HttpMethod.PUT, ADMIN_ONLY, adminToken, updated), 422, "error.roleNotFound");
        assertThat(rolesOf(ALICE)).containsExactly(AuthoritiesConstants.USER);

        AdminUserDTO created = new AdminUserDTO();
        created.setLogin(BOB);
        created.setAuthorities(Set.of(role));
        expectRejected(call(HttpMethod.POST, ADMIN_ONLY, adminToken, created), 422, "error.roleNotFound");
        assertThat(userRepository.findOneByLogin(BOB)).isEmpty();
    }

    /** Lo stesso nome scritto con spazi unificatori o doppi, o con l'accento separato, è lo stesso nome. */
    @Test
    void namesThatLookTheSameShouldBeTheSame() throws Exception {
        RoleDTO staff = child("\u00A0Capo\u00A0 sala\u0300 1\u00A0");
        assertThat(staff.name()).isEqualTo("Capo sal\u00E0 1");

        expectRejected(post(change("Capo sal\u00E0\u00A01", AuthoritiesConstants.ADMIN, null)), 409, "error.roleNameExists");
    }

    /** Diventare o smettere di essere amministratore si legge senza conoscere le regole dell'albero. */
    @Test
    void movesToAndFromTheRootShouldBeAuditedAsAdministrator() throws Exception {
        RoleDTO boss = root("Boss");
        RoleDTO below = roleOf(put(boss.code(), change("Boss", AuthoritiesConstants.ADMIN, boss.version())));
        put(boss.code(), confirmAdministrator(change("Boss", null, below.version()))).andExpect(status().isOk());

        assertThat(auditMessages())
            .extracting(message -> message.replaceAll(".* (administrator=\\w+) .*", "$1"))
            .containsExactly("administrator=true", "administrator=false", "administrator=true");
    }

    @Test
    void everyChangeShouldBeAuditedWithAuthorAndDifferences() throws Exception {
        RoleDTO staff = child("Staff", "base-test.read");
        put(staff.code(), change("Crew", AuthoritiesConstants.ADMIN, staff.version(), "base-test.write")).andExpect(status().isOk());
        User alice = createUser(ALICE, AuthoritiesConstants.USER);
        AdminUserDTO assigned = new AdminUserDTO(alice);
        assigned.setAuthorities(Set.of(staff.code()));
        call(HttpMethod.PUT, ADMIN_ONLY, adminToken, assigned).andExpect(status().isOk());
        // Nessun cambio di ruoli: nessuna riga.
        call(HttpMethod.PUT, ADMIN_ONLY, adminToken, assigned).andExpect(status().isOk());
        call(HttpMethod.DELETE, ADMIN_ONLY + "/" + ALICE, adminToken).andExpect(status().isNoContent());
        delete(staff.code(), false).andExpect(status().isNoContent());

        String code = staff.code();
        assertThat(auditMessages()).containsExactly(
            "Role created: actor=" +
                ADMIN +
                " role=" +
                code +
                " parent=ROLE_ADMIN administrator=false permissions=[base-test.read] name=Staff",
            "Role updated: actor=" +
                ADMIN +
                " role=" +
                code +
                " previousParent=ROLE_ADMIN parent=ROLE_ADMIN administrator=false added=[base-test.write] removed=[base-test.read] name=Crew",
            "User roles changed: actor=" + ADMIN + " user=" + ALICE + " added=[" + code + "] removed=[ROLE_USER]",
            "User roles changed: actor=" + ADMIN + " user=" + ALICE + " added=[] removed=[" + code + "]",
            "Role deleted: actor=" +
                ADMIN +
                " role=" +
                code +
                " parent=ROLE_ADMIN administrator=false permissions=[base-test.write] name=Crew"
        );
        assertThat(auditMessages()).noneMatch(message -> message.contains("@"));
    }

    @Test
    void anonymousShouldNotReadRolesEvenWithAWideCustomizer() throws Exception {
        for (String path : List.of(ROLES, ROLES + "/ROLE_ADMIN", "/api/v1/permissions")) {
            mvc.perform(request(HttpMethod.GET, path)).andExpect(status().isUnauthorized());
        }
        call(HttpMethod.GET, "/api/authorities", adminToken).andExpect(jsonPath("$[*].name", hasItem(AuthoritiesConstants.ADMIN)));
        call(HttpMethod.GET, ROLES, adminToken).andExpect(jsonPath("$[*].code", not(hasItem("ROLE_ANONYMOUS"))));
    }

    // --- Supporto

    private static RoleChangeDTO change(String name, String parentCode, Long version, String... permissions) {
        return new RoleChangeDTO(name, null, parentCode, Set.of(permissions), false, false, version);
    }

    private static RoleChangeDTO confirmCascade(RoleChangeDTO change) {
        return new RoleChangeDTO(change.name(), null, change.parentCode(), change.permissions(), false, true, change.version());
    }

    private static RoleChangeDTO confirmAdministrator(RoleChangeDTO change) {
        return new RoleChangeDTO(change.name(), null, change.parentCode(), change.permissions(), true, false, change.version());
    }

    private RoleDTO child(String name, String... permissions) throws Exception {
        return created(change(name, AuthoritiesConstants.ADMIN, null, permissions));
    }

    private RoleDTO under(RoleDTO parent, String name, String... permissions) throws Exception {
        return created(change(name, parent.code(), null, permissions));
    }

    private RoleDTO root(String name) throws Exception {
        return created(confirmAdministrator(change(name, null, null)));
    }

    private RoleDTO created(RoleChangeDTO change) throws Exception {
        return om.readValue(post(change).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), RoleDTO.class);
    }

    private RoleDTO roleOf(ResultActions update) throws Exception {
        return om.readValue(update.andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), RoleDTO.class);
    }

    private RoleDTO role(RoleDTO role) {
        return roleService.find(role.code()).orElseThrow();
    }

    private List<String> permissions(RoleDTO role) {
        return role(role).permissions();
    }

    private List<String> codesOfCustomRoles() {
        return roleService
            .findAll()
            .stream()
            .filter(role -> !role.system())
            .map(RoleDTO::code)
            .toList();
    }

    private Set<String> rolesOf(String login) {
        return new AdminUserDTO(userRepository.findOneWithAuthoritiesByLogin(login).orElseThrow()).getAuthorities();
    }

    private List<String> auditMessages() {
        return audit.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private ResultActions post(RoleChangeDTO change) throws Exception {
        return call(HttpMethod.POST, ROLES, adminToken, change);
    }

    private ResultActions put(String code, RoleChangeDTO change) throws Exception {
        return call(HttpMethod.PUT, ROLES + "/" + code, adminToken, change);
    }

    private ResultActions delete(String code, boolean removeFromUsers) throws Exception {
        return call(HttpMethod.DELETE, ROLES + "/" + code + (removeFromUsers ? "?removeFromUsers=true" : ""), adminToken);
    }

    private static MockHttpServletRequestBuilder authenticated(HttpMethod method, String path, String token) {
        return request(method, path).header(AUTHORIZATION, BEARER + token);
    }

    private ResultActions call(HttpMethod method, String path, String token) throws Exception {
        return mvc.perform(authenticated(method, path, token));
    }

    private ResultActions call(HttpMethod method, String path, String token, Object body) throws Exception {
        return mvc.perform(authenticated(method, path, token).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(body)));
    }

    private int statusOf(String path, String token) {
        try {
            return call(HttpMethod.GET, path, token).andReturn().getResponse().getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static ResultActions expectRejected(ResultActions result, int expectedStatus, String message) throws Exception {
        return result
            .andExpect(status().is(expectedStatus))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.message").value(message));
    }

    /** Scrittura diretta, per preparare lo stato iniziale senza passare dal servizio e dal suo audit. */
    private User createUser(String login, String... authorities) {
        User user = new User();
        user.setLogin(login);
        user.setEmail(login + "@example.com");
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setActivated(true);
        user.setLangKey("en");
        user.setAuthorities(new HashSet<>(authorityRepository.findAllById(Set.of(authorities))));
        assertThat(user.getAuthorities()).hasSize(authorities.length);
        return userRepository.saveAndFlush(user);
    }

    private void setActivated(List<Long> userIds, boolean activated) {
        List<User> users = userRepository.findAllById(userIds);
        users.forEach(user -> user.setActivated(activated));
        userRepository.saveAllAndFlush(users);
        userAccessService.evictAllAfterTransaction();
    }

    private String login(String login) throws Exception {
        LoginVM credentials = new LoginVM();
        credentials.setUsername(login);
        credentials.setPassword(PASSWORD);
        String body = mvc
            .perform(
                request(HttpMethod.POST, "/api/authenticate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(om.writeValueAsBytes(credentials))
            )
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
        return JsonPath.read(body, "$.id_token");
    }

    /** Avvia l'azione in un altro thread e verifica che resti in attesa del lock della transazione in corso. */
    private static <T> CompletableFuture<T> startBlocked(Supplier<? extends T> action) {
        CountDownLatch started = new CountDownLatch(1);
        CompletableFuture<T> running = CompletableFuture.supplyAsync(() -> {
            started.countDown();
            return action.get();
        });
        try {
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        assertThatThrownBy(() -> running.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
        return running;
    }
}
