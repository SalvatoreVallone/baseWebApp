package com.basewebapp.aop.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import com.basewebapp.IntegrationTest;
import com.basewebapp.repository.UserRepository;
import com.basewebapp.service.MailService;
import com.basewebapp.service.UserService;
import com.jayway.jsonpath.JsonPath;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Nessuna password, chiave o token nei log dell'app al livello più dettagliato, con l'aspetto che in dev scrive gli
 * argomenti di ogni metodo (B11, R11). Nei test il profilo {@code dev} è spento: l'aspetto si registra qui.
 */
@AutoConfigureMockMvc
@IntegrationTest
@Import(SecretsInLogsIT.LoggingAspectTestConfiguration.class)
class SecretsInLogsIT {

    private static final String LOGIN = "secrets-in-logs";

    private static final String EMAIL = LOGIN + "@example.com";

    private static final String PASSWORD_PREFIX = "Zx9-secret-";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private MailService mailService;

    @MockitoBean
    private JavaMailSender javaMailSender;

    private final Logger logger = (Logger) LoggerFactory.getLogger("com.basewebapp");

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    private Level initialLevel;

    @BeforeEach
    void setup() {
        when(javaMailSender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage((Session) null));
        initialLevel = logger.getLevel();
        logger.setLevel(Level.TRACE);
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void cleanup() {
        logger.detachAppender(appender);
        logger.setLevel(initialLevel);
        userService.deleteUser(LOGIN);
    }

    @Test
    void accountOperationsShouldNotLogSecrets() throws Exception {
        String registration = "{\"login\":\"%s\",\"email\":\"%s\",\"password\":\"%s1\"}".formatted(LOGIN, EMAIL, PASSWORD_PREFIX);
        send("/api/register", registration, null, 201);
        String activationKey = userRepository.findOneByLogin(LOGIN).orElseThrow().getActivationKey();
        mockMvc.perform(get("/api/activate").param("key", activationKey)).andExpect(status().isOk());

        String token = login("1");
        send(
            "/api/account/change-password",
            "{\"currentPassword\":\"%s1\",\"newPassword\":\"%s2\"}".formatted(PASSWORD_PREFIX, PASSWORD_PREFIX),
            token,
            200
        );

        send("/api/account/reset-password/init", EMAIL, null, 200);
        String resetKey = userRepository.findOneByLogin(LOGIN).orElseThrow().getResetKey();
        send(
            "/api/account/reset-password/finish",
            "{\"key\":\"%s\",\"newPassword\":\"%s3\"}".formatted(resetKey, PASSWORD_PREFIX),
            null,
            200
        );
        String lastToken = login("3");
        // Un'email scritta da un'app consumer passa dall'aspetto, con il testo fra gli argomenti.
        mailService.sendEmail(EMAIL, "Subject", "https://example.com/?key=" + PASSWORD_PREFIX, false, false);

        // Le richieste respinte: i messaggi degli errori del client possono contenere i valori ricevuti.
        String unknownKey = PASSWORD_PREFIX + "unknown-key";
        send(
            "/api/account/reset-password/finish",
            "{\"key\":\"%s\",\"newPassword\":\"%s4\"}".formatted(unknownKey, PASSWORD_PREFIX),
            null,
            400
        );
        mockMvc.perform(get("/api/activate").param("key", unknownKey)).andExpect(status().isBadRequest());
        String tooLong = PASSWORD_PREFIX + "x".repeat(100);
        send("/api/register", "{\"login\":\"other\",\"email\":\"o@example.com\",\"password\":\"%s\"}".formatted(tooLong), null, 400);
        send("/api/register", "{\"login\":\"other\",\"activated\":\"%s\"}".formatted(PASSWORD_PREFIX), null, 400);
        // Un errore del server finisce nel log con l'eccezione.
        when(javaMailSender.createMimeMessage()).thenThrow(new IllegalStateException("Mail session not available"));
        send("/api/account/reset-password/init", EMAIL, null, 500);
        String unsentResetKey = userRepository.findOneByLogin(LOGIN).orElseThrow().getResetKey();

        List<String> messages = appender.list.stream().map(SecretsInLogsIT::textOf).toList();
        assertThat(messages)
            .as("l'aspetto è attivo")
            .anyMatch(message -> message.startsWith("Enter: completePasswordReset()"))
            .anyMatch(message -> message.startsWith("Exit: authorize()"))
            .anyMatch(message -> message.startsWith("Request failed with status 500"));
        for (String secret : List.of(PASSWORD_PREFIX, activationKey, resetKey, unsentResetKey, token, lastToken)) {
            assertThat(messages).noneMatch(message -> message.contains(secret));
        }
    }

    private static String textOf(ILoggingEvent event) {
        String message = event.getFormattedMessage();
        return event.getThrowableProxy() == null ? message : message + '\n' + ThrowableProxyUtil.asString(event.getThrowableProxy());
    }

    private String login(String passwordSuffix) throws Exception {
        String credentials = "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(LOGIN, PASSWORD_PREFIX + passwordSuffix);
        return JsonPath.read(send("/api/authenticate", credentials, null, 200), "$.id_token");
    }

    private String send(String path, String body, String token, int expectedStatus) throws Exception {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return mockMvc
            .perform(post(path).headers(headers).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().is(expectedStatus))
            .andReturn()
            .getResponse()
            .getContentAsString();
    }

    @TestConfiguration
    static class LoggingAspectTestConfiguration {

        @Bean
        LoggingAspect loggingAspect(Environment env) {
            return new LoggingAspect(env);
        }
    }
}
