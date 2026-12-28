package com.basewebapp.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.basewebapp.IntegrationTest;
import com.basewebapp.config.ApplicationProperties;
import com.basewebapp.domain.User;
import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.repository.UserRepository;
import com.basewebapp.service.UserService;
import com.basewebapp.web.rest.vm.KeyAndPasswordVM;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/** Una sola email di reset per account ogni due minuti (B11, R9a), con commit veri: niente {@code @Transactional}. */
@AutoConfigureMockMvc
@IntegrationTest
@TestPropertySource(
    properties = {
        // Le richieste insieme tengono aperte più transazioni: il pool dei test ha una sola connessione.
        "spring.datasource.hikari.maximum-pool-size=5",
        // Come in application.yml: la riga bloccata va letta dal database e non dalla cache di Hibernate.
        "spring.jpa.properties.hibernate.cache.use_second_level_cache=true",
    }
)
class PasswordResetIntervalIT {

    private static final String LOGIN = "password-reset-interval";

    private static final String EMAIL = LOGIN + "@example.com";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper om;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserAccessRepository userAccessRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private ApplicationProperties applicationProperties;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private JavaMailSender javaMailSender;

    @BeforeEach
    void setup() {
        when(javaMailSender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage((Session) null));
        User user = new User();
        user.setLogin(LOGIN);
        user.setEmail(EMAIL);
        user.setPassword("x".repeat(60));
        user.setActivated(true);
        userRepository.saveAndFlush(user);
    }

    @AfterEach
    void cleanup() {
        userService.deleteUser(LOGIN);
    }

    @Test
    void repeatedRequestShouldKeepTheLinkAlreadySent() throws Exception {
        assertThat(requestReset("203.0.113.1")).isEqualTo(200);
        assertThat(requestReset("203.0.113.2")).isEqualTo(200);

        String key = storedUser().getResetKey();
        ArgumentCaptor<MimeMessage> email = ArgumentCaptor.forClass(MimeMessage.class);
        verify(javaMailSender, times(1)).send(email.capture());
        assertThat(email.getValue().getContent().toString()).contains(key);

        // Il link funziona e, completato il reset, non c'è più attesa.
        assertThat(finishReset(key)).isEqualTo(200);
        assertThat(requestReset("203.0.113.1")).isEqualTo(200);
        verify(javaMailSender, times(2)).send(any(MimeMessage.class));
    }

    @Test
    void requestAfterTheIntervalShouldSendANewLink() throws Exception {
        assertThat(requestReset("203.0.113.1")).isEqualTo(200);
        String firstKey = storedUser().getResetKey();
        User user = storedUser();
        user.setResetDate(Instant.now().minus(Duration.ofMinutes(2)));
        userRepository.saveAndFlush(user);

        assertThat(requestReset("203.0.113.1")).isEqualTo(200);

        verify(javaMailSender, times(2)).send(any(MimeMessage.class));
        assertThat(storedUser().getResetKey()).isNotEqualTo(firstKey);
    }

    /** Un orologio che era avanti non deve bloccare l'account fino a quella data. */
    @Test
    void resetDateInTheFutureShouldBeIgnored() {
        assertThat(requestReset("203.0.113.1")).isEqualTo(200);
        User user = storedUser();
        user.setResetDate(Instant.now().plus(Duration.ofDays(1)));
        userRepository.saveAndFlush(user);

        assertThat(requestReset("203.0.113.1")).isEqualTo(200);

        verify(javaMailSender, times(2)).send(any(MimeMessage.class));
        assertThat(storedUser().getResetDate()).isBeforeOrEqualTo(Instant.now());
    }

    @Test
    void zeroShouldDisableTheInterval() {
        Duration interval = applicationProperties.getSecurity().getPasswordResetInterval();
        applicationProperties.getSecurity().setPasswordResetInterval(Duration.ZERO);
        try {
            requestReset("203.0.113.1");
            requestReset("203.0.113.1");
        } finally {
            applicationProperties.getSecurity().setPasswordResetInterval(interval);
        }

        verify(javaMailSender, times(2)).send(any(MimeMessage.class));
    }

    /** La riga è occupata finché entrambe le richieste non sono arrivate: poi partono insieme. */
    @Test
    void concurrentRequestsShouldSendASingleEmail() throws Exception {
        List<CompletableFuture<Integer>> requests = new TransactionTemplate(transactionManager).execute(status -> {
            assertThat(userAccessRepository.lockUserByEmail(EMAIL)).isPresent();
            List<CompletableFuture<Integer>> started = Stream.of("203.0.113.1", "203.0.113.2")
                .map(client -> CompletableFuture.supplyAsync(() -> requestReset(client)))
                .toList();
            started.forEach(request -> assertThatThrownBy(() -> request.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class));
            return started;
        });

        for (CompletableFuture<Integer> request : requests) {
            assertThat(request.get(10, TimeUnit.SECONDS)).isEqualTo(200);
        }
        ArgumentCaptor<MimeMessage> email = ArgumentCaptor.forClass(MimeMessage.class);
        verify(javaMailSender, times(1)).send(email.capture());
        assertThat(email.getValue().getContent().toString()).contains(storedUser().getResetKey());
    }

    private User storedUser() {
        return new TransactionTemplate(transactionManager).execute(status -> userAccessRepository.lockUserByLogin(LOGIN).orElseThrow());
    }

    private int requestReset(String client) {
        try {
            return mockMvc
                .perform(
                    post("/api/account/reset-password/init")
                        .content(EMAIL)
                        .with(request -> {
                            request.setRemoteAddr(client);
                            return request;
                        })
                )
                .andReturn()
                .getResponse()
                .getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private int finishReset(String key) throws Exception {
        KeyAndPasswordVM keyAndPassword = new KeyAndPasswordVM();
        keyAndPassword.setKey(key);
        keyAndPassword.setNewPassword("new password");
        return mockMvc
            .perform(
                post("/api/account/reset-password/finish")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(om.writeValueAsBytes(keyAndPassword))
            )
            .andReturn()
            .getResponse()
            .getStatus();
    }
}
