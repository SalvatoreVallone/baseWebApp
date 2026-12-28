package com.basewebapp.web.rest.errors;

import com.basewebapp.service.RoleException;
import java.io.Serial;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;
import tech.jhipster.web.rest.errors.ProblemDetailWithCause.ProblemDetailWithCauseBuilder;

/**
 * Modifica dei ruoli rifiutata (B9b): {@code 422} se i dati inviati non rispettano le regole dell'albero, {@code 409} se
 * il rifiuto dipende da ciò che esiste già, {@code 404} se il ruolo non c'è,
 * {@code 403} se chi modifica non può assegnarlo (B9c). I dati del messaggio sono in {@code params}.
 */
@SuppressWarnings("java:S110") // Inheritance tree of classes should not be too deep
public class RoleRejectedException extends ErrorResponseException {

    @Serial
    private static final long serialVersionUID = 1L;

    public RoleRejectedException(RoleException cause) {
        this(cause, status(cause.getReason()));
    }

    private RoleRejectedException(RoleException cause, HttpStatus status) {
        super(
            status,
            ProblemDetailWithCauseBuilder.instance()
                .withStatus(status.value())
                .withType(ErrorConstants.ROLE_TYPE)
                .withTitle(status.getReasonPhrase())
                .withDetail(cause.getMessage())
                .withProperty("message", messageKey(cause.getReason()))
                .withProperty("params", cause.getParams())
                .build(),
            cause
        );
    }

    /**
     * Lo stato della risposta.
     *
     * @param reason il motivo del rifiuto
     * @return {@code 403}, {@code 404}, {@code 409} o {@code 422}
     */
    private static HttpStatus status(RoleException.Reason reason) {
        return switch (reason) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case NOT_BELOW, NOT_TOGETHER -> HttpStatus.FORBIDDEN;
            case SYSTEM, NAME_EXISTS, CASCADE_NOT_CONFIRMED, HAS_CHILDREN, ASSIGNED -> HttpStatus.CONFLICT;
            case
                NOT_ASSIGNABLE,
                PARENT_NOT_FOUND,
                CYCLE,
                PERMISSION_UNKNOWN,
                PERMISSION_NOT_IN_PARENT,
                ADMINISTRATOR_NOT_CONFIRMED -> HttpStatus.UNPROCESSABLE_CONTENT;
        };
    }

    /**
     * La chiave del messaggio, tradotta dal client.
     *
     * @param reason il motivo del rifiuto
     * @return la chiave, diversa per ogni motivo tranne i due casi di ruolo inesistente
     */
    private static String messageKey(RoleException.Reason reason) {
        return switch (reason) {
            case NOT_FOUND, NOT_ASSIGNABLE -> ErrorConstants.ERR_ROLE_NOT_FOUND;
            case NOT_BELOW -> ErrorConstants.ERR_ROLE_NOT_ASSIGNABLE;
            case NOT_TOGETHER -> ErrorConstants.ERR_ROLES_NOT_TOGETHER;
            case SYSTEM -> ErrorConstants.ERR_ROLE_SYSTEM;
            case NAME_EXISTS -> ErrorConstants.ERR_ROLE_NAME_EXISTS;
            case PARENT_NOT_FOUND -> ErrorConstants.ERR_ROLE_PARENT_NOT_FOUND;
            case CYCLE -> ErrorConstants.ERR_ROLE_CYCLE;
            case PERMISSION_UNKNOWN -> ErrorConstants.ERR_ROLE_PERMISSION_UNKNOWN;
            case PERMISSION_NOT_IN_PARENT -> ErrorConstants.ERR_ROLE_PERMISSION_NOT_IN_PARENT;
            case ADMINISTRATOR_NOT_CONFIRMED -> ErrorConstants.ERR_ROLE_ADMINISTRATOR_NOT_CONFIRMED;
            case CASCADE_NOT_CONFIRMED -> ErrorConstants.ERR_ROLE_CASCADE_NOT_CONFIRMED;
            case HAS_CHILDREN -> ErrorConstants.ERR_ROLE_HAS_CHILDREN;
            case ASSIGNED -> ErrorConstants.ERR_ROLE_ASSIGNED;
        };
    }
}
