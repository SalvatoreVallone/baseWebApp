package com.basewebapp.security.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.basewebapp.domain.AppRole;
import com.basewebapp.security.AuthoritiesConstants;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Albero dei ruoli (B9b, R7a) con quello di AC14: Admin, Responsabile, Capo sala, Cameriere; Admin, Marketing. */
class RoleTreeTest {

    private final RoleTree tree = new RoleTree(
        List.of(
            role("ROLE_C_4", "ROLE_C_3"),
            role("ROLE_C_3", "ROLE_C_2"),
            role("ROLE_C_2", AuthoritiesConstants.ADMIN),
            role("ROLE_C_1", AuthoritiesConstants.ADMIN),
            role(AuthoritiesConstants.ADMIN, null),
            role(AuthoritiesConstants.USER, null)
        )
    );

    @Test
    void shouldFindTheRolesBelowAtEveryLevelAfterTheirParent() {
        assertThat(tree.descendants("ROLE_C_2")).extracting(AppRole::getCode).containsExactly("ROLE_C_3", "ROLE_C_4");
        assertThat(tree.descendants("ROLE_C_4")).isEmpty();
        assertThat(tree.children(AuthoritiesConstants.ADMIN)).extracting(AppRole::getCode).containsExactly("ROLE_C_1", "ROLE_C_2");
    }

    @Test
    void sameRoleSiblingsAndSuperiorsShouldNotBeBelow() {
        assertThat(tree.isBelow("ROLE_C_4", "ROLE_C_2")).isTrue();
        assertThat(tree.isBelow("ROLE_C_2", "ROLE_C_2")).isFalse();
        assertThat(tree.isBelow("ROLE_C_1", "ROLE_C_2")).isFalse();
        assertThat(tree.isBelow("ROLE_C_2", "ROLE_C_4")).isFalse();
        assertThat(tree.isBelow(AuthoritiesConstants.USER, AuthoritiesConstants.ADMIN)).isFalse();
        assertThat(tree.isBelow("ROLE_C_9", AuthoritiesConstants.ADMIN)).isFalse();
    }

    @Test
    void onlyRootRolesShouldBeAdministratorsAndNotTheOneOfWhoRegisters() {
        assertThat(tree.roles())
            .filteredOn(AppRole::isAdministrator)
            .extracting(AppRole::getCode)
            .containsExactly(AuthoritiesConstants.ADMIN);
    }

    /** Un ciclo scritto a mano nel database non deve bloccare l'app né creare un amministratore. */
    @Test
    void cycleInTheDatabaseShouldNotLoopForever() {
        RoleTree cyclic = new RoleTree(List.of(role("ROLE_C_1", "ROLE_C_2"), role("ROLE_C_2", "ROLE_C_1")));

        assertThat(cyclic.descendants("ROLE_C_1")).extracting(AppRole::getCode).containsExactly("ROLE_C_2");
        assertThat(cyclic.roles()).noneMatch(AppRole::isAdministrator);
    }

    private static AppRole role(String code, String parentCode) {
        AppRole role = new AppRole();
        role.setCode(code);
        role.setParentCode(parentCode);
        return role;
    }
}
