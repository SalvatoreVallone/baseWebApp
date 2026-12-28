package com.basewebapp.config;

import static com.basewebapp.security.SecurityUtils.JWT_ALGORITHM;

import com.basewebapp.management.SecurityMetersService;
import com.basewebapp.security.access.UserAccessAuthoritiesConverter;
import com.basewebapp.security.access.UserAccessService;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

@Configuration
public class SecurityJwtConfiguration {

    private static final Logger LOG = LoggerFactory.getLogger(SecurityJwtConfiguration.class);

    @Value("${jhipster.security.authentication.jwt.base64-secret}")
    private String jwtKey;

    /**
     * Verifies signature and expiration of the tokens. A rejected token is counted by cause in the metrics; an unknown
     * cause is logged. In both cases the exception is thrown again.
     *
     * @param metersService the counters of the rejected tokens.
     * @return the decoder, which throws a {@code JwtException} if the token is not valid.
     */
    @Bean
    public JwtDecoder jwtDecoder(SecurityMetersService metersService) {
        NimbusJwtDecoder jwtDecoder = NimbusJwtDecoder.withSecretKey(getSecretKey()).macAlgorithm(JWT_ALGORITHM).build();
        return token -> {
            try {
                return jwtDecoder.decode(token);
            } catch (Exception e) {
                if (e.getMessage().contains("Invalid signature")) {
                    metersService.trackTokenInvalidSignature();
                } else if (e.getMessage().contains("Jwt expired at")) {
                    metersService.trackTokenExpired();
                } else if (
                    e.getMessage().contains("Invalid JWT serialization") ||
                    e.getMessage().contains("Malformed token") ||
                    e.getMessage().contains("Invalid unsecured/JWS/JWE")
                ) {
                    metersService.trackTokenMalformed();
                } else if (e.getMessage().contains("Unsupported algorithm") || e.getMessage().contains("Another algorithm expected")) {
                    // B11: basta un token con "alg" diverso da HS512, che chiunque può inviare: niente righe ERROR.
                    metersService.trackTokenUnsupported();
                } else {
                    LOG.error("Unknown JWT error {}", e.getMessage());
                }
                throw e;
            }
        };
    }

    /**
     * Signs the tokens issued at login, with the same key used to verify them.
     *
     * @return the encoder.
     */
    @Bean
    public JwtEncoder jwtEncoder() {
        return new NimbusJwtEncoder(new ImmutableSecret<>(getSecretKey()));
    }

    /**
     * B9: ruoli e stato dell'utente dal database a ogni richiesta, non dal claim {@code auth}.
     *
     * @param userAccessService la lettura, con cache, di stato e ruoli
     * @return il converter usato dalla security chain
     */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter(UserAccessService userAccessService) {
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new UserAccessAuthoritiesConverter(userAccessService));
        return converter;
    }

    /**
     * Decodes the key set, in Base64, in {@code jhipster.security.authentication.jwt.base64-secret}.
     *
     * @return the key for the HS512 signature.
     */
    private SecretKey getSecretKey() {
        byte[] keyBytes = Base64.from(jwtKey).decode();
        return new SecretKeySpec(keyBytes, 0, keyBytes.length, JWT_ALGORITHM.getName());
    }
}
