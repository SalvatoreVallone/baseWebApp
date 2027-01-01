package com.basewebapp.web.rest.errors;

import static org.springframework.core.annotation.AnnotatedElementUtils.findMergedAnnotation;

import com.basewebapp.service.LastAdminException;
import com.basewebapp.service.RoleException;
import com.basewebapp.service.UsernameAlreadyUsedException;
import com.basewebapp.service.externallogin.ExternalLoginException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.net.URI;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.hibernate.query.sqm.UnknownPathException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tech.jhipster.config.JHipsterConstants;
import tech.jhipster.web.rest.errors.ProblemDetailWithCause;
import tech.jhipster.web.rest.errors.ProblemDetailWithCause.ProblemDetailWithCauseBuilder;
import tech.jhipster.web.util.HeaderUtil;

/**
 * Controller advice to translate the server side exceptions to client-friendly json structures.
 * The error response follows RFC7807 - Problem Details for HTTP APIs (https://tools.ietf.org/html/rfc7807).
 */
@ControllerAdvice
public class ExceptionTranslator extends ResponseEntityExceptionHandler {

    private static final String FIELD_ERRORS_KEY = "fieldErrors";
    private static final String MESSAGE_KEY = "message";
    private static final String PATH_KEY = "path";
    private static final boolean CAUSAL_CHAIN_ENABLED = false;
    private static final Pattern QUALIFIED_CLASS_NAME = Pattern.compile("\\b[a-z_][a-z0-9_]*+(?:\\.[a-z_][a-z0-9_]*+)*+\\.[A-Z]");

    private static final Logger LOG = LoggerFactory.getLogger(ExceptionTranslator.class);

    @Value("${jhipster.clientApp.name:baseWebApp}")
    private String applicationName;

    private final Environment env;

    public ExceptionTranslator(Environment env) {
        this.env = env;
    }

    /**
     * Translates every exception without a more specific handler. The errors of the client are logged only at debug level, those
     * of the server by {@link #handleExceptionInternal}.
     *
     * @param ex the exception thrown while handling the request.
     * @param request the current request.
     * @return the response with the problem in the body and, for a {@link BadRequestAlertException}, the alert headers.
     */
    @ExceptionHandler
    public ResponseEntity<Object> handleAnyException(Throwable ex, NativeWebRequest request) {
        ProblemDetailWithCause pdCause = wrapAndCustomizeProblem(ex, request);
        if (pdCause.getStatus() < HttpStatus.INTERNAL_SERVER_ERROR.value()) {
            LOG.debug("Converting Exception to Problem Details:", ex);
        }
        return handleExceptionInternal((Exception) ex, pdCause, buildHeaders(ex), HttpStatusCode.valueOf(pdCause.getStatus()), request);
    }

    @SuppressWarnings("java:S2638")
    @Nullable
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
        Exception ex,
        @Nullable Object body,
        HttpHeaders headers,
        HttpStatusCode statusCode,
        WebRequest request
    ) {
        logException(ex, statusCode);
        body = body == null ? wrapAndCustomizeProblem(ex, (NativeWebRequest) request) : body;
        return super.handleExceptionInternal(ex, body, headers, statusCode, request);
    }

    /**
     * Logs what the response does not say (B11): the exception of every server error, and one line without the text of the query
     * for a sort property that does not exist. The other client errors are left out: their messages can contain the values
     * received, passwords included. The address is not logged, its query can contain a key.
     *
     * @param ex the exception being translated.
     * @param statusCode the status of the response.
     */
    private void logException(Exception ex, HttpStatusCode statusCode) {
        if (statusCode.is5xxServerError()) {
            LOG.error("Request failed with status {}", statusCode.value(), ex);
        } else if (isInvalidSort(ex, statusCode.value())) {
            LOG.warn("Request rejected: invalid sort property");
        }
    }

    /**
     * Builds the complete problem of an exception.
     *
     * @param ex the exception to translate.
     * @param request the current request, used for the path.
     * @return the problem to send to the client.
     */
    protected ProblemDetailWithCause wrapAndCustomizeProblem(Throwable ex, NativeWebRequest request) {
        return customizeProblem(getProblemDetailWithCause(ex), ex, request);
    }

    /**
     * Chooses the starting problem of an exception: the one of the matching web exception for those of the service layer, a
     * generic "Invalid credentials" for the authentication errors, so that they do not reveal which users exist, the one
     * already in the exception if it is a {@link ProblemDetailWithCause}, otherwise a new one with only the status.
     *
     * @param ex the exception to translate.
     * @return the problem, still to be completed.
     */
    private ProblemDetailWithCause getProblemDetailWithCause(Throwable ex) {
        if (ex instanceof UsernameAlreadyUsedException) return (ProblemDetailWithCause) new LoginAlreadyUsedException().getBody();
        // Nome qualificato: omonima di EmailAlreadyUsedException di questo package.
        if (
            ex instanceof com.basewebapp.service.EmailAlreadyUsedException
        ) return (ProblemDetailWithCause) new EmailAlreadyUsedException().getBody();
        // Nome qualificato: omonima di InvalidPasswordException di questo package.
        if (
            ex instanceof com.basewebapp.service.InvalidPasswordException
        ) return (ProblemDetailWithCause) new InvalidPasswordException().getBody();
        if (ex instanceof LastAdminException) return (ProblemDetailWithCause) new LastAdminRequiredException().getBody();
        if (ex instanceof RoleException roleException) return (ProblemDetailWithCause) new RoleRejectedException(roleException).getBody();
        if (ex instanceof ExternalLoginException externalLoginException) {
            return (ProblemDetailWithCause) new ExternalLoginRejectedException(externalLoginException).getBody();
        }

        if (ex instanceof AuthenticationException) {
            // Ensure no information about existing users is revealed via failed authentication attempts
            return ProblemDetailWithCauseBuilder.instance()
                .withStatus(toStatus(ex).value())
                .withTitle("Unauthorized")
                .withDetail("Invalid credentials")
                .build();
        }
        if (
            ex instanceof ErrorResponseException exp && exp.getBody() instanceof ProblemDetailWithCause problemDetailWithCause
        ) return problemDetailWithCause;
        return ProblemDetailWithCauseBuilder.instance().withStatus(toStatus(ex).value()).build();
    }

    /**
     * Completes a problem with the fields the client expects: type, title, detail, message key, path and invalid fields. What is
     * already there is kept, except title and cause, which are always computed.
     *
     * @param problem the problem to complete, modified in place.
     * @param err the exception it describes.
     * @param request the current request; if null the path is {@code about:blank}.
     * @return the same problem.
     */
    protected ProblemDetailWithCause customizeProblem(ProblemDetailWithCause problem, Throwable err, NativeWebRequest request) {
        if (problem.getStatus() <= 0) problem.setStatus(toStatus(err));

        if (problem.getType() == null || problem.getType().equals(URI.create("about:blank"))) problem.setType(getMappedType(err));

        // higher precedence to Custom/ResponseStatus types
        String title = extractTitle(err, problem.getStatus());
        String problemTitle = problem.getTitle();
        if (problemTitle == null || !problemTitle.equals(title)) {
            problem.setTitle(title);
        }

        if (problem.getDetail() == null) {
            // higher precedence to cause
            problem.setDetail(getCustomizedErrorDetails(err, problem.getStatus()));
        }

        Map<String, Object> problemProperties = problem.getProperties();
        if (problemProperties == null || !problemProperties.containsKey(MESSAGE_KEY)) problem.setProperty(
            MESSAGE_KEY,
            getMappedMessageKey(err) != null ? getMappedMessageKey(err) : "error.http." + problem.getStatus()
        );

        if (problemProperties == null || !problemProperties.containsKey(PATH_KEY)) problem.setProperty(PATH_KEY, getPathValue(request));

        if (
            err instanceof MethodArgumentNotValidException fieldException &&
            (problemProperties == null || !problemProperties.containsKey(FIELD_ERRORS_KEY))
        ) problem.setProperty(FIELD_ERRORS_KEY, getFieldErrors(fieldException));

        problem.setCause(buildCause(err.getCause(), request).orElse(null));

        return problem;
    }

    /**
     * Chooses the title of the problem.
     *
     * @param err the exception to describe.
     * @param statusCode the status of the response.
     * @return the title of the validation errors, or the one that comes from the status.
     */
    private String extractTitle(Throwable err, int statusCode) {
        return getCustomizedTitle(err) != null ? getCustomizedTitle(err) : extractTitleForResponseStatus(err, statusCode);
    }

    /**
     * Lists the invalid fields of a request body.
     *
     * @param ex the validation error.
     * @return one entry for each error, with the name of the object without the {@code DTO} suffix. The message is the code of
     *     the error if the value has the wrong type or the constraint has no message.
     */
    private List<FieldErrorVM> getFieldErrors(MethodArgumentNotValidException ex) {
        return ex
            .getBindingResult()
            .getFieldErrors()
            .stream()
            .map(f ->
                new FieldErrorVM(
                    f.getObjectName().replaceFirst("DTO$", ""),
                    f.getField(),
                    f.isBindingFailure() || StringUtils.isBlank(f.getDefaultMessage()) ? f.getCode() : f.getDefaultMessage()
                )
            )
            .toList();
    }

    /**
     * Gets the title from the {@link ResponseStatus} of the exception or, without one, from the HTTP status.
     *
     * @param err the exception to describe.
     * @param statusCode the status of the response, one of the standard ones.
     * @return the reason in the annotation, empty if it is not set, or the standard text of the status.
     */
    private String extractTitleForResponseStatus(Throwable err, int statusCode) {
        var specialStatus = extractResponseStatus(err);
        return specialStatus == null ? HttpStatus.valueOf(statusCode).getReasonPhrase() : specialStatus.reason();
    }

    /**
     * Gets the path requested by the client.
     *
     * @param request the current request.
     * @return the path, still encoded and without the query; empty if it is not a servlet request.
     */
    private String extractURI(NativeWebRequest request) {
        HttpServletRequest nativeRequest = request.getNativeRequest(HttpServletRequest.class);
        return nativeRequest != null ? nativeRequest.getRequestURI() : StringUtils.EMPTY;
    }

    /**
     * Chooses the status of an exception: the one it carries, then the one mapped here, then the one of its
     * {@link ResponseStatus}.
     *
     * @param throwable the exception to translate.
     * @return the status, {@code 500 (Internal Server Error)} if nothing says otherwise.
     */
    private HttpStatus toStatus(final Throwable throwable) {
        // Let the ErrorResponse take this responsibility
        if (throwable instanceof ErrorResponse err) return HttpStatus.valueOf(err.getBody().getStatus());

        return Optional.ofNullable(getMappedStatus(throwable)).orElse(
            Optional.ofNullable(resolveResponseStatus(throwable)).map(ResponseStatus::value).orElse(HttpStatus.INTERNAL_SERVER_ERROR)
        );
    }

    /**
     * Looks for the {@link ResponseStatus} that gives the title.
     *
     * @param throwable the exception to inspect.
     * @return the annotation, null if there is none.
     */
    private ResponseStatus extractResponseStatus(final Throwable throwable) {
        return resolveResponseStatus(throwable);
    }

    /**
     * Looks for {@link ResponseStatus} on the class of the exception and then, one after the other, on those of its causes.
     *
     * @param type the exception to inspect.
     * @return the first annotation found, null if there is none.
     */
    private ResponseStatus resolveResponseStatus(final Throwable type) {
        final ResponseStatus candidate = findMergedAnnotation(type.getClass(), ResponseStatus.class);
        return candidate == null && type.getCause() != null ? resolveResponseStatus(type.getCause()) : candidate;
    }

    /**
     * Chooses the type of a problem that does not have one.
     *
     * @param err the exception to describe.
     * @return the type of the validation errors, or the generic one.
     */
    private URI getMappedType(Throwable err) {
        if (
            err instanceof MethodArgumentNotValidException || err instanceof ConstraintViolationException
        ) return ErrorConstants.CONSTRAINT_VIOLATION_TYPE;
        return ErrorConstants.DEFAULT_TYPE;
    }

    /**
     * Chooses the message key, translated by the client.
     *
     * @param err the exception to describe.
     * @return the key, null if the exception has none of its own and the one of the status is needed.
     */
    private String getMappedMessageKey(Throwable err) {
        if (err instanceof MethodArgumentNotValidException || err instanceof ConstraintViolationException) {
            return ErrorConstants.ERR_VALIDATION;
        } else if (isConcurrencyFailure(err)) {
            return ErrorConstants.ERR_CONCURRENCY_FAILURE;
        } else if (err instanceof DataIntegrityViolationException) {
            return ErrorConstants.ERR_DATA_INTEGRITY;
        }
        return null;
    }

    /**
     * Gets the title of the validation errors.
     *
     * @param err the exception to describe.
     * @return the title, null for any other exception.
     */
    private String getCustomizedTitle(Throwable err) {
        if (
            err instanceof MethodArgumentNotValidException || err instanceof ConstraintViolationException
        ) return "Method argument not valid";
        return null;
    }

    /**
     * Chooses the detail, without exposing how the application is made: in the "prod" profile the messages of the frameworks,
     * those of the server errors and those with the name of a class become a generic text. Data integrity errors and the sort
     * errors answered with 400 are generic in every profile.
     *
     * @param err the exception to describe.
     * @param statusCode the status of the response.
     * @return the message of the cause or, without a cause, of the exception; null if it has none or if the problem of the
     *     exception already says everything.
     */
    private String getCustomizedErrorDetails(Throwable err, int statusCode) {
        // The message of such an exception is its whole body, the message key of the problem tells the error
        if (err instanceof ErrorResponseException exp && exp.getBody() instanceof ProblemDetailWithCause) return null;

        // In ogni profilo: il messaggio del database cita tabelle, colonne, vincoli e valori
        if (err instanceof DataIntegrityViolationException) return "The operation conflicts with existing data";

        // In ogni profilo: il messaggio cita l'entità e, con le relazioni, tutta la query
        if (isInvalidSort(err, statusCode)) return "Invalid sort property";

        String message = err.getCause() != null ? err.getCause().getMessage() : err.getMessage();
        Collection<String> activeProfiles = List.of(env.getActiveProfiles());
        if (activeProfiles.contains(JHipsterConstants.SPRING_PROFILE_PRODUCTION)) {
            if (err instanceof HttpMessageConversionException) return "Unable to convert http message";
            if (err instanceof DataAccessException || isConcurrencyFailure(err)) return "Failure during data access";
            // B11: un errore del server può citare host, indirizzi interni e codice
            if (statusCode >= HttpStatus.INTERNAL_SERVER_ERROR.value() || containsPackageName(message)) {
                return "Unexpected runtime exception";
            }
        }
        return message;
    }

    /**
     * Gets the status of the exceptions that Spring would translate differently.
     *
     * @param err the exception to translate.
     * @return the status, null if the exception is not mapped here.
     */
    private HttpStatus getMappedStatus(Throwable err) {
        // Where we disagree with Spring defaults
        if (err instanceof AccessDeniedException) return HttpStatus.FORBIDDEN;
        if (isConcurrencyFailure(err)) return HttpStatus.CONFLICT;
        if (isInvalidSort(err)) return HttpStatus.BAD_REQUEST;
        // Record ancora riferito da altri, valore duplicato, colonna obbligatoria vuota
        if (err instanceof DataIntegrityViolationException) return HttpStatus.CONFLICT;
        if (err instanceof AuthenticationException) return HttpStatus.UNAUTHORIZED;
        if (err instanceof ConstraintViolationException) return HttpStatus.BAD_REQUEST;
        return null;
    }

    /**
     * Tells if two changes of the same data collided, so that trying again makes sense.
     *
     * @param err the exception to inspect.
     * @return true if it is a concurrency failure or is directly caused by one.
     */
    private boolean isConcurrencyFailure(Throwable err) {
        return err instanceof ConcurrencyFailureException || err.getCause() instanceof ConcurrencyFailureException;
    }

    /**
     * Tells if the client asked to sort by a property that does not exist (B11). Spring Data finds it by itself, except for the
     * queries written by hand, such as those of the generated entities with relationships: there Hibernate does.
     *
     * @param err the exception to inspect, with all its causes.
     * @return true if it does.
     */
    private boolean isInvalidSort(Throwable err) {
        return (
            ExceptionUtils.indexOfType(err, PropertyReferenceException.class) >= 0 ||
            ExceptionUtils.indexOfType(err, UnknownPathException.class) >= 0
        );
    }

    /**
     * Tells if the response is the one for a sort property that does not exist. An exception that chose another status, for
     * example 503, keeps it and is treated like the others.
     *
     * @param err the exception to inspect, with all its causes.
     * @param statusCode the status of the response.
     * @return true if it is.
     */
    private boolean isInvalidSort(Throwable err, int statusCode) {
        return statusCode == HttpStatus.BAD_REQUEST.value() && isInvalidSort(err);
    }

    /**
     * Gets the path to write in the problem.
     *
     * @param request the current request, null if there is none.
     * @return the path requested, or {@code about:blank} without a request.
     */
    private URI getPathValue(NativeWebRequest request) {
        if (request == null) return URI.create("about:blank");
        return URI.create(extractURI(request));
    }

    /**
     * Creates the headers with which the client shows an alert.
     *
     * @param err the exception to translate.
     * @return the headers, null if it is not a {@link BadRequestAlertException}.
     */
    private HttpHeaders buildHeaders(Throwable err) {
        return err instanceof BadRequestAlertException badRequestAlertException
            ? HeaderUtil.createFailureAlert(
                  applicationName,
                  true,
                  badRequestAlertException.getEntityName(),
                  badRequestAlertException.getErrorKey(),
                  badRequestAlertException.getMessage()
              )
            : null;
    }

    /**
     * Describes the cause of an exception as a nested problem. It is off by default, because the causes can show internal
     * details: see {@code CAUSAL_CHAIN_ENABLED}.
     *
     * @param throwable the cause, null if there is none.
     * @param request the current request.
     * @return the problem of the cause, empty if there is no cause or the chain is off.
     */
    public Optional<ProblemDetailWithCause> buildCause(final Throwable throwable, NativeWebRequest request) {
        if (throwable != null && isCausalChainEnabled()) {
            return Optional.of(customizeProblem(getProblemDetailWithCause(throwable), throwable, request));
        }
        return Optional.empty();
    }

    private boolean isCausalChainEnabled() {
        // Customize as per the needs
        return CAUSAL_CHAIN_ENABLED;
    }

    /**
     * Tells if a message contains the qualified name of a class, for example {@code org.hibernate.HibernateException}.
     *
     * @param message the message to check, null if the exception has none.
     * @return true if it does.
     */
    private boolean containsPackageName(String message) {
        return message != null && QUALIFIED_CLASS_NAME.matcher(message).find();
    }
}
