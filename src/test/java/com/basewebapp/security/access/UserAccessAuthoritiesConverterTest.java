package com.basewebapp.security.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.basewebapp.security.AuthoritiesConstants;
import com.basewebapp.security.SecurityUtils;
import java.math.BigInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/** Forma del claim {@code userId} accettata (B9), con gli utenti fissi di {@link TestUserAccessService}. */
class UserAccessAuthoritiesConverterTest {

    private final UserAccessAuthoritiesConverter converter = new UserAccessAuthoritiesConverter(new TestUserAccessService());

    @Test
    void shouldAcceptAnIntegerUserId() {
        assertThat(converter.convert(token(1L)))
            .extracting(GrantedAuthority::getAuthority)
            .containsExactly(AuthoritiesConstants.ADMIN);
    }

    static Stream<Object> invalidUserIds() {
        // L'ultimo diventerebbe 1 con longValue().
        return Stream.of(1.5, 1.0, "1", true, BigInteger.TWO.pow(64).add(BigInteger.ONE));
    }

    @ParameterizedTest
    @MethodSource("invalidUserIds")
    void shouldRejectAUserIdThatIsNotAnInteger(Object userId) {
        assertThatExceptionOfType(InvalidBearerTokenException.class).isThrownBy(() -> converter.convert(token(userId)));
    }

    private static Jwt token(Object userId) {
        return Jwt.withTokenValue("token").header("alg", "HS512").subject("anonymous").claim(SecurityUtils.USER_ID_CLAIM, userId).build();
    }
}
