package com.basewebapp.web.externallogin;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import com.basewebapp.config.DatabaseTestcontainer;
import com.basewebapp.domain.ExternalLoginAttempt;
import com.basewebapp.security.AuthoritiesConstants;
import com.nimbusds.jwt.JWTClaimsSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Nessun dato della persona, codice o token nei log dell'app al livello più dettagliato, per ogni esito (B13, AC23). C'è
 * anche l'aspetto che in dev scrive gli argomenti di ogni metodo; i log di Spring e di Hibernate restano al livello normale.
 */
class ExternalLoginLogsIT extends AbstractExternalLoginIT {

    private static final String SUBJECT = "subject-in-logs-778899";

    private static final String EMAIL = "email-in-logs" + EMAIL_DOMAIN;

    private final Logger logger = (Logger) LoggerFactory.getLogger("com.basewebapp");

    private final Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    private final List<String> secrets = new ArrayList<>();

    private Level initialLevel;

    @BeforeEach
    void listen() {
        initialLevel = logger.getLevel();
        logger.setLevel(Level.TRACE);
        appender.start();
        root.addAppender(appender);
    }

    @AfterEach
    void stopListening() {
        root.detachAppender(appender);
        logger.setLevel(initialLevel);
    }

    @Test
    void shouldNotLogPersonalDataOrSecrets() throws Exception {
        createUser("external-owner");
        createUser("external-admin", AuthoritiesConstants.ADMIN);
        createUser("external-other");
        String token = loginWithPassword("external-owner");
        String otherToken = loginWithPassword("external-other");
        secrets.addAll(List.of(SUBJECT, EMAIL, PASSWORD, FakeOidcProvider.CLIENT_SECRET, "fake-access-token", token, otherToken));
        provider.signWith(claims -> {
            String idToken = provider.signRs256(claims);
            secrets.add(idToken);
            return idToken;
        });
        JWTClaimsSet person = person(SUBJECT, EMAIL);

        // Nuovo utente, rientro, collegamento, collegamento rifiutato, password sbagliata.
        secrets.add(idToken(travel(new Browser(), null, person)));
        secrets.add(idToken(travel(new Browser(), null, person)));
        Browser refused = new Browser();
        assertLinkPending(travel(refused, token, person));
        assertProblem(refused.completeLink(token), 409, "error.externalIdentityInUse");
        Browser continued = new Browser();
        assertLinkPending(travel(continued, token, person(SUBJECT + "-linked", EMAIL)));
        assertProblem(continued.completeLink(otherToken), 400, "error.externalLoginExpired");
        Browser linked = new Browser();
        assertLinkPending(travel(linked, token, person(SUBJECT + "-linked", EMAIL)));
        assertThat(linked.completeLink(token).getStatus()).isEqualTo(200);
        assertThat(new Browser().link(otherToken, PASSWORD + "-wrong").getStatus()).isEqualTo(400);
        // Utente cancellato ed email di un altro.
        assertProblem(travel(new Browser(), null, person(SUBJECT + "-new", EMAIL)), 403, "error.externalLoginNotAllowed");

        // Annullato, con un errore inventato, con un ritorno che non è di questo browser.
        Browser cancelled = new Browser();
        cancelled.comeBack(Map.of("error", "access_denied", "state", remember(cancelled.start())));
        assertProblem(cancelled.complete(), 400, "error.externalLoginCancelled");
        Browser forged = new Browser();
        forged.comeBack(
            Map.of("error", "secret-in-error\nfake line", "error_description", "secret-in-error", "state", remember(forged.start()))
        );
        assertProblem(forged.complete(), 400, "error.externalLoginFailed");
        new Browser().comeBack(Map.of("code", "secret-in-error", "state", "secret-in-error"));
        secrets.add("secret-in-error");
        secrets.add("fake line");

        // Token non validi e provider in errore: le eccezioni di Spring Security contengono i valori.
        provider.changeClaims(claims -> claims.issuer("https://secret-in-error.example"));
        assertProblem(travel(new Browser(), null, person), 400, "error.externalLoginFailed");
        provider.changeClaims(claims -> claims.claim("nonce", "secret-in-error"));
        assertProblem(travel(new Browser(), null, person), 400, "error.externalLoginFailed");
        provider.reset();
        provider.signWith(claims -> "secret-in-error");
        assertProblem(travel(new Browser(), null, person), 400, "error.externalLoginFailed");
        provider.answerToken((exchange, idToken) ->
            FakeOidcProvider.respond(exchange, 400, "{\"error\":\"invalid_grant\",\"error_description\":\"secret-in-error\"}")
        );
        assertProblem(travel(new Browser(), null, person), 400, "error.externalLoginFailed");

        List<String> messages = messages();
        assertThat(messages)
            .as("l'aspetto è attivo, e i log dicono l'esito")
            .anyMatch(message -> message.startsWith("Enter: confirm()"))
            .anyMatch(message -> message.startsWith("External login refused: provider=google cause=in-use"))
            .anyMatch(message -> message.startsWith("External login refused: provider=google cause=other-user"))
            .anyMatch(message -> message.startsWith("External login refused: provider=google cause=expired"))
            .anyMatch(message -> message.startsWith("External login failed: provider=google error=invalid_grant"))
            .anyMatch(message -> message.startsWith("External login failed: provider=google error=invalid_nonce"))
            .anyMatch(message -> message.startsWith("External login failed: provider=google error=unknown"));
        assertThat(secrets).hasSizeGreaterThan(40);
        for (String secret : secrets) {
            assertThat(messages).noneMatch(message -> message.contains(secret));
        }
    }

    /**
     * Una registrazione con la stessa email, confermata mentre il primo accesso scrive la sua: l'errore del vincolo unico,
     * che Hibernate scrive nei log, non contiene l'email.
     */
    @Test
    void shouldNotLogTheEmailOfAConcurrentRegistration() throws Exception {
        Browser browser = new Browser();
        String url = browser.start();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<MockHttpServletResponse> returning = transactionTemplate.execute(status -> {
                createUser("external-first");
                jdbcTemplate.update("update jhi_user set email = ? where login = 'external-first'", EMAIL);
                Future<MockHttpServletResponse> waiting = executor.submit(() -> browser.comeBack(url, person(SUBJECT, EMAIL)));
                awaitBlockedTransaction();
                return waiting;
            });
            returning.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertProblem(browser.complete(), 403, "error.externalLoginNotAllowed");
        assertThat(usersWithEmail(EMAIL)).containsExactly("external-first");
        assertThat(messages())
            .as("c'è stato lo scontro, e Hibernate lo ha scritto")
            .anyMatch(message -> message.startsWith("External login decided again after a concurrent change"))
            .anyMatch(message -> message.contains("duplicate key value violates unique constraint"))
            .noneMatch(message -> message.contains(EMAIL))
            .noneMatch(message -> message.contains(SUBJECT));
    }

    /** I log dell'app, senza quelli del container del database, che nei test arrivano allo stesso posto. */
    private List<String> messages() {
        return List.copyOf(appender.list)
            .stream()
            .filter(event -> !DatabaseTestcontainer.class.getName().equals(event.getLoggerName()))
            .map(ExternalLoginLogsIT::textOf)
            .toList();
    }

    /** Tutto il giro, annotando i valori che non devono comparire. */
    private MockHttpServletResponse travel(Browser browser, String token, JWTClaimsSet person) throws Exception {
        String url = token == null ? browser.start() : browser.startLink(token, PASSWORD);
        String state = remember(url);
        String code = provider.authorize(url, person);
        secrets.add(code);
        secrets.add(browser.cookie.getValue());
        browser.comeBack(Map.of("code", code, "state", state));
        return browser.complete();
    }

    private String remember(String url) {
        Map<String, String> parameters = parameters(url);
        secrets.add(parameters.get("state"));
        secrets.add(parameters.get("nonce"));
        ExternalLoginAttempt attempt = attemptRepository
            .findAll()
            .stream()
            .filter(candidate -> parameters.get("state").equals(candidate.getState()))
            .findFirst()
            .orElseThrow();
        secrets.add(attempt.getNonce());
        secrets.add(attempt.getCodeVerifier());
        secrets.add(attempt.getTicketHash());
        return parameters.get("state");
    }

    private static String textOf(ILoggingEvent event) {
        String message = event.getFormattedMessage();
        return event.getThrowableProxy() == null ? message : message + '\n' + ThrowableProxyUtil.asString(event.getThrowableProxy());
    }
}
