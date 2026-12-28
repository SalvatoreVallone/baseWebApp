package com.basewebapp.security.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.basewebapp.domain.AppRole;
import com.basewebapp.security.AuthoritiesConstants;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Chi gestisce chi (B9c, R18), con l'albero di AC14: Admin, Responsabile, Capo sala, Cameriere; Admin, Marketing, Grafico. */
class ManageableRolesTest {

    private static final String MANAGER = "ROLE_C_1";
    private static final String HEAD_WAITER = "ROLE_C_2";
    private static final String WAITER = "ROLE_C_3";
    private static final String MARKETING = "ROLE_C_4";
    private static final String DESIGNER = "ROLE_C_5";

    private final RoleTree tree = new RoleTree(
        List.of(
            role(AuthoritiesConstants.ADMIN, null),
            role(AuthoritiesConstants.USER, null),
            role(MANAGER, AuthoritiesConstants.ADMIN),
            role(HEAD_WAITER, MANAGER),
            role(WAITER, HEAD_WAITER),
            role(MARKETING, AuthoritiesConstants.ADMIN),
            role(DESIGNER, MARKETING)
        )
    );

    @Test
    void shouldCoverOnlyTheRolesBelowAtEveryLevel() {
        ManageableRoles manager = of(MANAGER);

        assertThat(List.of(HEAD_WAITER, WAITER)).allMatch(manager::includes);
        assertThat(manager.covers(List.of(HEAD_WAITER))).isTrue();
        assertThat(manager.covers(List.of(HEAD_WAITER, WAITER))).isTrue();
        // Lo stesso ruolo, un fratello, un superiore, chi si registra, un'authority vecchia, un ruolo inesistente.
        for (String other : List.of(MANAGER, MARKETING, DESIGNER, "ROLE_ADMIN", "ROLE_USER", "ROLE_OLD", "ROLE_C_9")) {
            assertThat(manager.includes(other)).as(other).isFalse();
            assertThat(manager.covers(List.of(other)))
                .as(other)
                .isFalse();
            assertThat(manager.covers(List.of(WAITER, other)))
                .as("waiter and %s", other)
                .isFalse();
        }
        assertThat(manager.covers(List.of())).isFalse();
    }

    @Test
    void leavesAndRolesOutsideTheTreeShouldManageNobody() {
        for (String own : List.of(WAITER, AuthoritiesConstants.USER, "ROLE_OLD")) {
            assertThat(of(own).branches()).as(own).isEmpty();
            assertThat(of(own).covers(List.of(WAITER)))
                .as(own)
                .isFalse();
        }
        assertThat(of().covers(List.of(WAITER))).isFalse();
    }

    /** Con due ruoli propri i rami non si mescolano: i ruoli di un utente stanno tutti sotto uno dei due. */
    @Test
    void rolesBelowDifferentOwnRolesShouldNotBeCoveredTogether() {
        ManageableRoles both = of(MANAGER, MARKETING);

        assertThat(both.covers(List.of(WAITER))).isTrue();
        assertThat(both.covers(List.of(DESIGNER))).isTrue();
        assertThat(both.includes(WAITER) && both.includes(DESIGNER)).isTrue();
        assertThat(both.covers(List.of(WAITER, DESIGNER))).isFalse();
        // Un ruolo proprio sotto un altro non toglie nulla, e resta gestibile chi ce l'ha.
        assertThat(of(MANAGER, HEAD_WAITER).covers(List.of(HEAD_WAITER, WAITER))).isTrue();
    }

    @Test
    void administratorShouldCoverEverything() {
        ManageableRoles administrator = of(AuthoritiesConstants.ADMIN);

        assertThat(administrator.covers(List.of())).isTrue();
        assertThat(administrator.covers(List.of("ROLE_ADMIN", "ROLE_USER", "ROLE_OLD", WAITER))).isTrue();
    }

    private ManageableRoles of(String... own) {
        return ManageableRoles.of(new UserAccess(1L, "manager", true, Set.of(own), Set.of(BasePermissions.USERS_MANAGE)), tree);
    }

    private static AppRole role(String code, String parentCode) {
        AppRole role = new AppRole();
        role.setCode(code);
        role.setParentCode(parentCode);
        return role;
    }
}
