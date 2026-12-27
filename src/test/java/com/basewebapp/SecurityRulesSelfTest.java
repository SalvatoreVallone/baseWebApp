package com.basewebapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import org.springframework.http.ResponseCookie;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Prove negative di {@link SecurityRulesTest} (B12, AC10): ogni regola segnala il codice sbagliato, e solo
 * quello. Le classi annidate sono esempi: il component scan dei test salta quelle dentro una classe di test.
 */
class SecurityRulesSelfTest {

    @Test
    void requestBodyWithoutValidationIsReported() {
        List<String> violations = violations(SecurityRulesTest.requestBodiesAreValidated, BodyController.class);
        assertThat(violations).singleElement().asString().contains("notValidated");
    }

    @Test
    void endpointWithoutPreAuthorizeAmongOthersIsReported() {
        List<String> violations = violations(
            SecurityRulesTest.preAuthorizeIsOnEveryEndpointOrNone,
            MixedController.class,
            BodyController.class,
            ClassLevelController.class
        );
        assertThat(violations).singleElement().asString().contains("MixedController.count");
    }

    @Test
    void rawSqlIsReported() {
        List<String> violations = violations(SecurityRulesTest.noRawSql, RawSql.class);
        assertThat(String.join(" ", violations)).contains(
            "JdbcTemplate.execute",
            "Connection.createStatement",
            "Statement.execute",
            "EntityManager.createNativeQuery",
            "JpaSort.unsafe"
        );
    }

    @Test
    void jpqlFromStringIsReportedOutsideGeneratedClasses() {
        List<String> violations = violations(
            SecurityRulesTest.noJpqlFromStrings,
            JpqlFromString.class,
            InvoiceRepositoryWithBagRelationshipsImpl.class
        );
        assertThat(violations).singleElement().asString().contains("JpqlFromString.find");
    }

    @Test
    void nativeQueryIsReported() {
        List<String> violations = violations(SecurityRulesTest.noNativeQueries, Queries.class);
        assertThat(violations).hasSize(2);
        assertThat(String.join(" ", violations)).contains("queryWithFlag", "nativeAnnotation").doesNotContain("jpql");
    }

    @Test
    void cookiesAndSessionsAreReported() {
        assertThat(violations(SecurityRulesTest.noCookiesOrSessions, ServletCookie.class)).isNotEmpty();
        assertThat(violations(SecurityRulesTest.noCookiesOrSessions, SpringCookie.class)).isNotEmpty();
        assertThat(violations(SecurityRulesTest.noCookiesOrSessions, Session.class)).isNotEmpty();
        assertThatCode(() ->
            SecurityRulesTest.noCookiesOrSessions.check(new ClassFileImporter().importClasses(BodyController.class))
        ).doesNotThrowAnyException();
    }

    private static List<String> violations(ArchRule rule, Class<?>... examples) {
        return rule.evaluate(new ClassFileImporter().importClasses(examples)).getFailureReport().getDetails();
    }

    @RestController
    static class BodyController {

        @PostMapping("/not-validated")
        void notValidated(@RequestBody String body) {}

        @PostMapping("/valid")
        void valid(@Valid @RequestBody String body) {}

        @PostMapping("/constraint")
        void constraint(@RequestBody @Size(max = 10) String body) {}

        @PatchMapping("/patch")
        void patch(@RequestBody String body) {}
    }

    @RestController
    static class MixedController {

        @GetMapping("/mixed")
        @PreAuthorize("hasAuthority('ROLE_ADMIN')")
        void list() {}

        @GetMapping("/mixed/count")
        void count() {}
    }

    @RestController
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    static class ClassLevelController {

        @GetMapping("/class-level")
        @PreAuthorize("hasAuthority('ROLE_USER')")
        void own() {}

        @GetMapping("/class-level/inherited")
        void inherited() {}
    }

    static class RawSql {

        void jdbcTemplate(JdbcTemplate jdbc, String input) {
            jdbc.execute("delete from t where a = " + input);
        }

        void statement(Connection connection, String input) throws SQLException {
            try (Statement statement = connection.createStatement()) {
                statement.execute(input);
            }
        }

        void nativeQuery(EntityManager em, String input) {
            em.createNativeQuery(input);
        }

        Sort sort(String input) {
            return JpaSort.unsafe(input);
        }
    }

    static class JpqlFromString {

        void find(EntityManager em, String input) {
            em.createQuery("select u from User u where u.login = '" + input + "'");
        }
    }

    static class InvoiceRepositoryWithBagRelationshipsImpl {

        void fetch(EntityManager em) {
            em.createQuery("select i from Invoice i");
        }
    }

    interface Queries {
        @Query(value = "select * from t", nativeQuery = true)
        List<String> queryWithFlag();

        @NativeQuery("select * from t")
        List<String> nativeAnnotation();

        @Query("select u.login from User u")
        List<String> jpql();
    }

    static class ServletCookie {

        Cookie create() {
            return new Cookie("a", "b");
        }
    }

    static class SpringCookie {

        String create() {
            return ResponseCookie.from("a", "b").build().toString();
        }
    }

    static class Session {

        void store(HttpServletRequest request) {
            request.getSession().setAttribute("a", "b");
        }
    }
}
