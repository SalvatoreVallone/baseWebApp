package com.basewebapp.web.rest.errors;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import tech.jhipster.config.JHipsterConstants;
import tech.jhipster.web.rest.errors.ProblemDetailWithCause;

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
    void shouldKeepAMessageWithoutClassNamesInProduction() {
        ProblemDetailWithCause problem = translate(
            new IllegalStateException("wrapper", new IllegalArgumentException("Plain message")),
            JHipsterConstants.SPRING_PROFILE_PRODUCTION
        );

        assertThat(problem.getDetail()).isEqualTo("Plain message");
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
