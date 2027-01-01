package com.basewebapp.web.externallogin;

import com.basewebapp.service.externallogin.ExternalLoginAttempts;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;

/**
 * Cookie che lega al browser un accesso con un provider esterno (B13): senza, un indirizzo di ritorno preparato da altri
 * farebbe entrare la persona nell'utente di un aggressore. Contiene solo un valore casuale.
 *
 * <p>È l'unica classe dell'app che usa i cookie: {@code SecurityRulesTest} la esclude per nome. Non autentica le richieste
 * all'API, quindi la protezione CSRF resta inutile: lo leggono solo il ritorno, la consegna dell'esito e la conferma
 * di un collegamento, che chiede anche il token dell'app; con
 * {@code SameSite=Lax} un {@code POST} da un altro sito non lo porta.</p>
 */
public final class ExternalLoginCookie {

    /** Con HTTPS: il prefisso {@code __Host-} impedisce a un sottodominio o a una pagina HTTP di sostituirlo. */
    static final String SECURE_NAME = "__Host-external-login";

    /** Con HTTP, cioè solo in sviluppo: lì non tutti i browser accettano cookie {@code Secure}. */
    static final String PLAIN_NAME = "external-login";

    private ExternalLoginCookie() {}

    /**
     * Manda il cookie al browser, al posto di quello di un avvio precedente.
     *
     * @param request la richiesta, che dice se la connessione è HTTPS, anche dietro il proxy
     * @param response la risposta, non ancora iniziata
     * @param ticket il valore casuale del tentativo
     */
    public static void write(HttpServletRequest request, HttpServletResponse response, String ticket) {
        add(request, response, ticket, ExternalLoginAttempts.START_VALIDITY);
    }

    /**
     * Toglie il cookie dal browser.
     *
     * @param request la richiesta
     * @param response la risposta, non ancora iniziata
     */
    public static void clear(HttpServletRequest request, HttpServletResponse response) {
        add(request, response, "", Duration.ZERO);
    }

    /**
     * Legge il cookie.
     *
     * @param request la richiesta
     * @return il valore del tentativo, vuoto se il cookie manca; con HTTPS quello senza prefisso si ignora
     */
    public static Optional<String> read(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        String name = name(request);
        return Arrays.stream(cookies)
            .filter(cookie -> name.equals(cookie.getName()))
            .map(Cookie::getValue)
            .filter(value -> !value.isBlank())
            .findFirst();
    }

    /**
     * Scrive l'header {@code Set-Cookie}.
     *
     * @param request la richiesta
     * @param response la risposta
     * @param value il valore
     * @param maxAge la durata, zero per togliere il cookie
     */
    private static void add(HttpServletRequest request, HttpServletResponse response, String value, Duration maxAge) {
        ResponseCookie cookie = ResponseCookie.from(name(request), value)
            .httpOnly(true)
            .secure(request.isSecure())
            .sameSite("Lax")
            .path("/")
            .maxAge(maxAge)
            .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    /**
     * Il nome del cookie per questa connessione.
     *
     * @param request la richiesta
     * @return il nome, con il prefisso {@code __Host-} se è HTTPS
     */
    private static String name(HttpServletRequest request) {
        return request.isSecure() ? SECURE_NAME : PLAIN_NAME;
    }
}
