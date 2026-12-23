package com.basewebapp.web.rest.errors;

import java.io.Serial;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;
import tech.jhipster.web.rest.errors.ProblemDetailWithCause.ProblemDetailWithCauseBuilder;

/** {@code 409}: deve restare almeno un amministratore attivo (B9). */
@SuppressWarnings("java:S110") // Inheritance tree of classes should not be too deep
public class LastAdminRequiredException extends ErrorResponseException {

    @Serial
    private static final long serialVersionUID = 1L;

    public LastAdminRequiredException() {
        super(
            HttpStatus.CONFLICT,
            ProblemDetailWithCauseBuilder.instance()
                .withStatus(HttpStatus.CONFLICT.value())
                .withType(ErrorConstants.LAST_ADMIN_TYPE)
                .withTitle(HttpStatus.CONFLICT.getReasonPhrase())
                .withProperty("message", ErrorConstants.ERR_LAST_ADMIN)
                .build(),
            null
        );
    }
}
