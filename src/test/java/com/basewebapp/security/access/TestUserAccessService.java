package com.basewebapp.security.access;

import com.basewebapp.security.AuthoritiesConstants;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * {@link UserAccessService} dei contesti "a fette" senza database (B9): pochi utenti fissi, con i ruoli
 * decisi qui e non dal token. Non è un componente: la registra solo {@code SecurityConfigurationSlice}.
 */
public class TestUserAccessService extends UserAccessService {

    private static final List<UserAccess> USERS = List.of(
        // Utente dei token di JwtAuthenticationTestUtils.createValidToken.
        new UserAccess(1L, "anonymous", true, Set.of(AuthoritiesConstants.ADMIN), Set.of()),
        new UserAccess(2L, "user", true, Set.of(AuthoritiesConstants.USER), Set.of()),
        new UserAccess(3L, "disabled", false, Set.of(AuthoritiesConstants.ADMIN), Set.of())
    );

    public TestUserAccessService() {
        super(null, null, null);
    }

    /** Id dell'utente di prova con questo login, da mettere nel claim {@code userId} del token. */
    public static Optional<Long> userId(String login) {
        return USERS.stream()
            .filter(user -> user.login().equals(login))
            .map(UserAccess::userId)
            .findFirst();
    }

    @Override
    public Optional<UserAccess> findActiveUser(Long userId) {
        return USERS.stream()
            .filter(user -> user.userId().equals(userId))
            .filter(UserAccess::activated)
            .findFirst();
    }
}
