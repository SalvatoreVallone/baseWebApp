package com.basewebapp.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.basewebapp.security.access.BasePermissions;
import com.basewebapp.security.access.PermissionCatalog;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.PathContainer;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Matrice degli accessi di tutti gli endpoint registrati sotto {@code /api/**} (B7, R5).
 *
 * <p>Legge i mapping di {@link RequestMappingHandlerMapping}, sostituisce le variabili di percorso
 * con un valore fittizio e chiama ogni coppia (metodo, percorso) come anonimo, {@code ROLE_USER} e
 * {@code ROLE_ADMIN} con MockMvc. L'esito atteso viene dalla prima regola che corrisponde, nello
 * stesso ordine di {@code SecurityConfiguration}: regole di framework, poi le
 * {@linkplain #exceptions() eccezioni} dichiarate dalla sottoclasse (gli endpoint aperti con un
 * {@link ApiAuthorizationCustomizer}), poi i default ({@code /api/v1/admin/**} {@code ROLE_ADMIN}, il
 * resto di {@code /api/v1/**} autenticato, tutto il resto {@code ROLE_ADMIN}).</p>
 *
 * <ul>
 *   <li>Accesso negato atteso: anonimo → {@code 401} con l'header {@code WWW-Authenticate};
 *   {@code ROLE_USER} su un endpoint admin → {@code 403}.</li>
 *   <li>Accesso consentito atteso: si verifica solo che la richiesta non sia respinta dalla
 *   sicurezza; la risposta può essere {@code 400}/{@code 404}/{@code 500} per gli argomenti
 *   fittizi. Respinta vuol dire {@code 403}, oppure {@code 401} con l'header
 *   {@code WWW-Authenticate} del resource server: un {@code 401} scritto dal controller, come quello
 *   di {@code GET /api/authenticate} senza token, non è un rifiuto della sicurezza.</li>
 * </ul>
 *
 * <p>Permessi (B9b). Un endpoint aperto con {@code hasAuthority("invoices.read")} si dichiara con
 * {@link AccessRule#withPermission}: la matrice lo chiama con un utente che ha solo quel permesso, che
 * deve entrare, e con uno che ha tutti gli altri del catalogo, che deve ricevere {@code 403}. Gli
 * endpoint solo admin si provano anche con un utente che ha tutti i permessi ma non {@code ROLE_ADMIN}:
 * così un'apertura per permesso non dichiarata fa fallire il test.</p>
 *
 * <p>Uso: la sottoclasse concreta dà il contesto (di solito {@code @IntegrationTest} e
 * {@code @AutoConfigureMockMvc}) e dichiara solo le eccezioni. Le chiamate come admin arrivano ai
 * servizi, {@code DELETE} comprese: {@code @Transactional} sta su questa classe, e non sulla
 * sottoclasse, perché per un metodo ereditato Spring legge l'annotazione della classe che lo
 * dichiara. Il test verifica che la transazione sia attiva, così il rollback annulla ogni modifica. Le entità nuove sono coperte senza scrivere test: nascono
 * admin-only e la matrice lo verifica. Un endpoint aperto senza dichiararlo fa fallire il test con
 * metodo e percorso.</p>
 */
@Transactional
public abstract class AbstractApiAuthorizationMatrixIT {

    /** Livello di accesso minimo di un endpoint. */
    protected enum Access {
        /** Anche anonimo. */
        PUBLIC,
        /** Qualsiasi utente autenticato. */
        AUTHENTICATED,
        /** Chi ha il permesso della regola, quindi anche ogni amministratore (B9b). */
        PERMISSION,
        /** Solo {@code ROLE_ADMIN}. */
        ADMIN,
    }

    /**
     * Regola della matrice: metodo HTTP ({@code null} = tutti), pattern di percorso nella sintassi di
     * Spring (es. {@code /api/menu-items/**}) e accesso minimo, con il permesso solo se l'accesso è
     * {@link Access#PERMISSION}.
     */
    protected record AccessRule(HttpMethod method, String pattern, Access access, String permission) {
        public AccessRule {
            if ((access == Access.PERMISSION) != (permission != null)) {
                throw new IllegalArgumentException("Use withPermission for " + pattern);
            }
        }

        public AccessRule(HttpMethod method, String pattern, Access access) {
            this(method, pattern, access, null);
        }

        public static AccessRule of(HttpMethod method, String pattern, Access access) {
            return new AccessRule(method, pattern, access);
        }

        /** Endpoint aperto a chi ha un permesso; il metodo {@code null} vale per tutti. */
        public static AccessRule withPermission(HttpMethod method, String pattern, String permission) {
            return new AccessRule(method, pattern, Access.PERMISSION, permission);
        }

        public static AccessRule anyMethod(String pattern, Access access) {
            return new AccessRule(null, pattern, access);
        }

        boolean matches(HttpMethod requestMethod, String path) {
            return (method == null || method.equals(requestMethod)) && pathMatches(pattern, path);
        }
    }

    private static final String API_PREFIX = "/api/";

    private static final String PATH_VARIABLE_VALUE = "1";

    /** Indirizzo del client delle richieste MockMvc, chiave del rate limiter di login. */
    private static final String MOCK_MVC_CLIENT = "127.0.0.1";

    private static final Set<HttpMethod> BODY_METHODS = Set.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH);

    private static final List<HttpMethod> ALL_METHODS = List.of(
        HttpMethod.GET,
        HttpMethod.POST,
        HttpMethod.PUT,
        HttpMethod.PATCH,
        HttpMethod.DELETE
    );

    /** Regole di framework di {@code SecurityConfiguration}, valutate prima delle eccezioni. */
    private static final List<AccessRule> FRAMEWORK_RULES = List.of(
        AccessRule.of(HttpMethod.POST, "/api/authenticate", Access.PUBLIC),
        AccessRule.of(HttpMethod.GET, "/api/authenticate", Access.PUBLIC),
        AccessRule.anyMethod("/api/register", Access.PUBLIC),
        AccessRule.anyMethod("/api/activate", Access.PUBLIC),
        AccessRule.anyMethod("/api/account/reset-password/init", Access.PUBLIC),
        AccessRule.anyMethod("/api/account/reset-password/finish", Access.PUBLIC),
        AccessRule.anyMethod("/api/admin/**", Access.ADMIN),
        AccessRule.anyMethod("/api/account/**", Access.AUTHENTICATED),
        AccessRule.of(HttpMethod.GET, "/api/users", Access.ADMIN),
        AccessRule.anyMethod("/api/v1/roles/**", Access.ADMIN),
        AccessRule.anyMethod("/api/v1/permissions/**", Access.ADMIN),
        AccessRule.withPermission(null, "/api/v1/managed-users/**", BasePermissions.USERS_MANAGE),
        AccessRule.of(HttpMethod.GET, "/api/v1/external-login/providers", Access.PUBLIC),
        AccessRule.of(HttpMethod.POST, "/api/v1/external-login/*/start", Access.PUBLIC),
        AccessRule.of(HttpMethod.POST, "/api/v1/external-login/complete", Access.PUBLIC),
        AccessRule.anyMethod("/api/v1/external-identities/**", Access.AUTHENTICATED)
    );

    /** Default di {@code SecurityConfiguration}, valutati dopo le eccezioni. */
    private static final List<AccessRule> DEFAULT_RULES = List.of(
        AccessRule.of(HttpMethod.GET, "/api/v1/version", Access.PUBLIC),
        AccessRule.anyMethod("/api/v1/admin/**", Access.ADMIN),
        AccessRule.anyMethod("/api/v1/**", Access.AUTHENTICATED),
        AccessRule.anyMethod("/api/**", Access.ADMIN)
    );

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Autowired
    private LoginRateLimiter loginRateLimiter;

    @Autowired
    private PermissionCatalog permissionCatalog;

    /**
     * Eccezioni del consumer: gli endpoint aperti con un {@link ApiAuthorizationCustomizer} (o
     * chiusi più del default con {@code @PreAuthorize}). Valutate dopo le regole di framework e prima
     * dei default, nell'ordine della lista.
     */
    protected List<AccessRule> exceptions() {
        return List.of();
    }

    /**
     * Pattern esclusi dalla matrice: solo per controller di test che restituiscono {@code 401} o
     * {@code 403} di proposito, mai per gli endpoint dell'applicazione.
     */
    protected List<String> excludedPatterns() {
        return List.of();
    }

    /**
     * Le {@code POST /api/authenticate} della matrice falliscono (corpo fittizio) e contano come
     * tentativi del client di MockMvc: si azzerano, così non consumano il limite degli altri test che
     * condividono il contesto.
     */
    @AfterEach
    void resetLoginRateLimit() {
        loginRateLimiter.reset(MOCK_MVC_CLIENT);
    }

    @Test
    protected void apiEndpointsRespectTheAuthorizationMatrix() throws Exception {
        assertThat(TestTransaction.isActive()).as("test-managed transaction, needed to roll back the calls made as admin").isTrue();

        assertThat(exceptions())
            .extracting(AccessRule::permission)
            .filteredOn(Objects::nonNull)
            .as("permissions of exceptions(), all declared by a PermissionContributor")
            .isSubsetOf(permissionCatalog.codes());

        Set<String> endpoints = apiEndpoints();
        List<String> violations = new ArrayList<>();
        for (String endpoint : endpoints) {
            String[] methodAndPattern = endpoint.split(" ", 2);
            violations.addAll(check(HttpMethod.valueOf(methodAndPattern[0]), methodAndPattern[1]));
        }

        assertThat(endpoints).as("API endpoints registered under %s", API_PREFIX).isNotEmpty();
        assertThat(violations).as("Endpoints whose access differs from the matrix (declare the opened ones in exceptions())").isEmpty();
    }

    /** Coppie "METODO pattern" registrate sotto {@code /api/}, ordinate. */
    private Set<String> apiEndpoints() {
        Set<String> endpoints = new TreeSet<>();
        for (RequestMappingInfo info : handlerMapping.getHandlerMethods().keySet()) {
            Set<RequestMethod> declared = info.getMethodsCondition().getMethods();
            List<HttpMethod> methods = declared.isEmpty() ? ALL_METHODS : declared.stream().map(RequestMethod::asHttpMethod).toList();
            info.getPatternValues()
                .stream()
                .filter(pattern -> pattern.startsWith(API_PREFIX))
                .filter(pattern ->
                    excludedPatterns()
                        .stream()
                        .noneMatch(excluded -> pathMatches(excluded, pattern))
                )
                .forEach(pattern -> methods.forEach(method -> endpoints.add(method.name() + " " + pattern)));
        }
        return endpoints;
    }

    private List<String> check(HttpMethod method, String pattern) throws Exception {
        String path = concretePath(pattern);
        AccessRule rule = expectedRule(method, path);
        Access expected = rule.access();
        String endpoint = method.name() + " " + pattern;
        List<String> violations = new ArrayList<>();

        MockHttpServletResponse anonymous = perform(method, path);
        if (expected == Access.PUBLIC) {
            expectAllowed(violations, endpoint, "anonymous", anonymous);
        } else {
            expectUnauthenticated(violations, endpoint, anonymous);
        }

        MockHttpServletResponse asUser = perform(method, path, AuthoritiesConstants.USER);
        if (expected == Access.ADMIN || expected == Access.PERMISSION) {
            expectStatus(violations, endpoint, AuthoritiesConstants.USER, asUser, HttpStatus.FORBIDDEN);
            checkPermissions(violations, endpoint, method, path, rule.permission());
        } else {
            expectAllowed(violations, endpoint, AuthoritiesConstants.USER, asUser);
        }

        // Come l'utente admin dei dati iniziali, che ha entrambi i ruoli e quindi tutti i permessi.
        MockHttpServletResponse asAdmin = perform(
            method,
            path,
            withPermissions(permissionCatalog.codes(), AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER)
        );
        expectAllowed(violations, endpoint, AuthoritiesConstants.ADMIN, asAdmin);
        return violations;
    }

    /**
     * Un utente con tutti i permessi tranne quello richiesto non deve entrare; uno con il solo permesso richiesto sì. Per
     * un endpoint solo admin {@code required} è nullo: nessun permesso deve bastare.
     */
    private void checkPermissions(
        List<String> violations,
        String endpoint,
        HttpMethod method,
        String path,
        String required
    ) throws Exception {
        Set<String> others = new TreeSet<>(permissionCatalog.codes());
        others.removeIf(permission -> permission.equals(required));
        if (!others.isEmpty()) {
            MockHttpServletResponse asOthers = perform(method, path, withPermissions(others, AuthoritiesConstants.USER));
            String caller = required == null ? "user with every permission" : "user with every permission but " + required;
            expectStatus(violations, endpoint, caller, asOthers, HttpStatus.FORBIDDEN);
        }
        if (required != null) {
            MockHttpServletResponse asHolder = perform(method, path, withPermissions(Set.of(required), AuthoritiesConstants.USER));
            expectAllowed(violations, endpoint, "user with " + required, asHolder);
        }
    }

    private static String[] withPermissions(Set<String> permissions, String... roles) {
        return Stream.concat(Stream.of(roles), permissions.stream()).toArray(String[]::new);
    }

    private AccessRule expectedRule(HttpMethod method, String path) {
        return Stream.of(FRAMEWORK_RULES, exceptions(), DEFAULT_RULES)
            .flatMap(List::stream)
            .filter(rule -> rule.matches(method, path))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("No matrix rule for " + method + " " + path));
    }

    private MockHttpServletResponse perform(HttpMethod method, String path, String... authorities) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(method, path);
        if (BODY_METHODS.contains(method)) {
            request.contentType(MediaType.APPLICATION_JSON).content("{}");
        }
        if (authorities.length > 0) {
            request.with(
                user("matrix-" + authorities[0].toLowerCase()).authorities(Stream.of(authorities).map(SimpleGrantedAuthority::new).toList())
            );
        }
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private static void expectAllowed(List<String> violations, String endpoint, String caller, MockHttpServletResponse response) {
        if (deniedBySecurity(response)) {
            violations.add(endpoint + " as " + caller + ": expected access, got " + response.getStatus());
        }
    }

    private static void expectStatus(
        List<String> violations,
        String endpoint,
        String caller,
        MockHttpServletResponse response,
        HttpStatus expected
    ) {
        if (response.getStatus() != expected.value()) {
            violations.add(endpoint + " as " + caller + ": expected " + expected.value() + ", got " + response.getStatus());
        }
    }

    /** {@code 401} della sicurezza, con l'header {@code WWW-Authenticate}, come in {@link #deniedBySecurity}. */
    private static void expectUnauthenticated(List<String> violations, String endpoint, MockHttpServletResponse response) {
        if (response.getStatus() != HttpStatus.UNAUTHORIZED.value() || response.getHeader(HttpHeaders.WWW_AUTHENTICATE) == null) {
            violations.add(
                endpoint +
                    " as anonymous: expected 401 with " +
                    HttpHeaders.WWW_AUTHENTICATE +
                    ", got " +
                    response.getStatus() +
                    (response.getHeader(HttpHeaders.WWW_AUTHENTICATE) == null ? " without it" : "")
            );
        }
    }

    private static boolean deniedBySecurity(MockHttpServletResponse response) {
        int status = response.getStatus();
        return (
            status == HttpStatus.FORBIDDEN.value() ||
            (status == HttpStatus.UNAUTHORIZED.value() && response.getHeader(HttpHeaders.WWW_AUTHENTICATE) != null)
        );
    }

    private static boolean pathMatches(String pattern, String path) {
        return PathPatternParser.defaultInstance.parse(pattern).matches(PathContainer.parsePath(path));
    }

    /** Sostituisce ogni variabile di percorso ({@code {id}}, {@code {login:regex}}, {@code {*path}}) con un valore fittizio. */
    static String concretePath(String pattern) {
        StringBuilder path = new StringBuilder();
        int depth = 0;
        for (char c : pattern.toCharArray()) {
            if (c == '{') {
                if (depth == 0) {
                    path.append(PATH_VARIABLE_VALUE);
                }
                depth++;
            } else if (c == '}') {
                depth--;
            } else if (depth == 0) {
                path.append(c);
            }
        }
        return path.toString();
    }
}
