package com.basewebapp;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.AccessTarget.CodeUnitAccessTarget;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaParameter;
import com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Constraint;
import jakarta.validation.Valid;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.Set;
import org.hibernate.query.QueryProducer;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.data.jpa.repository.Query;
import org.springframework.http.ResponseCookie;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Regole di sicurezza verificate sul codice compilato (B12), valide anche nei consumer: corpi delle
 * richieste validati, {@code @PreAuthorize} coerente nel controller, niente SQL grezzo, niente cookie né
 * sessione. Vedi docs/sicurezza.md §3. {@link SecurityRulesSelfTest} prova che ogni regola fallisce davvero.
 */
@AnalyzeClasses(packagesOf = BaseWebApp.class, importOptions = DoNotIncludeTests.class)
class SecurityRulesTest {

    /** Metodi di JPA e di Hibernate che, con una stringa come primo argomento, la eseguono come JPQL. */
    private static final Set<String> JPQL_METHODS = Set.of("createQuery", "createSelectionQuery", "createMutationQuery");

    private static final DescribedPredicate<JavaMethod> ENDPOINT = describe("endpoint", method ->
        method.isMetaAnnotatedWith(RequestMapping.class)
    );

    /** Le {@code PATCH} generate ricevono un corpo parziale, coi campi obbligatori nulli: {@code @Valid} le rifiuterebbe. */
    @ArchTest
    static final ArchRule requestBodiesAreValidated = methods()
        .that(ENDPOINT)
        .and()
        .areNotAnnotatedWith(PatchMapping.class)
        .should(validateTheRequestBody())
        .allowEmptyShould(true);

    /** Un endpoint dimenticato accanto ad altri protetti si aprirebbe col primo customizer che apre il percorso. */
    @ArchTest
    static final ArchRule preAuthorizeIsOnEveryEndpointOrNone = classes()
        .that()
        .areMetaAnnotatedWith(RestController.class)
        .should(havePreAuthorizeOnEveryEndpointOrNone())
        .allowEmptyShould(true);

    /** Le regole sulle chiamate guardano anche i method reference, come {@code em::createNativeQuery}. */
    @ArchTest
    static final ArchRule noRawSql = noClasses()
        .should()
        .accessTargetWhere(describe("raw SQL", SecurityRulesTest::isRawSql))
        .orShould()
        .dependOnClassesThat()
        .resideInAPackage("org.springframework.jdbc.core..");

    /** Le classi {@code *WithBagRelationshipsImpl} sono generate da JHipster, con testo fisso e parametri. */
    @ArchTest
    static final ArchRule noJpqlFromStrings = noClasses()
        .that()
        .haveSimpleNameNotEndingWith("WithBagRelationshipsImpl")
        .should()
        .accessTargetWhere(describe("JPQL built from a string", SecurityRulesTest::isJpqlFromString));

    @ArchTest
    static final ArchRule noNativeQueries = noMethods()
        .should()
        .beMetaAnnotatedWith(describe("@Query(nativeQuery = true)", SecurityRulesTest::isNativeQuery));

    /**
     * L'app non usa la protezione CSRF proprio perché nessun cookie autentica: docs/sicurezza.md §3.3. L'unica eccezione,
     * per nome, è il cookie che lega al browser un accesso con un provider esterno (B13): non autentica l'API.
     */
    @ArchTest
    static final ArchRule noCookiesOrSessions = noClasses()
        .that()
        .doNotHaveFullyQualifiedName("com.basewebapp.web.externallogin.ExternalLoginCookie")
        .should()
        .dependOnClassesThat()
        .belongToAnyOf(Cookie.class, ResponseCookie.class, CookieValue.class, HttpSession.class);

    private static ArchCondition<JavaMethod> validateTheRequestBody() {
        return new ArchCondition<>("have @Valid or a constraint on every @RequestBody") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                method
                    .getParameters()
                    .stream()
                    .filter(parameter -> parameter.isAnnotatedWith(RequestBody.class) && !isValidated(parameter))
                    .forEach(parameter ->
                        events.add(SimpleConditionEvent.violated(method, method.getFullName() + " has a @RequestBody without @Valid"))
                    );
            }
        };
    }

    private static boolean isValidated(JavaParameter parameter) {
        return (
            parameter.isAnnotatedWith(Valid.class) ||
            parameter.isAnnotatedWith(Validated.class) ||
            parameter
                .getAnnotations()
                .stream()
                .anyMatch(annotation -> annotation.getRawType().isAnnotatedWith(Constraint.class))
        );
    }

    private static ArchCondition<JavaClass> havePreAuthorizeOnEveryEndpointOrNone() {
        return new ArchCondition<>("have @PreAuthorize on every endpoint or on none") {
            @Override
            public void check(JavaClass controller, ConditionEvents events) {
                List<JavaMethod> endpoints = controller.getMethods().stream().filter(ENDPOINT).toList();
                List<JavaMethod> open = endpoints
                    .stream()
                    .filter(method -> !method.isMetaAnnotatedWith(PreAuthorize.class))
                    .toList();
                if (controller.isMetaAnnotatedWith(PreAuthorize.class) || open.size() == endpoints.size()) {
                    return;
                }
                open.forEach(method ->
                    events.add(
                        SimpleConditionEvent.violated(
                            method,
                            method.getFullName() +
                                " has no @PreAuthorize, unlike other endpoints: if it is public on purpose, add @PreAuthorize(\"permitAll()\")"
                        )
                    )
                );
            }
        };
    }

    private static boolean isRawSql(JavaAccess<?> access) {
        JavaClass owner = access.getTargetOwner();
        return (
            owner.isAssignableTo(Statement.class) ||
            owner.isAssignableTo(Connection.class) ||
            ((owner.isAssignableTo(EntityManager.class) || owner.isAssignableTo(QueryProducer.class)) &&
                access.getName().startsWith("createNative")) ||
            (owner.isAssignableTo(JpaSort.class) && "unsafe".equals(access.getName()))
        );
    }

    private static boolean isJpqlFromString(JavaAccess<?> access) {
        return (
            (access.getTargetOwner().isAssignableTo(EntityManager.class) || access.getTargetOwner().isAssignableTo(QueryProducer.class)) &&
            JPQL_METHODS.contains(access.getName()) &&
            access.getTarget() instanceof CodeUnitAccessTarget target &&
            target.getRawParameterTypes().getFirst().isEquivalentTo(String.class)
        );
    }

    /** Vale anche per {@code @NativeQuery}, che è annotata {@code @Query(nativeQuery = true)}. */
    private static boolean isNativeQuery(JavaAnnotation<?> annotation) {
        return (
            annotation.getRawType().isEquivalentTo(Query.class) && annotation.get("nativeQuery").filter(Boolean.TRUE::equals).isPresent()
        );
    }
}
