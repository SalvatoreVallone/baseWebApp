package com.basewebapp.web.rest.errors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxy;
import ch.qos.logback.core.read.ListAppender;
import com.basewebapp.domain.User;
import java.io.IOException;
import java.lang.reflect.Method;
import java.sql.SQLException;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.data.core.TypeInformation;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.method.annotation.ExceptionHandlerMethodResolver;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import tech.jhipster.config.JHipsterConstants;
import tech.jhipster.web.rest.errors.ProblemDetailWithCause;
import tech.jhipster.web.rest.errors.ProblemDetailWithCause.ProblemDetailWithCauseBuilder;

/** Dettagli mostrati al client da {@link ExceptionTranslator} secondo il profilo, senza contesto Spring. */
class ExceptionTranslatorTest {

    private static final String INTERNAL_MESSAGE =
        "org.apache.tomcat.util.http.fileupload.impl.FileSizeLimitExceededException: The field file exceeds its maximum size";

    private static final PropertyReferenceException INVALID_SORT = new PropertyReferenceException(
        "nonEsiste",
        TypeInformation.of(User.class),
        List.of()
    );

    private final Logger logger = (Logger) LoggerFactory.getLogger(ExceptionTranslator.class);

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    private Level initialLevel;

    @BeforeEach
    void captureTheLog() {
        initialLevel = logger.getLevel();
        logger.setLevel(Level.INFO);
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void releaseTheLog() {
        logger.detachAppender(appender);
        logger.setLevel(initialLevel);
    }

    @Test
    void shouldHideInternalClassNamesOfTheCauseInProduction() {
        ProblemDetailWithCause problem = translate(
            new MaxUploadSizeExceededException(1024, new IllegalStateException(INTERNAL_MESSAGE)),
            JHipsterConstants.SPRING_PROFILE_PRODUCTION
        );

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE.value());
        assertThat(problem.getDetail()).isEqualTo("Unexpected runtime exception");
    }

    @Test
    void shouldKeepTheMessageOfTheCauseInDevelopment() {
        ProblemDetailWithCause problem = translate(
            new MaxUploadSizeExceededException(1024, new IllegalStateException(INTERNAL_MESSAGE)),
            JHipsterConstants.SPRING_PROFILE_DEVELOPMENT
        );

        assertThat(problem.getDetail()).isEqualTo(INTERNAL_MESSAGE);
    }

    @Test
    void shouldKeepAClientErrorMessageWithoutClassNamesInProduction() {
        ProblemDetailWithCause problem = translate(
            new MaxUploadSizeExceededException(1024, new IllegalStateException("Plain message")),
            JHipsterConstants.SPRING_PROFILE_PRODUCTION
        );

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE.value());
        assertThat(problem.getDetail()).isEqualTo("Plain message");
    }

    /** B11: host, indirizzi e codice interni non hanno la forma di un nome di classe. */
    @ParameterizedTest
    @MethodSource("serverErrors")
    void shouldHideTheMessageOfAServerErrorOnlyInProduction(Throwable error, String message) {
        ProblemDetailWithCause production = translate(error, JHipsterConstants.SPRING_PROFILE_PRODUCTION);
        assertThat(production.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
        assertThat(production.getDetail()).isEqualTo("Unexpected runtime exception");

        assertThat(translate(error, JHipsterConstants.SPRING_PROFILE_DEVELOPMENT).getDetail()).isEqualTo(message);
    }

    static Stream<Arguments> serverErrors() {
        String database = "HikariPool-1 - Connection to db.internal:5432 refused";
        String service = "I/O error on POST request for \"https://inference.internal:8000/infer\": Connection refused";
        String code = "Cannot invoke \"String.length()\" because \"s\" is null";
        return Stream.of(
            Arguments.of(new CannotCreateTransactionException("Could not open JPA EntityManager", new SQLException(database)), database),
            Arguments.of(new IllegalStateException("Inference failed", new IOException(service)), service),
            Arguments.of(new NullPointerException(code), code)
        );
    }

    /** Un testo scritto di proposito nel problema resta, anche con un errore del server. */
    @Test
    void shouldKeepTheDetailWrittenInTheProblem() {
        ProblemDetailWithCause body = ProblemDetailWithCauseBuilder.instance()
            .withStatus(HttpStatus.SERVICE_UNAVAILABLE.value())
            .withDetail("Closed for maintenance")
            .build();

        ProblemDetailWithCause problem = translate(
            new ErrorResponseException(HttpStatus.SERVICE_UNAVAILABLE, body, null),
            JHipsterConstants.SPRING_PROFILE_PRODUCTION
        );

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE.value());
        assertThat(problem.getDetail()).isEqualTo("Closed for maintenance");
    }

    @Test
    void shouldAnswerConflictWhenTheCauseIsAConcurrencyFailure() {
        ProblemDetailWithCause problem = translate(
            new IllegalStateException("wrapper", new OptimisticLockingFailureException("update jhi_user set login=?")),
            JHipsterConstants.SPRING_PROFILE_PRODUCTION
        );

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(problem.getProperties()).containsEntry("message", ErrorConstants.ERR_CONCURRENCY_FAILURE);
        assertThat(problem.getDetail()).isEqualTo("Failure during data access");
    }

    @Test
    void shouldNotShowTablesOrConstraintsInAnyProfile() {
        for (String profile : new String[] { JHipsterConstants.SPRING_PROFILE_DEVELOPMENT, JHipsterConstants.SPRING_PROFILE_PRODUCTION }) {
            ProblemDetailWithCause problem = translate(
                new DataIntegrityViolationException("could not execute statement", new IllegalStateException("violates ux_user_email")),
                profile
            );

            assertThat(problem.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
            assertThat(problem.getDetail()).isEqualTo("The operation conflicts with existing data");
        }
    }

    /** B11: la risposta è generica, quindi l'eccezione deve restare nel log anche al livello di produzione. */
    @Test
    void shouldLogEveryServerErrorOnceWithTheException() throws Exception {
        Exception unexpected = new IllegalStateException("db.internal refused");
        Exception chosenStatus = new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Closed", new IOException("down"));

        assertThat(respond(unexpected).getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(respond(chosenStatus).getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);

        assertThat(appender.list)
            .extracting(ILoggingEvent::getLevel, ILoggingEvent::getFormattedMessage, event ->
                ((ThrowableProxy) event.getThrowableProxy()).getThrowable()
            )
            .containsExactly(
                tuple(Level.ERROR, "Request failed with status 500", unexpected),
                tuple(Level.ERROR, "Request failed with status 503", chosenStatus)
            );
    }

    @Test
    void shouldLogAnInvalidSortInOneLineWithoutTheQuery() throws Exception {
        assertThat(respond(new IllegalArgumentException(INVALID_SORT)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        assertThat(appender.list).hasSize(1);
        ILoggingEvent event = appender.list.getFirst();
        assertThat(event.getLevel()).isEqualTo(Level.WARN);
        assertThat(event.getFormattedMessage()).isEqualTo("Request rejected: invalid sort property");
        assertThat(event.getThrowableProxy()).isNull();
    }

    /** I messaggi degli errori del client possono contenere i valori ricevuti, password comprese. */
    @Test
    void shouldNotLogTheOtherClientErrors() throws Exception {
        logger.setLevel(Level.TRACE);

        respond(new HttpMessageNotReadableException("Cannot read \"secret\"", new MockHttpInputMessage(new byte[0])));

        assertThat(appender.list).isEmpty();
    }

    /** Uno stato scelto dall'applicazione non diventa un errore di ordinamento per colpa della causa. */
    @Test
    void shouldKeepTheStatusChosenByTheApplicationWithAnInvalidSortAsCause() throws Exception {
        ResponseEntity<Object> response = respond(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Closed", INVALID_SORT));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(((ProblemDetailWithCause) response.getBody()).getDetail()).isEqualTo("Unexpected runtime exception");
        assertThat(appender.list).extracting(ILoggingEvent::getLevel).containsExactly(Level.ERROR);
    }

    /** Sceglie il metodo come Spring: le eccezioni di Spring MVC passano da {@code handleException}, le altre dal nostro. */
    private static ResponseEntity<Object> respond(Exception error) throws Exception {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(JHipsterConstants.SPRING_PROFILE_PRODUCTION);
        ServletWebRequest request = new ServletWebRequest(new MockHttpServletRequest("POST", "/api/test"), new MockHttpServletResponse());
        ExceptionTranslator translator = new ExceptionTranslator(environment);
        Method method = new ExceptionHandlerMethodResolver(ExceptionTranslator.class).resolveMethod(error);
        return method.getName().equals("handleAnyException")
            ? translator.handleAnyException(error, request)
            : translator.handleException(error, request);
    }

    private static ProblemDetailWithCause translate(Throwable error, String profile) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profile);
        ServletWebRequest request = new ServletWebRequest(new MockHttpServletRequest("POST", "/api/test"));
        return new ExceptionTranslator(environment).wrapAndCustomizeProblem(error, request);
    }
}
