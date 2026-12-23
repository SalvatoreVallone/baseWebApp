package com.basewebapp.security.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.basewebapp.repository.UserAccessRepository;
import com.basewebapp.repository.UserAccessRepository.UserAccessRow;
import com.basewebapp.security.AuthoritiesConstants;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

/** Cache di stato e ruoli degli utenti (B9): letture evitate e svuotamento rispetto alla transazione. */
class UserAccessServiceTest {

    private static final Long USER_ID = 7L;

    private final UserAccessRepository repository = mock(UserAccessRepository.class);

    private final UserAccessService service = new UserAccessService(
        repository,
        new ConcurrentMapCacheManager(UserAccessService.USER_ACCESS_CACHE)
    );

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void shouldReadTheDatabaseOnceForRepeatedRequests() {
        when(repository.findAccessRows(USER_ID)).thenReturn(rows(true, AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER));

        for (int i = 0; i < 10; i++) {
            assertThat(authorities()).containsExactlyInAnyOrder(AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER);
        }

        verify(repository, times(1)).findAccessRows(USER_ID);
    }

    @Test
    void shouldNotFindUnknownOrDeactivatedUsers() {
        when(repository.findAccessRows(USER_ID)).thenReturn(List.of());
        assertThat(service.findActiveUser(USER_ID)).isEmpty();

        when(repository.findAccessRows(USER_ID)).thenReturn(rows(false, AuthoritiesConstants.ADMIN));
        assertThat(service.findActiveUser(USER_ID)).isEmpty();
    }

    @Test
    void shouldFindAnActiveUserWithoutRoles() {
        when(repository.findAccessRows(USER_ID)).thenReturn(rows(true, (String) null));

        assertThat(authorities()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = { TransactionSynchronization.STATUS_COMMITTED, TransactionSynchronization.STATUS_UNKNOWN })
    void shouldEvictOnlyWhenTheTransactionEnds(int status) {
        when(repository.findAccessRows(USER_ID)).thenReturn(rows(true, AuthoritiesConstants.ADMIN));
        TransactionSynchronizationManager.initSynchronization();
        service.evictAfterTransaction(USER_ID);

        // Richiesta concorrente prima del commit: legge e mette in cache lo stato vecchio.
        assertThat(authorities()).containsExactly(AuthoritiesConstants.ADMIN);

        when(repository.findAccessRows(USER_ID)).thenReturn(rows(true, AuthoritiesConstants.USER));
        TransactionSynchronizationUtils.invokeAfterCompletion(TransactionSynchronizationManager.getSynchronizations(), status);

        assertThat(authorities()).containsExactly(AuthoritiesConstants.USER);
    }

    @Test
    void shouldNotCacheAReadStartedBeforeTheEviction() {
        when(repository.findAccessRows(USER_ID))
            .thenAnswer(invocation -> {
                // Il commit e lo svuotamento arrivano mentre la lettura ha già in mano lo stato vecchio.
                service.evictAfterTransaction(USER_ID);
                return rows(true, AuthoritiesConstants.ADMIN);
            })
            .thenReturn(rows(true, AuthoritiesConstants.USER));

        assertThat(authorities()).containsExactly(AuthoritiesConstants.ADMIN);
        assertThat(authorities()).containsExactly(AuthoritiesConstants.USER);
    }

    private Iterable<String> authorities() {
        return service.findActiveUser(USER_ID).orElseThrow().authorities();
    }

    private static List<UserAccessRow> rows(boolean activated, String... authorities) {
        return Stream.of(authorities)
            .map(authority -> (UserAccessRow) new Row("john", activated, authority))
            .toList();
    }

    private record Row(String login, boolean activated, String authority) implements UserAccessRow {
        @Override
        public String getLogin() {
            return login;
        }

        @Override
        public boolean getActivated() {
            return activated;
        }

        @Override
        public String getAuthority() {
            return authority;
        }
    }
}
