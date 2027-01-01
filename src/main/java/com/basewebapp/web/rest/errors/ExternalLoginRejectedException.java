package com.basewebapp.web.rest.errors;

import com.basewebapp.service.externallogin.ExternalLoginException;
import java.io.Serial;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;
import tech.jhipster.web.rest.errors.ProblemDetailWithCause.ProblemDetailWithCauseBuilder;

/**
 * Accesso o collegamento con un provider esterno rifiutato (B13). Mai {@code 401}: il client farebbe uscire l'utente.
 */
@SuppressWarnings("java:S110") // Inheritance tree of classes should not be too deep
public class ExternalLoginRejectedException extends ErrorResponseException {

    @Serial
    private static final long serialVersionUID = 1L;

    public ExternalLoginRejectedException(ExternalLoginException cause) {
        this(cause, status(cause.getReason()));
    }

    private ExternalLoginRejectedException(ExternalLoginException cause, HttpStatus status) {
        super(
            status,
            ProblemDetailWithCauseBuilder.instance()
                .withStatus(status.value())
                .withType(ErrorConstants.EXTERNAL_LOGIN_TYPE)
                .withTitle(status.getReasonPhrase())
                .withDetail(cause.getMessage())
                .withProperty("message", messageKey(cause.getReason()))
                .build(),
            cause
        );
    }

    /**
     * Lo stato della risposta.
     *
     * @param reason il motivo del rifiuto
     * @return {@code 400}, {@code 403}, {@code 404} o {@code 409}
     */
    private static HttpStatus status(ExternalLoginException.Reason reason) {
        return switch (reason) {
            case UNKNOWN_PROVIDER -> HttpStatus.NOT_FOUND;
            case EXPIRED, OTHER_USER, CANCELLED, FAILED -> HttpStatus.BAD_REQUEST;
            case NOT_ALLOWED, ADMINISTRATOR -> HttpStatus.FORBIDDEN;
            case IN_USE, ALREADY_LINKED -> HttpStatus.CONFLICT;
        };
    }

    /**
     * La chiave del messaggio, tradotta dal client.
     *
     * @param reason il motivo del rifiuto
     * @return la chiave
     */
    private static String messageKey(ExternalLoginException.Reason reason) {
        return switch (reason) {
            case UNKNOWN_PROVIDER -> ErrorConstants.ERR_NOT_FOUND;
            case EXPIRED, OTHER_USER -> ErrorConstants.ERR_EXTERNAL_LOGIN_EXPIRED;
            case CANCELLED -> ErrorConstants.ERR_EXTERNAL_LOGIN_CANCELLED;
            case FAILED -> ErrorConstants.ERR_EXTERNAL_LOGIN_FAILED;
            case NOT_ALLOWED -> ErrorConstants.ERR_EXTERNAL_LOGIN_NOT_ALLOWED;
            case IN_USE -> ErrorConstants.ERR_EXTERNAL_IDENTITY_IN_USE;
            case ALREADY_LINKED -> ErrorConstants.ERR_EXTERNAL_IDENTITY_ALREADY_LINKED;
            case ADMINISTRATOR -> ErrorConstants.ERR_EXTERNAL_IDENTITY_ADMINISTRATOR;
        };
    }
}
