package com.basewebapp.security.access;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Catalogo dei permessi e sua validazione all'avvio (B9b: R5, AC8). */
class PermissionCatalogTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(PermissionCatalog.class);

    @Test
    void shouldCollectThePermissionsOfEveryContributor() {
        runner
            .withBean(
                "invoices",
                PermissionContributor.class,
                () -> registry -> registry.area("invoices").permission("read").permission("write")
            )
            .withBean("gifts", PermissionContributor.class, () -> registry -> {
                registry.area("gift-cards").permission("redeem");
                registry.area("invoices").permission("send-2");
            })
            .run(context -> {
                PermissionCatalog catalog = context.getBean(PermissionCatalog.class);
                assertThat(catalog.codes()).containsExactlyInAnyOrder(
                    "invoices.read",
                    "invoices.write",
                    "gift-cards.redeem",
                    "invoices.send-2"
                );
                assertThat(catalog.permissions()).extracting(Permission::area).contains("invoices", "gift-cards");
                assertThat(catalog.known(List.of("invoices.write", "old.gone", "ROLE_ADMIN"))).containsExactly("invoices.write");
            });
    }

    @Test
    void shouldBeEmptyWithoutContributors() {
        runner.run(context -> assertThat(context.getBean(PermissionCatalog.class).codes()).isEmpty());
    }

    @Test
    void duplicateCodeShouldStopTheStartupNamingIt() {
        runner
            .withBean("first", PermissionContributor.class, () -> registry -> registry.area("invoices").permission("read"))
            .withBean("second", PermissionContributor.class, () -> registry -> registry.area("invoices").permission("read"))
            .run(context -> assertThat(context).getFailure().rootCause().hasMessage("Duplicate permission code 'invoices.read'"));
    }

    /** Il primo si spaccerebbe per un ruolo; gli altri non sono {@code area.azione}. */
    @ParameterizedTest
    @CsvSource(
        value = {
            "ROLE_ADMIN|read",
            "ROLE_|admin",
            "role_admin|read",
            "invoices|Read",
            "invoices|''",
            "''|read",
            "NULL|read",
            "invoices|read.all",
            "invoices|read all",
            "invoices|read'--",
            "invoices|-read",
            "invoices|caffè",
            "invoices|aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
        },
        delimiter = '|',
        nullValues = "NULL"
    )
    void malformedCodeShouldStopTheStartup(String area, String action) {
        // Con area null il codice è "null.read": la forma sarebbe valida, il valore no.
        runner
            .withBean(PermissionContributor.class, () -> registry -> registry.area(area).permission(action))
            .run(context ->
                assertThat(context)
                    .getFailure()
                    .rootCause()
                    .hasMessageStartingWith("Invalid permission code '" + area + "." + action + "'")
            );
    }

    @Test
    void lineBreakShouldNotEndACode() {
        runner
            .withBean(PermissionContributor.class, () -> registry -> registry.area("invoices").permission("read\n"))
            .run(context -> assertThat(context).hasFailed());
    }
}
