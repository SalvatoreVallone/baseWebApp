package com.basewebapp.web.externallogin;

import static org.assertj.core.api.Assertions.assertThat;

import com.basewebapp.BaseWebApp;
import com.basewebapp.config.AsyncSyncConfiguration;
import com.basewebapp.config.JacksonHibernateConfiguration;
import com.jayway.jsonpath.JsonPath;
import com.zaxxer.hikari.HikariDataSource;
import java.io.IOException;
import java.net.Socket;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.http.HttpHeaders;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * Accesso con un provider esterno su più istanze con lo stesso database (B13, AC9) e dietro un proxy (AC24). Le altre istanze
 * hanno un Tomcat vero: {@code X-Forwarded-Proto} lo legge lui.
 */
class ExternalLoginInstancesIT extends AbstractExternalLoginIT {

    private static ServletWebServerApplicationContext behindProxy;

    private static ServletWebServerApplicationContext untrustedProxy;

    @BeforeAll
    static void startOtherInstances(@Autowired DataSource dataSource) throws SQLException {
        behindProxy = startInstance(dataSource);
        untrustedProxy = startInstance(dataSource, "--server.tomcat.remoteip.internal-proxies=10.0.0.0/8");
    }

    @AfterAll
    static void stopOtherInstances() {
        for (ServletWebServerApplicationContext instance : Arrays.asList(behindProxy, untrustedProxy)) {
            if (instance != null) {
                instance.close();
            }
        }
    }

    /** Con l'indirizzo del database e non con il suo container: chiudendo l'istanza, Spring fermerebbe quello di tutti i test. */
    private static ServletWebServerApplicationContext startInstance(DataSource dataSource, String... arguments) throws SQLException {
        HikariDataSource database = dataSource.unwrap(HikariDataSource.class);
        List<String> common = List.of(
            "--server.port=0",
            "--server.forward-headers-strategy=native",
            "--spring.datasource.url=" + database.getJdbcUrl(),
            "--spring.datasource.username=" + database.getUsername(),
            "--spring.datasource.password=" + database.getPassword(),
            "--application.security.external-login.google.client-id=" + FakeOidcProvider.CLIENT_ID,
            "--application.security.external-login.google.client-secret=" + FakeOidcProvider.CLIENT_SECRET
        );
        return (ServletWebServerApplicationContext) new SpringApplicationBuilder(
            BaseWebApp.class,
            AsyncSyncConfiguration.class,
            JacksonHibernateConfiguration.class,
            FakeOidcProviderConfiguration.class
        )
            // Un class loader suo dà cache sue: altrimenti, chiudendo l'istanza, Spring chiuderebbe quelle di tutti i contesti.
            .resourceLoader(new DefaultResourceLoader(new URLClassLoader(new URL[0], BaseWebApp.class.getClassLoader())))
            .run(Stream.concat(common.stream(), Arrays.stream(arguments)).toArray(String[]::new));
    }

    /** AC9. */
    @Test
    void shouldCompleteOnAnotherInstance() throws Exception {
        createLinkedUser("external-linked", "two-instances");
        DefaultMockMvcBuilder builder = MockMvcBuilders.webAppContextSetup(behindProxy);
        builder.apply(SecurityMockMvcConfigurers.springSecurity());
        Browser browser = new Browser();
        String url = browser.start();

        Browser onTheOther = browser.movedTo(builder.build());
        onTheOther.comeBack(url, person("two-instances"));

        assertThat(currentLogin(idToken(onTheOther.complete()))).isEqualTo("external-linked");
        assertProblem(browser.complete(), 400, "error.externalLoginExpired");
    }

    /** AC24, con tutto il giro: il cookie con il prefisso si legge e si toglie. */
    @Test
    void shouldReturnOverHttpsBehindATrustedProxy() throws Exception {
        createLinkedUser("external-linked", "behind-proxy");
        int requests = provider.requests();
        String[] headers = { "Host: app.example.com", "X-Forwarded-Proto: https" };

        Response started = send(behindProxy, "POST", API + "/google/start", "{}", headers);

        String url = JsonPath.read(started.body(), "$.authorizationUrl");
        assertThat(parameters(url)).containsEntry("redirect_uri", "https://app.example.com/api/v1/external-login/google/callback");
        assertThat(started.header(HttpHeaders.SET_COOKIE))
            .startsWith("__Host-external-login=")
            .contains("Secure", "HttpOnly", "SameSite=Lax", "Path=/;", "Max-Age=600")
            .doesNotContain("Domain");
        String ticket = started.header(HttpHeaders.SET_COOKIE).split("[=;]")[1];

        String query =
            "?code=" + provider.authorize(url, person("behind-proxy")) + "&state=" + URLEncoder.encode(state(url), StandardCharsets.UTF_8);
        // Con HTTPS il cookie senza prefisso, che un sottodominio potrebbe scrivere, non vale.
        Response plainCookie = send(
            behindProxy,
            "GET",
            API + "/google/callback" + query,
            "",
            with(headers, "Cookie: external-login=" + ticket)
        );
        assertThat(plainCookie.status()).isEqualTo(302);
        assertThat(provider.requests()).isEqualTo(requests);

        String[] withCookie = with(headers, "Cookie: __Host-external-login=" + ticket);
        Response returned = send(behindProxy, "GET", API + "/google/callback" + query, "", withCookie);
        assertThat(returned.status()).isEqualTo(302);
        assertThat(returned.header(HttpHeaders.LOCATION)).isIn("/login/external", "https://app.example.com/login/external");
        assertThat(returned.header("Strict-Transport-Security")).isNotBlank();
        // Nessuna sessione.
        assertThat(returned.header(HttpHeaders.SET_COOKIE)).isNull();

        Response completed = send(behindProxy, "POST", API + "/complete", "{}", withCookie);
        assertThat(completed.status()).isEqualTo(200);
        assertThat(currentLogin(JsonPath.read(completed.body(), "$.id_token"))).isEqualTo("external-linked");
        assertThat(completed.header(HttpHeaders.SET_COOKIE))
            .startsWith("__Host-external-login=;")
            .contains("Max-Age=0", "Secure", "Path=/;");
    }

    /** AC24. */
    @Test
    void shouldIgnoreTheHeadersOfAnUntrustedProxy() throws Exception {
        Response started = send(untrustedProxy, "POST", API + "/google/start", "{}", "Host: app.example.com", "X-Forwarded-Proto: https");

        assertThat(parameters(JsonPath.read(started.body(), "$.authorizationUrl"))).containsEntry(
            "redirect_uri",
            "http://app.example.com/api/v1/external-login/google/callback"
        );
        assertThat(started.header(HttpHeaders.SET_COOKIE)).startsWith("external-login=").doesNotContain("Secure");
    }

    /** AC24: in sviluppo il proxy di Angular mantiene il dominio del browser. */
    @Test
    void shouldReturnToTheAngularProxyInDevelopment() throws Exception {
        Response started = send(behindProxy, "POST", API + "/google/start", "{}", "Host: localhost:4200");

        assertThat(parameters(JsonPath.read(started.body(), "$.authorizationUrl"))).containsEntry(
            "redirect_uri",
            "http://localhost:4200/api/v1/external-login/google/callback"
        );
        assertThat(started.header(HttpHeaders.SET_COOKIE)).startsWith("external-login=").doesNotContain("Secure");
    }

    private static String[] with(String[] headers, String header) {
        String[] all = Arrays.copyOf(headers, headers.length + 1);
        all[headers.length] = header;
        return all;
    }

    private record Response(int status, List<String> headers, String body) {
        String header(String name) {
            return headers
                .stream()
                .filter(line -> line.regionMatches(true, 0, name + ":", 0, name.length() + 1))
                .map(line -> line.substring(name.length() + 1).strip())
                .findFirst()
                .orElse(null);
        }
    }

    /** Una richiesta scritta a mano: il client HTTP di Java non lascia scegliere l'header {@code Host}. */
    private static Response send(
        ServletWebServerApplicationContext instance,
        String method,
        String path,
        String body,
        String... headers
    ) throws IOException {
        try (Socket socket = new Socket("127.0.0.1", instance.getWebServer().getPort())) {
            socket.setSoTimeout(20_000);
            String request =
                // HTTP/1.0: la risposta finisce con la connessione e non è a pezzi.
                method +
                " " +
                path +
                " HTTP/1.0\r\n" +
                String.join("\r\n", headers) +
                "\r\nContent-Type: application/json\r\nContent-Length: " +
                body.length() +
                "\r\nConnection: close\r\n\r\n" +
                body;
            socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
            String response = new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            int end = response.indexOf("\r\n\r\n");
            List<String> lines = List.of(response.substring(0, end).split("\r\n"));
            return new Response(
                Integer.parseInt(lines.getFirst().split(" ")[1]),
                lines.subList(1, lines.size()),
                response.substring(end + 4)
            );
        }
    }
}
