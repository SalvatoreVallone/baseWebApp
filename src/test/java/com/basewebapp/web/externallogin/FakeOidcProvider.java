package com.basewebapp.web.externallogin;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import org.springframework.security.oauth2.client.registration.ClientRegistration;

/**
 * Provider OpenID Connect finto, dentro il processo dei test (B13): server HTTP del JDK e chiave RSA generata al momento.
 * Controlla le richieste come farebbe uno vero (credenziali, PKCE, indirizzo di ritorno, codice usato una volta) e produce a
 * comando token sbagliati, errori e risposte lente.
 */
public final class FakeOidcProvider {

    public static final String CLIENT_ID = "test-client";

    public static final String CLIENT_SECRET = "test-client-secret";

    /** Una sola istanza per tutti i contesti: chiave e porta restano le stesse. */
    public static final FakeOidcProvider INSTANCE = new FakeOidcProvider();

    /** Chi firma un token d'identità. */
    @FunctionalInterface
    public interface TokenSigner {
        String sign(JWTClaimsSet claims) throws JOSEException;
    }

    /** Che cosa risponde l'endpoint del token. */
    @FunctionalInterface
    public interface TokenEndpoint {
        void respond(HttpExchange exchange, String idToken) throws IOException;
    }

    private record Authorization(String nonce, String codeChallenge, String redirectUri, JWTClaimsSet person) {}

    private final RSAKey key = newKey("fake-key");

    private final HttpServer server;

    private final Map<String, Authorization> authorizations = new ConcurrentHashMap<>();

    private final AtomicInteger requests = new AtomicInteger();

    private volatile UnaryOperator<JWTClaimsSet.Builder> claims;

    private volatile TokenSigner signer;

    private volatile TokenEndpoint tokenEndpoint;

    private FakeOidcProvider() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.setExecutor(
            Executors.newCachedThreadPool(task -> {
                Thread thread = new Thread(task, "fake-oidc-provider");
                thread.setDaemon(true);
                return thread;
            })
        );
        server.createContext("/token", this::token);
        server.createContext("/jwks", exchange -> respond(exchange, 200, new JWKSet(key.toPublicJWK()).toString()));
        server.start();
        reset();
    }

    /** Torna a rispondere bene e azzera il conteggio delle richieste. */
    public void reset() {
        claims = builder -> builder;
        signer = this::signRs256;
        tokenEndpoint = (exchange, idToken) -> respond(exchange, 200, tokenResponse("\"" + idToken + "\""));
        authorizations.clear();
        requests.set(0);
    }

    /** La stessa definizione di un provider, con gli endpoint di questo. */
    public ClientRegistration pointHere(ClientRegistration registration) {
        return ClientRegistration.withClientRegistration(registration)
            .tokenUri(issuer() + "/token")
            .jwkSetUri(issuer() + "/jwks")
            .issuerUri(issuer())
            .build();
    }

    public String issuer() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    /** Le richieste arrivate dall'app dall'ultimo {@link #reset}. */
    public int requests() {
        return requests.get();
    }

    public void changeClaims(UnaryOperator<JWTClaimsSet.Builder> change) {
        this.claims = change;
    }

    public void signWith(TokenSigner newSigner) {
        this.signer = newSigner;
    }

    public void answerToken(TokenEndpoint newTokenEndpoint) {
        this.tokenEndpoint = newTokenEndpoint;
    }

    /**
     * La persona sceglie un account nella pagina del provider.
     *
     * @param authorizationUrl l'indirizzo dato dall'app
     * @param person i suoi claim, almeno {@code sub}
     * @return il codice da riportare all'app
     */
    public String authorize(String authorizationUrl, JWTClaimsSet person) {
        Map<String, String> parameters = parameters(URI.create(authorizationUrl).getRawQuery());
        String code = UUID.randomUUID().toString();
        authorizations.put(
            code,
            new Authorization(parameters.get("nonce"), parameters.get("code_challenge"), parameters.get("redirect_uri"), person)
        );
        return code;
    }

    /** I parametri di una query o di un modulo, decodificati. */
    public static Map<String, String> parameters(String query) {
        return Arrays.stream(query.split("&"))
            .map(pair -> pair.split("=", 2))
            .collect(Collectors.toMap(pair -> pair[0], pair -> pair.length > 1 ? URLDecoder.decode(pair[1], StandardCharsets.UTF_8) : ""));
    }

    public static String tokenResponse(String idTokenJson) {
        return """
        {"access_token":"fake-access-token","token_type":"Bearer","expires_in":3600,"id_token":%s}""".formatted(idTokenJson);
    }

    public static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    public String signRs256(JWTClaimsSet tokenClaims) throws JOSEException {
        return sign(tokenClaims, key);
    }

    /** Firma con un'altra chiave che dichiara lo stesso identificatore. */
    public String signWithUnknownKey(JWTClaimsSet tokenClaims) throws JOSEException {
        return sign(tokenClaims, newKey(key.getKeyID()));
    }

    private static String sign(JWTClaimsSet tokenClaims, RSAKey signingKey) throws JOSEException {
        JWSSigner rsaSigner = new RSASSASigner(signingKey);
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKey.getKeyID()).build(), tokenClaims);
        jwt.sign(rsaSigner);
        return jwt.serialize();
    }

    private void token(HttpExchange exchange) throws IOException {
        requests.incrementAndGet();
        try {
            Map<String, String> form = parameters(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            Authorization authorization = authorizations.remove(form.getOrDefault("code", ""));
            String credentials = Base64.getEncoder().encodeToString((CLIENT_ID + ":" + CLIENT_SECRET).getBytes(StandardCharsets.UTF_8));
            if (
                authorization == null ||
                !("Basic " + credentials).equals(exchange.getRequestHeaders().getFirst("Authorization")) ||
                !authorization.redirectUri().equals(form.get("redirect_uri")) ||
                !authorization.codeChallenge().equals(s256(form.getOrDefault("code_verifier", "")))
            ) {
                respond(exchange, 400, "{\"error\":\"invalid_grant\"}");
                return;
            }
            Instant now = Instant.now();
            JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder(authorization.person())
                .issuer(issuer())
                .audience(CLIENT_ID)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(3600)))
                .claim("nonce", authorization.nonce());
            tokenEndpoint.respond(exchange, signer.sign(claims.apply(builder).build()));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        } finally {
            exchange.close();
        }
    }

    private static String s256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static RSAKey newKey(String keyId) {
        try {
            return new RSAKeyGenerator(2048).keyID(keyId).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
