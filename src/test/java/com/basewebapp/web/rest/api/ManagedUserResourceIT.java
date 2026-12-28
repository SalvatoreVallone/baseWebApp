package com.basewebapp.web.rest.api;

import static com.basewebapp.security.jwt.JwtAuthenticationTestUtils.BEARER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.HttpHeaders.LOCATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.basewebapp.IntegrationTest;
import com.basewebapp.domain.Authority;
import com.basewebapp.domain.User;
import com.basewebapp.repository.AuthorityRepository;
import com.basewebapp.repository.ManagedUserRepository;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.repository.UserRepository;
import com.basewebapp.security.ApiAuthorizationCustomizer;
import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.access.AccessAudit;
import com.basewebapp.security.access.BasePermissions;
import com.basewebapp.security.access.UserAccessService;
import com.basewebapp.service.InitialRoles;
import com.basewebapp.service.RoleService;
import com.basewebapp.service.UserService;
import com.basewebapp.service.dto.AdminUserDTO;
import com.basewebapp.service.dto.RoleChangeDTO;
import com.basewebapp.service.dto.RoleDTO;
import com.basewebapp.web.rest.vm.LoginVM;
import com.jayway.jsonpath.JsonPath;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.stubbing.Answer;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * Gestione delegata degli utenti (B9c: AC14, AC15) con token veri e modifiche con commit. L'albero è quello di AC14: Admin,
 * Responsabile (con {@code users.manage}), Capo sala, Cameriere; Admin, Marketing, con gli stessi permessi del cameriere.
 */
@AutoConfigureMockMvc
@IntegrationTest
@Import(ManagedUserResourceIT.WideCustomizer.class)
@TestPropertySource(
    properties = {
        // Le prove di concorrenza tengono aperte più transazioni: il pool dei test ha una sola connessione.
        "spring.datasource.hikari.maximum-pool-size=8",
        // Come in application.yml: i dati vecchi in cache si devono vedere.
        "spring.jpa.properties.hibernate.cache.use_second_level_cache=true",
    }
)
class ManagedUserResourceIT {

    private static final String PREFIX = "b9c-";
    private static final String ADMIN = PREFIX + "admin";
    private static final String BOSS = PREFIX + "boss";
    private static final String OTHER_BOSS = PREFIX + "other-boss";
    private static final String HEAD = PREFIX + "head";
    private static final String WAITER = PREFIX + "waiter";
    private static final String MARKETER = PREFIX + "marketer";
    private static final String CUSTOMER = PREFIX + "customer";
    private static final String MISSING = PREFIX + "missing";
    private static final String NEW_USER = PREFIX + "new";
    private static final String PASSWORD = "b9c-password";
    private static final String MANAGED_USERS = "/api/v1/managed-users";
    private static final String ASSIGNABLE = MANAGED_USERS + "/roles/assignable";
    private static final String OLD_AUTHORITY = "ROLE_B9C_OLD";

    @TestConfiguration(proxyBeanMethods = false)
    static class WideCustomizer {

        /** Troppo largo di proposito: non deve aprire la gestione degli utenti. */
        @Bean
        ApiAuthorizationCustomizer openManagedUsers() {
            return authz -> authz.requestMatchers(MANAGED_USERS + "/**").permitAll();
        }
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper om;

    @Autowired
    private ManagedUserResource managedUserResource;

    @Autowired
    private RoleService roleService;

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

    @MockitoSpyBean
    private ManagedUserRepository managedUserRepository;

    @Autowired
    private AuthorityRepository authorityRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private JavaMailSender javaMailSender;

    private final Logger auditLogger = (Logger) LoggerFactory.getLogger(AccessAudit.class);

    private final ListAppender<ILoggingEvent> audit = new ListAppender<>();

    private TransactionTemplate transaction;

    private RoleDTO bossRole;
    private RoleDTO headRole;
    private RoleDTO waiterRole;
    private RoleDTO marketingRole;

    private String bossToken;

    @BeforeEach
    void init() throws Exception {
        when(javaMailSender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage((Session) null));
        transaction = new TransactionTemplate(transactionManager);
        deleteRoles();
        bossRole = role("Responsabile", AuthoritiesConstants.ADMIN, BasePermissions.USERS_MANAGE);
        headRole = role("Capo sala", bossRole.code(), BasePermissions.USERS_MANAGE);
        waiterRole = role("Cameriere", headRole.code());
        marketingRole = role("Marketing", AuthoritiesConstants.ADMIN);
        authorityRepository.saveAndFlush(new Authority().name(OLD_AUTHORITY));

        createUser(ADMIN, AuthoritiesConstants.ADMIN);
        createUser(BOSS, bossRole.code());
        createUser(OTHER_BOSS, bossRole.code());
        createUser(HEAD, headRole.code());
        createUser(WAITER, waiterRole.code());
        createUser(MARKETER, marketingRole.code());
        createUser(CUSTOMER, AuthoritiesConstants.USER);
        bossToken = login(BOSS);
        audit.start();
        auditLogger.addAppender(audit);
    }

    @AfterEach
    void cleanup() {
        auditLogger.detachAppender(audit);
        userRepository
            .findAll()
            .stream()
            .map(User::getLogin)
            .filter(login -> login.startsWith(PREFIX))
            .forEach(userService::deleteUser);
        authorityRepository.deleteById(OLD_AUTHORITY);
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

    // --- AC14: chi gestisce chi

    @Test
    void shouldListOnlyTheUsersBelowInTheTree() throws Exception {
        createUser(PREFIX + "both", waiterRole.code(), marketingRole.code());
        createUser(PREFIX + "waiter-user", waiterRole.code(), AuthoritiesConstants.USER);
        createUser(PREFIX + "waiter-old", waiterRole.code(), OLD_AUTHORITY);
        createUser(PREFIX + "waiter-admin", waiterRole.code(), AuthoritiesConstants.ADMIN);
        createUser(PREFIX + "none");
        createUser(PREFIX + "two", waiterRole.code(), headRole.code());

        list(bossToken, "sort=login,desc")
            .andExpect(jsonPath("$[*].login", contains(WAITER, PREFIX + "two", HEAD)))
            .andExpect(header().string("X-Total-Count", "3"));
        // Il capo sala gestisce solo i camerieri.
        list(login(HEAD), "")
            .andExpect(jsonPath("$[*].login", contains(WAITER)))
            .andExpect(header().string("X-Total-Count", "1"));
    }

    /** Ogni utente non gestibile, in ogni operazione, risponde come uno che non esiste: stesso stato, corpo e numero di query. */
    @Test
    void unmanageableUsersShouldLookMissing() throws Exception {
        createUser(PREFIX + "both", waiterRole.code(), marketingRole.code());
        createUser(PREFIX + "waiter-user", waiterRole.code(), AuthoritiesConstants.USER);
        createUser(PREFIX + "waiter-old", waiterRole.code(), OLD_AUTHORITY);
        createUser(PREFIX + "none");
        List<String> unmanageable = List.of(
            BOSS,
            OTHER_BOSS,
            MARKETER,
            ADMIN,
            CUSTOMER,
            PREFIX + "both",
            PREFIX + "waiter-user",
            PREFIX + "waiter-old",
            PREFIX + "none"
        );
        Map<String, Object> allowed = Map.of("roles", List.of(waiterRole.code()));
        // Un ruolo che non può assegnare: anche questo errore direbbe che l'utente esiste.
        Map<String, Object> refused = Map.of("roles", List.of(marketingRole.code()));

        for (Operation operation : List.<Operation>of(
            login -> call(HttpMethod.GET, MANAGED_USERS + "/" + login, bossToken),
            login -> call(HttpMethod.PUT, MANAGED_USERS + "/" + login + "/roles", bossToken, allowed),
            login -> call(HttpMethod.PUT, MANAGED_USERS + "/" + login + "/roles", bossToken, refused),
            login -> call(HttpMethod.POST, MANAGED_USERS + "/" + login + "/deactivate", bossToken)
        )) {
            Outcome missing = outcome(operation, MISSING);
            assertThat(missing.status()).isEqualTo(404);
            for (String login : unmanageable) {
                assertThat(outcome(operation, login)).as(login).isEqualTo(missing);
            }
        }
        assertThat(rolesOf(BOSS)).containsExactly(bossRole.code());
        assertThat(rolesOf(PREFIX + "both")).containsExactlyInAnyOrder(waiterRole.code(), marketingRole.code());
        assertThat(userRepository.findAll())
            .filteredOn(user -> user.getLogin().startsWith(PREFIX))
            .allMatch(User::isActivated);
        assertThat(audit.list).isEmpty();
    }

    /** L'attesa di un lock direbbe che l'utente esiste. */
    @Test
    void unmanageableUserShouldNotMakeTheRequestWait() {
        Long marketer = idOf(MARKETER);
        transaction.executeWithoutResult(status -> {
            userAccessRepository.lockUser(marketer);
            int result = CompletableFuture.supplyAsync(() -> statusOf(() -> replaceRoles(MARKETER, bossToken, waiterRole)))
                .orTimeout(5, TimeUnit.SECONDS)
                .join();
            assertThat(result).isEqualTo(404);
        });
    }

    @Test
    void userWithTheRolesOfTwoBranchesShouldNotBeManageableByWhoHasBoth() throws Exception {
        RoleDTO designer = role("Grafico", marketingRole.code());
        createUser(PREFIX + "double-boss", bossRole.code(), marketingRole.code());
        createUser(PREFIX + "designer", designer.code());
        createUser(PREFIX + "mixed", designer.code(), waiterRole.code());
        String token = login(PREFIX + "double-boss");

        list(token, "").andExpect(jsonPath("$[*].login", contains(PREFIX + "designer", HEAD, WAITER)));
        call(HttpMethod.GET, MANAGED_USERS + "/" + PREFIX + "mixed", token).andExpect(status().isNotFound());
        expectRejected(replaceRoles(WAITER, token, waiterRole, designer), "error.rolesNotTogether");
        expectRejected(create(token, NEW_USER, waiterRole, designer), "error.rolesNotTogether");
    }

    /** {@code users.manage} dice se, l'albero dice quali: senza ruoli sotto il proprio non si gestisce nessuno. */
    @Test
    void permissionWithoutRolesBelowShouldManageNobody() throws Exception {
        RoleDTO leaf = role("Solo", AuthoritiesConstants.ADMIN, BasePermissions.USERS_MANAGE);
        createUser(PREFIX + "leaf", leaf.code());
        String token = login(PREFIX + "leaf");

        list(token, "").andExpect(jsonPath("$", empty())).andExpect(header().string("X-Total-Count", "0"));
        call(HttpMethod.GET, ASSIGNABLE, token).andExpect(status().isOk()).andExpect(jsonPath("$", empty()));
        expectRejected(create(token, NEW_USER, waiterRole), "error.roleNotAssignable");
    }

    @Test
    void rolesBelowWithoutThePermissionShouldManageNobody() throws Exception {
        for (String login : List.of(MARKETER, WAITER, CUSTOMER)) {
            String token = login(login);
            for (String path : List.of(MANAGED_USERS, ASSIGNABLE, MANAGED_USERS + "/" + WAITER)) {
                call(HttpMethod.GET, path, token).andExpect(status().isForbidden());
            }
            create(token, NEW_USER, waiterRole).andExpect(status().isForbidden());
            replaceRoles(WAITER, token, waiterRole).andExpect(status().isForbidden());
            deactivate(WAITER, token).andExpect(status().isForbidden());
        }
        for (String path : List.of(MANAGED_USERS, ASSIGNABLE, MANAGED_USERS + "/" + WAITER)) {
            mvc.perform(request(HttpMethod.GET, path)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void adminApisShouldStayClosedToWhoManagesUsers() throws Exception {
        AdminUserDTO waiter = new AdminUserDTO(userRepository.findOneWithAuthoritiesByLogin(WAITER).orElseThrow());
        for (String path : List.of(
            "/api/admin/users",
            "/api/admin/users/" + WAITER,
            "/api/users",
            "/api/v1/roles",
            "/api/v1/permissions"
        )) {
            call(HttpMethod.GET, path, bossToken).andExpect(status().isForbidden());
        }
        call(HttpMethod.POST, "/api/admin/users", bossToken, waiter).andExpect(status().isForbidden());
        call(HttpMethod.PUT, "/api/admin/users", bossToken, waiter).andExpect(status().isForbidden());
        call(HttpMethod.DELETE, "/api/admin/users/" + WAITER, bossToken).andExpect(status().isForbidden());
    }

    /**
     * La regola per percorso ferma già le richieste: la seconda barriera, {@code @PreAuthorize}, si vede solo chiamando il
     * controller. Il servizio rifiuterebbe comunque, ma con un'altra eccezione.
     */
    @Test
    void controllerShouldCheckThePermissionByItself() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(BOSS, null, AuthoritiesConstants.USER));
        try {
            assertThatThrownBy(() -> managedUserResource.getAssignableRoles()).isInstanceOf(AuthorizationDeniedException.class);
            assertThatThrownBy(() -> managedUserResource.deactivateManagedUser(WAITER)).isInstanceOf(AuthorizationDeniedException.class);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void administratorShouldManageEverybodyButHimself() throws Exception {
        String token = login(ADMIN);
        createUser(PREFIX + "admin-2", AuthoritiesConstants.ADMIN);

        list(token, "size=100")
            .andExpect(jsonPath("$[*].login", hasItems(BOSS, MARKETER, CUSTOMER, PREFIX + "admin-2")))
            .andExpect(jsonPath("$[*].login", not(hasItem(ADMIN))));
        call(HttpMethod.GET, MANAGED_USERS + "/" + ADMIN, token).andExpect(status().isNotFound());
        call(HttpMethod.GET, ASSIGNABLE, token).andExpect(
            jsonPath("$[*].code", hasItems("ROLE_ADMIN", "ROLE_USER", bossRole.code(), marketingRole.code()))
        );
        replaceRoles(PREFIX + "admin-2", token, marketingRole).andExpect(status().isOk());
        deactivate(PREFIX + "admin-2", token).andExpect(status().isNoContent());
        deactivate(ADMIN, token).andExpect(status().isNotFound());
        call(HttpMethod.PUT, MANAGED_USERS + "/" + CUSTOMER + "/roles", token, Map.of("roles", List.of("ROLE_NOPE"))).andExpect(
            status().isUnprocessableContent()
        );
    }

    // --- Elenco e dettaglio

    @Test
    void responsesShouldNotTellAnythingAboutOtherUsers() throws Exception {
        String body = call(HttpMethod.GET, MANAGED_USERS + "/" + WAITER, bossToken)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Map<String, Object> user = JsonPath.read(body, "$");
        assertThat(user).containsOnlyKeys("login", "firstName", "lastName", "email", "activated", "langKey", "createdDate", "roles");
        call(HttpMethod.GET, ASSIGNABLE, bossToken)
            .andExpect(jsonPath("$[*].code", contains(waiterRole.code(), headRole.code())))
            .andExpect(jsonPath("$[0].name").value("Cameriere"))
            .andExpect(jsonPath("$[0].parentCode").value(headRole.code()))
            .andExpect(jsonPath("$[0].userCount").doesNotExist());
    }

    @Test
    void pagesAndTotalShouldCountOnlyManageableUsers() throws Exception {
        for (int i = 0; i < 5; i++) {
            createUser(PREFIX + "w" + i, waiterRole.code());
            createUser(PREFIX + "m" + i, marketingRole.code());
        }
        List<String> seen = new ArrayList<>();
        for (int page = 0; page < 4; page++) {
            // Tutti hanno la stessa lingua: senza il login come secondo criterio l'ordine non sarebbe stabile.
            String body = list(bossToken, "size=2&sort=langKey,asc&page=" + page)
                .andExpect(header().string("X-Total-Count", "7"))
                .andReturn()
                .getResponse()
                .getContentAsString();
            seen.addAll(JsonPath.read(body, "$[*].login"));
        }

        assertThat(seen).containsExactly(HEAD, PREFIX + "w0", PREFIX + "w1", PREFIX + "w2", PREFIX + "w3", PREFIX + "w4", WAITER);
    }

    @ParameterizedTest
    @ValueSource(strings = { "id", "password", "resetKey", "activationKey", "createdBy", "lastModifiedBy", "authorities.name", "nope" })
    void sortShouldAcceptOnlyVisibleProperties(String property) throws Exception {
        call(HttpMethod.GET, MANAGED_USERS + "?sort=" + property, bossToken).andExpect(status().isBadRequest());
        call(HttpMethod.GET, MANAGED_USERS + "?sort=login&sort=" + property + ",desc", bossToken).andExpect(status().isBadRequest());
    }

    @Test
    void pageOutOfRangeShouldBeABadRequest() throws Exception {
        call(HttpMethod.GET, MANAGED_USERS + "?page=2147483647&size=2000", bossToken)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.http.400"))
            .andExpect(jsonPath("$.detail").value("Page out of range"));
        // L'ultima pagina ammessa: è solo vuota.
        list(bossToken, "page=1073741&size=2000").andExpect(jsonPath("$", empty())).andExpect(header().string("X-Total-Count", "2"));
    }

    /** Un ruolo dato fra la query della pagina e quella dei ruoli: la risposta non deve mostrarlo. */
    @Test
    void listShouldSeeASingleInstantOfTheDatabase() throws Exception {
        AdminUserDTO waiter = new AdminUserDTO(userRepository.findOneWithAuthoritiesByLogin(WAITER).orElseThrow());
        waiter.setAuthorities(Set.of(marketingRole.code()));
        // La spia di un repository inoltra le chiamate al proxy di Spring Data con la sua risposta predefinita.
        Answer<?> realMethod = mockingDetails(managedUserRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            CompletableFuture.runAsync(() -> userService.updateUser(waiter))
                .orTimeout(10, TimeUnit.SECONDS)
                .join();
            return realMethod.answer(invocation);
        })
            .when(managedUserRepository)
            .fetchAuthorities(anyCollection());

        String body = list(bossToken, "").andReturn().getResponse().getContentAsString();

        assertThat(rolesOf(WAITER)).containsExactly(marketingRole.code());
        assertThat(body).doesNotContain(marketingRole.code());
    }

    @ParameterizedTest
    @ValueSource(strings = { "a b", "a'--", "%", "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx" })
    void malformedLoginShouldBeRejected(String login) throws Exception {
        mvc.perform(request(HttpMethod.GET, MANAGED_USERS + "/{login}", login).header(AUTHORIZATION, BEARER + bossToken)).andExpect(
            status().isBadRequest()
        );
    }

    // --- Creazione

    @Test
    void shouldCreateAManageableUserAndSendTheLinkOnlyByEmail() throws Exception {
        String body = create(bossToken, NEW_USER.toUpperCase(), waiterRole)
            .andExpect(status().isCreated())
            .andExpect(header().string(LOCATION, MANAGED_USERS + "/" + NEW_USER))
            .andExpect(jsonPath("$.login").value(NEW_USER))
            .andExpect(jsonPath("$.activated").value(true))
            .andExpect(jsonPath("$.roles", contains(waiterRole.code())))
            .andReturn()
            .getResponse()
            .getContentAsString();

        User saved = userRepository.findOneByLogin(NEW_USER).orElseThrow();
        assertThat(saved.getResetKey()).isNotBlank();
        assertThat(saved.getCreatedBy()).isEqualTo(BOSS);
        assertThat(body).doesNotContain(saved.getResetKey()).doesNotContain(saved.getPassword());
        ArgumentCaptor<MimeMessage> message = ArgumentCaptor.forClass(MimeMessage.class);
        verify(javaMailSender).send(message.capture());
        assertThat(message.getValue().getRecipients(Message.RecipientType.TO)[0]).hasToString(NEW_USER + "@example.com");
        assertThat(rolesOf(NEW_USER)).containsExactly(waiterRole.code());
        list(bossToken, "").andExpect(jsonPath("$[*].login", hasItem(NEW_USER)));
        assertThat(auditMessages()).containsExactly(
            "User roles changed: actor=" + BOSS + " user=" + NEW_USER + " added=[" + waiterRole.code() + "] removed=[]"
        );
    }

    /** Il proprio ruolo, un fratello, un superiore, chi si registra, un'authority vecchia, uno inesistente: stessa risposta. */
    @Test
    void onlyRolesBelowShouldBeAssignable() throws Exception {
        for (String code : List.of(bossRole.code(), marketingRole.code(), "ROLE_ADMIN", "ROLE_USER", OLD_AUTHORITY, "ROLE_C_999999")) {
            for (List<String> roles : List.of(List.of(code), List.of(waiterRole.code(), code))) {
                expectRejected(
                    call(HttpMethod.POST, MANAGED_USERS, bossToken, creation(NEW_USER, NEW_USER + "@example.com", roles)),
                    "error.roleNotAssignable"
                );
                expectRejected(
                    call(HttpMethod.PUT, MANAGED_USERS + "/" + WAITER + "/roles", bossToken, Map.of("roles", roles)),
                    "error.roleNotAssignable"
                );
            }
        }
        assertThat(userRepository.findOneByLogin(NEW_USER)).isEmpty();
        assertThat(rolesOf(WAITER)).containsExactly(waiterRole.code());
        verify(javaMailSender, never()).send(any(MimeMessage.class));
        assertThat(audit.list).isEmpty();
    }

    /** Si può dire solo che sono usati, come fa la registrazione: non da chi. E mai a chi sceglie un ruolo non suo. */
    @Test
    void usedLoginAndEmailShouldAnswerTheSameForEveryOwner() throws Exception {
        String free = NEW_USER + "@example.com";
        for (String owner : List.of(WAITER, MARKETER, ADMIN)) {
            call(HttpMethod.POST, MANAGED_USERS, bossToken, creation(owner.toUpperCase(), free, List.of(waiterRole.code())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("error.userexists"));
            call(
                HttpMethod.POST,
                MANAGED_USERS,
                bossToken,
                creation(NEW_USER, owner.toUpperCase() + "@example.com", List.of(waiterRole.code()))
            )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("error.emailexists"));
            expectRejected(
                call(HttpMethod.POST, MANAGED_USERS, bossToken, creation(owner, free, List.of(marketingRole.code()))),
                "error.roleNotAssignable"
            );
        }
        assertThat(userRepository.findOneByLogin(NEW_USER)).isEmpty();
        verify(javaMailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void invalidBodiesShouldBeRejected() throws Exception {
        List<String> roles = List.of(waiterRole.code());
        List<Map<String, Object>> invalid = new ArrayList<>();
        invalid.add(Map.of("login", NEW_USER, "roles", roles));
        invalid.add(Map.of("email", "a@example.com", "roles", roles));
        invalid.add(Map.of("login", NEW_USER, "email", "a@example.com"));
        invalid.add(creation(NEW_USER, "not an email", roles));
        invalid.add(creation("a b", "a@example.com", roles));
        invalid.add(creation("x".repeat(51), "a@example.com", roles));
        invalid.add(creation(NEW_USER, "a@example.com", List.of()));
        invalid.add(creation(NEW_USER, "a@example.com", List.of("role'; drop table jhi_user; --")));
        invalid.add(creation(NEW_USER, "a@example.com", List.of(BasePermissions.USERS_MANAGE)));
        Map<String, Object> fakeLine = creation(NEW_USER, "a@example.com", roles);
        fakeLine.put("firstName", "a\nUser deactivated: actor=x");
        invalid.add(fakeLine);
        for (Map<String, Object> body : invalid) {
            call(HttpMethod.POST, MANAGED_USERS, bossToken, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("error.validation"));
        }
        for (Object body : List.of(Map.of(), Map.of("roles", List.of()), Map.of("roles", List.of("x")))) {
            call(HttpMethod.PUT, MANAGED_USERS + "/" + WAITER + "/roles", bossToken, body).andExpect(status().isBadRequest());
        }
        assertThat(rolesOf(WAITER)).containsExactly(waiterRole.code());
    }

    // --- Ruoli e disattivazione

    @Test
    void shouldReplaceTheRolesAndNothingElse() throws Exception {
        String waiterToken = login(WAITER);
        // Riempie la cache dei permessi: la modifica la deve svuotare.
        call(HttpMethod.GET, MANAGED_USERS, waiterToken).andExpect(status().isForbidden());
        User before = userRepository.findOneByLogin(WAITER).orElseThrow();
        Map<String, Object> body = new HashMap<>(Map.of("roles", List.of(headRole.code())));
        // Dati che questa API non cambia: con l'email e un reset si prenderebbe l'account.
        body.putAll(Map.of("email", "boss@example.com", "login", "taken", "password", "x", "activated", false, "firstName", "x"));

        call(HttpMethod.PUT, MANAGED_USERS + "/" + WAITER + "/roles", bossToken, body)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.roles", contains(headRole.code())));

        User after = userRepository.findOneByLogin(WAITER).orElseThrow();
        assertThat(after).usingRecursiveComparison().ignoringFields("authorities", "lastModifiedBy", "lastModifiedDate").isEqualTo(before);
        assertThat(rolesOf(WAITER)).containsExactly(headRole.code());
        // Dalla richiesta successiva, con lo stesso token.
        call(HttpMethod.GET, MANAGED_USERS, waiterToken).andExpect(status().isOk());
        assertThat(auditMessages()).containsExactly(
            "User roles changed: actor=" + BOSS + " user=" + WAITER + " added=[" + headRole.code() + "] removed=[" + waiterRole.code() + "]"
        );
    }

    /** Non esiste nessun'altra via: né modifica dei dati, né riattivazione, né eliminazione. */
    @Test
    void thereShouldBeNoWayToChangeOtherDataOrReactivate() throws Exception {
        for (HttpMethod method : List.of(HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE)) {
            call(method, MANAGED_USERS + "/" + WAITER, bossToken, Map.of("email", "boss@example.com", "activated", true)).andExpect(
                status().isMethodNotAllowed()
            );
        }
        call(HttpMethod.POST, MANAGED_USERS + "/" + WAITER + "/activate", bossToken).andExpect(status().isNotFound());
        deactivate(WAITER, bossToken).andExpect(status().isNoContent());
        replaceRoles(WAITER, bossToken, headRole).andExpect(status().isOk()).andExpect(jsonPath("$.activated").value(false));
        assertThat(userRepository.findOneByLogin(WAITER).orElseThrow().isActivated()).isFalse();
    }

    @Test
    void deactivationShouldWorkFromTheNextRequestAndBeAuditedOnce() throws Exception {
        String waiterToken = login(WAITER);
        // Riempie la cache dei permessi: la disattivazione la deve svuotare.
        call(HttpMethod.GET, "/api/account", waiterToken).andExpect(status().isOk());
        User waiter = userRepository.findOneByLogin(WAITER).orElseThrow();
        waiter.setActivationKey("b9c-pending-key");
        userRepository.saveAndFlush(waiter);

        deactivate(WAITER, bossToken).andExpect(status().isNoContent());
        deactivate(WAITER, bossToken).andExpect(status().isNoContent());

        call(HttpMethod.GET, "/api/account", waiterToken).andExpect(status().isUnauthorized());
        mvc.perform(request(HttpMethod.GET, "/api/activate?key=b9c-pending-key"));
        assertThat(userRepository.findOneByLogin(WAITER).orElseThrow().isActivated()).isFalse();
        assertThat(auditMessages()).containsExactly("User deactivated: actor=" + BOSS + " user=" + WAITER);
    }

    // --- Concorrenza: chi gestisce, o i ruoli, cambiano mentre l'operazione aspetta il lock

    @ParameterizedTest
    @CsvSource({
        "PERMISSION_REMOVED, 403",
        "MANAGER_ROLE_REMOVED, 403",
        "MANAGER_DEACTIVATED, 401",
        "TARGET_ROLE_MOVED, 404",
        "TARGET_GETS_ANOTHER_ROLE, 404",
    })
    void changeCommittedWhileWaitingShouldBeSeen(Change change, int expected) throws Exception {
        for (Supplier<Integer> operation : List.<Supplier<Integer>>of(
            () -> statusOf(() -> replaceRoles(WAITER, bossToken, headRole)),
            () -> statusOf(() -> deactivate(WAITER, bossToken))
        )) {
            CompletableFuture<Integer> waiting = transaction.execute(status -> {
                apply(change);
                return startBlocked(operation);
            });
            assertThat(waiting.get(10, TimeUnit.SECONDS)).isEqualTo(expected);
            User waiter = userRepository.findOneByLogin(WAITER).orElseThrow();
            assertThat(waiter.isActivated()).isTrue();
            assertThat(rolesOf(WAITER)).doesNotContain(headRole.code());
            cleanup();
            init();
        }
    }

    @ParameterizedTest
    @CsvSource({ "PERMISSION_REMOVED, 403", "MANAGER_ROLE_REMOVED, 403", "MANAGER_DEACTIVATED, 401", "TARGET_ROLE_MOVED, 403" })
    void creationShouldSeeAChangeCommittedWhileWaiting(Change change, int expected) throws Exception {
        CompletableFuture<Integer> waiting = transaction.execute(status -> {
            apply(change);
            return startBlocked(() -> statusOf(() -> create(bossToken, NEW_USER, waiterRole)));
        });

        assertThat(waiting.get(10, TimeUnit.SECONDS)).isEqualTo(expected);
        assertThat(userRepository.findOneByLogin(NEW_USER)).isEmpty();
        verify(javaMailSender, never()).send(any(MimeMessage.class));
    }

    /** Tante operazioni insieme sugli stessi utenti e ruoli: finiscono tutte, senza deadlock né errori di concorrenza. */
    @Test
    void concurrentOperationsShouldNotDeadlock() {
        AdminUserDTO waiter = new AdminUserDTO(userRepository.findOneWithAuthoritiesByLogin(WAITER).orElseThrow());
        createUser(PREFIX + "extra", waiterRole.code());
        String headToken = tokenOf(HEAD);
        List<Supplier<Integer>> operations = List.of(
            () -> statusOf(() -> replaceRoles(WAITER, bossToken, waiterRole, headRole)),
            () -> statusOf(() -> replaceRoles(WAITER, headToken, waiterRole)),
            () -> statusOf(() -> deactivate(PREFIX + "extra", bossToken)),
            () -> statusOf(() -> list(bossToken, "")),
            () -> {
                userService.updateUser(waiter);
                return 200;
            },
            () -> {
                RoleDTO role = roleService.find(marketingRole.code()).orElseThrow();
                roleService.update(role.code(), change("Marketing", AuthoritiesConstants.ADMIN, role.version()));
                return 200;
            }
        );
        List<CompletableFuture<List<Integer>>> running = operations
            .stream()
            .map(operation ->
                CompletableFuture.supplyAsync(() -> {
                    List<Integer> results = new ArrayList<>();
                    for (int i = 0; i < 15; i++) {
                        results.add(operation.get());
                    }
                    return results;
                })
            )
            .toList();

        for (CompletableFuture<List<Integer>> results : running) {
            assertThat(results.orTimeout(60, TimeUnit.SECONDS).join()).isSubsetOf(200, 204, 404);
        }
    }

    /** Ciò che cambia, prima del commit, mentre un'operazione aspetta. */
    private enum Change {
        PERMISSION_REMOVED,
        MANAGER_ROLE_REMOVED,
        MANAGER_DEACTIVATED,
        TARGET_ROLE_MOVED,
        TARGET_GETS_ANOTHER_ROLE,
    }

    private void apply(Change change) {
        switch (change) {
            case PERMISSION_REMOVED -> roleService.update(
                bossRole.code(),
                new RoleChangeDTO("Responsabile", null, AuthoritiesConstants.ADMIN, Set.of(), false, true, bossRole.version())
            );
            case MANAGER_ROLE_REMOVED -> updateUser(BOSS, user -> user.setAuthorities(Set.of(marketingRole.code())));
            case MANAGER_DEACTIVATED -> updateUser(BOSS, user -> user.setActivated(false));
            case TARGET_ROLE_MOVED -> roleService.update(
                waiterRole.code(),
                change("Cameriere", marketingRole.code(), waiterRole.version())
            );
            case TARGET_GETS_ANOTHER_ROLE -> updateUser(WAITER, user ->
                user.setAuthorities(Set.of(waiterRole.code(), marketingRole.code()))
            );
        }
        userRepository.flush();
    }

    private void updateUser(String login, Consumer<AdminUserDTO> change) {
        AdminUserDTO user = new AdminUserDTO(userRepository.findOneWithAuthoritiesByLogin(login).orElseThrow());
        change.accept(user);
        assertThat(userService.updateUser(user)).isPresent();
    }

    // --- Supporto

    @FunctionalInterface
    private interface Operation {
        ResultActions on(String login) throws Exception;
    }

    @FunctionalInterface
    private interface Request {
        ResultActions send() throws Exception;
    }

    /** Ciò che chi chiama può osservare: stato, corpo senza il login, header e numero di query. */
    private record Outcome(int status, String body, Set<String> headers, long statements) {}

    private Outcome outcome(Operation operation, String login) throws Exception {
        // La prima richiesta riempie la cache dei permessi: si misura solo l'operazione.
        call(HttpMethod.GET, ASSIGNABLE, bossToken).andExpect(status().isOk());
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            MockHttpServletResponse response = operation.on(login).andReturn().getResponse();
            return new Outcome(
                response.getStatus(),
                response.getContentAsString().replace("/" + login, "/LOGIN"),
                new HashSet<>(response.getHeaderNames()),
                statistics.getPrepareStatementCount()
            );
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }

    private RoleDTO role(String name, String parentCode, String... permissions) {
        return roleService.create(change(name, parentCode, null, permissions));
    }

    private static RoleChangeDTO change(String name, String parentCode, Long version, String... permissions) {
        return new RoleChangeDTO(name, null, parentCode, Set.of(permissions), false, false, version);
    }

    private static Map<String, Object> creation(String login, String email, List<String> roles) {
        return new HashMap<>(Map.of("login", login, "email", email, "langKey", "it", "roles", roles));
    }

    private static List<String> codes(RoleDTO... roles) {
        return List.of(roles).stream().map(RoleDTO::code).toList();
    }

    private ResultActions create(String token, String login, RoleDTO... roles) throws Exception {
        return call(HttpMethod.POST, MANAGED_USERS, token, creation(login, login.toLowerCase() + "@example.com", codes(roles)));
    }

    private ResultActions replaceRoles(String login, String token, RoleDTO... roles) throws Exception {
        return call(HttpMethod.PUT, MANAGED_USERS + "/" + login + "/roles", token, Map.of("roles", codes(roles)));
    }

    private ResultActions deactivate(String login, String token) throws Exception {
        return call(HttpMethod.POST, MANAGED_USERS + "/" + login + "/deactivate", token);
    }

    private ResultActions list(String token, String query) throws Exception {
        return call(HttpMethod.GET, MANAGED_USERS + "?" + query, token).andExpect(status().isOk());
    }

    private Set<String> rolesOf(String login) {
        return new AdminUserDTO(userRepository.findOneWithAuthoritiesByLogin(login).orElseThrow()).getAuthorities();
    }

    private Long idOf(String login) {
        return userRepository.findOneByLogin(login).orElseThrow().getId();
    }

    private List<String> auditMessages() {
        return audit.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private ResultActions call(HttpMethod method, String path, String token) throws Exception {
        return mvc.perform(request(method, path).header(AUTHORIZATION, BEARER + token));
    }

    private ResultActions call(HttpMethod method, String path, String token, Object body) throws Exception {
        return mvc.perform(
            request(method, path)
                .header(AUTHORIZATION, BEARER + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsBytes(body))
        );
    }

    private static int statusOf(Request request) {
        try {
            return request.send().andReturn().getResponse().getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void expectRejected(ResultActions result, String message) throws Exception {
        result.andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(message));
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

    private String tokenOf(String login) {
        try {
            return login(login);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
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
