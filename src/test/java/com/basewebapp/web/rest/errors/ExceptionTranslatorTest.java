package com.basewebapp.web.rest.errors;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.sql.SQLException;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import tech.jhipster.config.JHipsterConstants;
import tech.jhipster.web.rest.errors.ProblemDetailWithCause;
import tech.jhipster.web.rest.errors.ProblemDetailWithCause.ProblemDetailWithCauseBuilder;

/** Dettagli mostrati al client da {@link ExceptionTranslator} secondo il profilo, senza contesto Spring. */
class ExceptionTranslatorTest {

    private static final String INTERNAL_MESSAGE =
        "org.apache.tomcat.util.http.fileupload.impl.FileSizeLimitExceededException: The field file exceeds its maximum size";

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

    private static ProblemDetailWithCause translate(Throwable error, String profile) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profile);
        ServletWebRequest request = new ServletWebRequest(new MockHttpServletRequest("POST", "/api/test"));
        return new ExceptionTranslator(environment).wrapAndCustomizeProblem(error, request);
    }
}
