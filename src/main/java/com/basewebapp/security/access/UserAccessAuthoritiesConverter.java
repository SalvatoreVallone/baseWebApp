package com.basewebapp.security.access;

import static com.basewebapp.security.SecurityUtils.USER_ID_CLAIM;

import java.util.Collection;
import org.springframework.core.convert.converter.Converter;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.transaction.TransactionException;

/**
 * Ruoli di una richiesta con token: dal database, mai dal claim {@code auth} (B9).
 *
 * <p>Il token vale solo se il suo {@code userId} è di un utente attivo che ha ancora il login del
 * token: così un token vecchio non passa a un altro account che riusa lo stesso login. Un token senza
 * {@code userId} si rifiuta, perché questo controllo non si può fare.</p>
 *
 * <p>Non è un bean: Spring MVC registrerebbe ogni {@code Converter} fra i propri, e i contesti
 * {@code @WebMvcTest} lo caricherebbero senza le sue dipendenze. Lo crea {@code SecurityJwtConfiguration}.</p>
 */
public class UserAccessAuthoritiesConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    private final UserAccessService userAccessService;

    public UserAccessAuthoritiesConverter(UserAccessService userAccessService) {
        this.userAccessService = userAccessService;
    }

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        // Solo interi: Number.longValue() troncherebbe 1.5 all'utente 1.
        if (!(jwt.getClaims().get(USER_ID_CLAIM) instanceof Long userId)) {
            throw invalidToken();
        }
        return readUser(userId, jwt.getSubject())
            .authorities()
            .stream()
            .map(authority -> (GrantedAuthority) new SimpleGrantedAuthority(authority))
            .toList();
    }

    /**
     * Legge stato e ruoli dell'utente del token.
     *
     * @param userId id dell'utente, dal token
     * @param login login scritto nel token, che deve essere ancora quello dell'utente
     * @return i dati di accesso di un utente attivo
     * @throws InvalidBearerTokenException se l'utente non esiste più, è disattivato o ha un altro login ({@code 401})
     * @throws UserAccessUnavailableException se il database non risponde ({@code 503}): il token può essere ancora valido
     */
    private UserAccess readUser(Long userId, String login) {
        try {
            return userAccessService
                .findActiveUser(userId)
                .filter(user -> user.login().equals(login))
                .orElseThrow(UserAccessAuthoritiesConverter::invalidToken);
        } catch (DataAccessException | TransactionException e) {
            throw new UserAccessUnavailableException(e);
        }
    }

    /**
     * Un solo messaggio per tutti i casi: non dice se l'utente esiste, è disattivato o è un altro.
     *
     * @return l'eccezione, che lancia il chiamante
     */
    private static InvalidBearerTokenException invalidToken() {
        return new InvalidBearerTokenException("The token is no longer valid");
    }
}
