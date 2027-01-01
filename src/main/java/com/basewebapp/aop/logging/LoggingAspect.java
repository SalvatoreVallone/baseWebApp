package com.basewebapp.aop.logging;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.AfterThrowing;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.CodeSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.ResponseEntity;
import tech.jhipster.config.JHipsterConstants;

/**
 * Aspect for logging execution of service and repository Spring components.
 *
 * By default, it only runs with the "dev" profile. Passwords, keys, tokens and emails are recognized by the name of the argument, or of
 * the method that returns them, and replaced with {@code ***} (B11).
 */
@Aspect
public class LoggingAspect {

    private static final String MASK = "***";

    /**
     * {@code content} è il testo di un'email, che contiene il link con la chiave. Da {@code state} in poi: i valori di un
     * accesso con un provider esterno (B13).
     */
    private static final List<String> SENSITIVE_WORDS = List.of(
        "password",
        "key",
        "token",
        "secret",
        "content",
        "state",
        "nonce",
        "verifier",
        "ticket",
        "subject",
        "email"
    );

    private final Environment env;

    public LoggingAspect(Environment env) {
        this.env = env;
    }

    /**
     * Pointcut that matches all repositories, services and Web REST endpoints.
     */
    @Pointcut(
        """
        within(@org.springframework.stereotype.Repository *)
        || within(@org.springframework.stereotype.Service *)
        || within(@org.springframework.web.bind.annotation.RestController *)
        """
    )
    public void springBeanPointcut() {
        // Method is empty as this is just a Pointcut, the implementations are in the advice methods.
    }

    /**
     * Pointcut that matches all Spring beans in the application's main packages.
     */
    @Pointcut(
        """
        within(com.basewebapp.repository..*)
        || within(com.basewebapp.service..*)
        || within(com.basewebapp.web.rest..*)
        """
    )
    public void applicationPackagePointcut() {
        // Method is empty as this is just a Pointcut, the implementations are in the advice methods.
    }

    /**
     * Retrieves the {@link Logger} associated to the given {@link JoinPoint}.
     *
     * @param joinPoint join point we want the logger for.
     * @return {@link Logger} associated to the given {@link JoinPoint}.
     */
    private Logger logger(JoinPoint joinPoint) {
        return LoggerFactory.getLogger(joinPoint.getSignature().getDeclaringTypeName());
    }

    /**
     * Advice that logs methods throwing exceptions.
     *
     * @param joinPoint join point for advice.
     * @param e exception.
     */
    @AfterThrowing(pointcut = "applicationPackagePointcut() && springBeanPointcut()", throwing = "e")
    public void logAfterThrowing(JoinPoint joinPoint, Throwable e) {
        logException(joinPoint, e);
    }

    /**
     * Advice that logs when a method is entered and exited.
     *
     * @param joinPoint join point for advice.
     * @return result.
     * @throws Throwable rethrows the exception thrown by the advised method.
     */
    @Around("applicationPackagePointcut() && springBeanPointcut()")
    public Object logAround(ProceedingJoinPoint joinPoint) throws Throwable {
        var log = logger(joinPoint);
        if (log.isDebugEnabled()) {
            log.debug("Enter: {}() with argument[s] = {}", joinPoint.getSignature().getName(), describeArguments(joinPoint));
        }
        try {
            Object result = joinPoint.proceed();
            logExit(log, joinPoint, result);
            return result;
        } catch (IllegalArgumentException e) {
            logIllegalArgument(log, joinPoint);
            throw e;
        }
    }

    /**
     * Logs the result of a method, only at debug level: it may hold user data.
     *
     * @param log the logger of the class that declares the method.
     * @param joinPoint the method that returned.
     * @param result the value returned, null for a void method.
     */
    private void logExit(Logger log, JoinPoint joinPoint, Object result) {
        if (log.isDebugEnabled()) {
            log.debug("Exit: {}() with result = {}", joinPoint.getSignature().getName(), describeResult(joinPoint, result));
        }
    }

    /**
     * Logs the arguments that made a method throw an {@link IllegalArgumentException}.
     *
     * @param log the logger of the class that declares the method.
     * @param joinPoint the method that threw the exception.
     */
    private void logIllegalArgument(Logger log, JoinPoint joinPoint) {
        if (log.isErrorEnabled()) {
            log.error("Illegal argument: {} in {}()", describeArguments(joinPoint), joinPoint.getSignature().getName());
        }
    }

    /**
     * Writes the arguments of a call without the secrets.
     *
     * @param joinPoint the method called.
     * @return the arguments, with a mask instead of the sensitive ones, or of all of them if their names are unknown.
     */
    private String describeArguments(JoinPoint joinPoint) {
        Object[] args = joinPoint.getArgs();
        if (!(joinPoint.getSignature() instanceof CodeSignature signature)) {
            return Arrays.toString(args);
        }
        String[] names = signature.getParameterNames();
        return IntStream.range(0, args.length)
            .mapToObj(i -> names == null || isSensitive(names[i]) ? MASK : String.valueOf(args[i]))
            .collect(Collectors.joining(", ", "[", "]"));
    }

    /**
     * Writes the result of a call without the secrets. The headers of a response are left out: at login they hold the token.
     *
     * @param joinPoint the method called.
     * @param result the value returned, null for a void method.
     * @return the result, or a mask if it is a text and the name of the method says that it is a secret.
     */
    private String describeResult(JoinPoint joinPoint, Object result) {
        if (result instanceof ResponseEntity<?> response) {
            return "ResponseEntity[status=" + response.getStatusCode() + ", body=" + response.getBody() + "]";
        }
        return result instanceof CharSequence && isSensitive(joinPoint.getSignature().getName()) ? MASK : String.valueOf(result);
    }

    /**
     * Tells if a name is the one of a secret, for example {@code newPassword} or {@code createToken}.
     *
     * @param name the name of an argument or of a method.
     * @return true if it contains one of the sensitive words, in upper or lower case.
     */
    private static boolean isSensitive(String name) {
        String lowerCaseName = name.toLowerCase(Locale.ENGLISH);
        return SENSITIVE_WORDS.stream().anyMatch(lowerCaseName::contains);
    }

    /**
     * Logs an exception: with message and stack trace in the "dev" profile, with the cause only in the others.
     *
     * @param joinPoint the method that threw the exception.
     * @param e the exception thrown.
     */
    private void logException(JoinPoint joinPoint, Throwable e) {
        if (env.acceptsProfiles(Profiles.of(JHipsterConstants.SPRING_PROFILE_DEVELOPMENT))) {
            logger(joinPoint).error(
                "Exception in {}() with cause = '{}' and exception = '{}'",
                joinPoint.getSignature().getName(),
                e.getCause() != null ? e.getCause() : "NULL",
                e.getMessage(),
                e
            );
        } else {
            logger(joinPoint).error(
                "Exception in {}() with cause = {}",
                joinPoint.getSignature().getName(),
                e.getCause() != null ? String.valueOf(e.getCause()) : "NULL"
            );
        }
    }
}
