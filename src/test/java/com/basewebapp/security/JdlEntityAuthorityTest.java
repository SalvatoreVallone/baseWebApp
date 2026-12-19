package com.basewebapp.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Ogni entità del JDL è annotata {@code @EntityAuthority(ROLE_ADMIN)} (B7, AC12).
 *
 * <p>Il default di {@code /api/**} è {@code ROLE_ADMIN}: senza l'annotazione JHipster genera
 * {@code <Entità>ResourceIT} con {@code @WithMockUser} ({@code ROLE_USER}), che riceve {@code 403}
 * su ogni chiamata. Il test legge i file {@code .jhipster/*.json} scritti da {@code jhipster jdl}
 * e fallisce, con il nome dell'entità, se manca l'annotazione. Vale anche {@code @AdminEntity}, che
 * per JHipster implica {@code ROLE_ADMIN}. Nella base non ci sono entità JDL: passa senza
 * controllare nulla. Niente contesto Spring.</p>
 */
class JdlEntityAuthorityTest {

    private static final Path JHIPSTER_DIR = Path.of(".jhipster");

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void everyJdlEntityShouldBeReservedToAdmins() throws IOException {
        assertEveryEntityIsAdminOnly(JHIPSTER_DIR);
    }

    @Test
    void entityWithoutAuthorityShouldFailWithItsName(@TempDir Path dir) throws IOException {
        Files.writeString(
            dir.resolve("Customer.json"),
            "{\"name\": \"Customer\", \"annotations\": {\"changelogDate\": \"20261219121757\"}}"
        );
        Files.writeString(dir.resolve("Order.json"), "{\"name\": \"Order\", \"annotations\": {\"entityAuthority\": \"ROLE_USER\"}}");

        assertThatThrownBy(() -> assertEveryEntityIsAdminOnly(dir))
            .isInstanceOf(AssertionError.class)
            .hasMessageContaining("@EntityAuthority(ROLE_ADMIN)")
            .hasMessageContaining("Customer")
            .hasMessageContaining("Order");
    }

    @Test
    void entitiesReservedToAdminsShouldPass(@TempDir Path dir) throws IOException {
        Files.writeString(
            dir.resolve("Customer.json"),
            "{\"name\": \"Customer\", \"annotations\": {\"entityAuthority\": \"ROLE_ADMIN\", \"entityReadAuthority\": \"ROLE_USER\"}}"
        );
        Files.writeString(dir.resolve("Department.json"), "{\"name\": \"Department\", \"annotations\": {\"adminEntity\": true}}");

        assertEveryEntityIsAdminOnly(dir);
    }

    private static void assertEveryEntityIsAdminOnly(Path jhipsterDir) throws IOException {
        if (!Files.isDirectory(jhipsterDir)) {
            return;
        }
        List<String> notAdminOnly;
        try (Stream<Path> files = Files.list(jhipsterDir)) {
            notAdminOnly = files
                .filter(file -> file.getFileName().toString().endsWith(".json"))
                .sorted()
                .filter(file -> !isAdminOnly(MAPPER.readTree(read(file))))
                .map(file -> file.getFileName().toString())
                .toList();
        }
        assertThat(notAdminOnly)
            .as(
                "JDL entities without @EntityAuthority(ROLE_ADMIN): add the annotation to each entity in the JDL and regenerate " +
                    "(docs/guida-entita-jdl.md, section 2), otherwise the generated <Entity>ResourceIT gets 403"
            )
            .isEmpty();
    }

    private static boolean isAdminOnly(JsonNode entity) {
        JsonNode annotations = entity.path("annotations");
        if (annotations.path("adminEntity").asBoolean(false)) {
            return true;
        }
        String authorities = annotations.path("entityAuthority").asString("");
        return Arrays.stream(authorities.split(",")).map(String::trim).anyMatch(AuthoritiesConstants.ADMIN::equals);
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + file, e);
        }
    }
}
