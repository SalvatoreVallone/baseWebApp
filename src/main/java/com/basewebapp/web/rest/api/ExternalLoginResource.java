package com.basewebapp.web.rest.api;

import com.basewebapp.security.DomainUserDetailsService.UserWithId;
import com.basewebapp.security.ExternalLoginProviders;
import com.basewebapp.security.TokenIssuer;
import com.basewebapp.service.externallogin.ExternalLoginCompletion;
import com.basewebapp.service.externallogin.ExternalLoginException;
import com.basewebapp.service.externallogin.ExternalLoginService;
import com.basewebapp.web.externallogin.ExternalLoginCookie;
import com.basewebapp.web.externallogin.ExternalLoginStarter;
import com.basewebapp.web.rest.vm.ExternalLoginAuthorizationVM;
import com.basewebapp.web.rest.vm.ExternalLoginCompletionVM;
import com.basewebapp.web.rest.vm.ExternalLoginCompletionVM.Outcome;
import com.basewebapp.web.rest.vm.ExternalLoginProviderVM;
import com.basewebapp.web.rest.vm.ExternalLoginStartVM;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Accesso con un provider esterno (B13): endpoint pubblici, aperti in {@code SecurityConfiguration}. Il ritorno dal provider
 * non è qui: lo gestisce una catena di sicurezza separata. Nessuno risponde {@code 401}, che farebbe uscire l'utente.
 */
@ApiV1
@RequestMapping("/external-login")
public class ExternalLoginResource {

    private final ExternalLoginProviders providers;

    private final ExternalLoginStarter starter;

    private final ExternalLoginService externalLoginService;

    private final TokenIssuer tokenIssuer;

    public ExternalLoginResource(
        ExternalLoginProviders providers,
        ExternalLoginStarter starter,
        ExternalLoginService externalLoginService,
        TokenIssuer tokenIssuer
    ) {
        this.providers = providers;
        this.starter = starter;
        this.externalLoginService = externalLoginService;
        this.tokenIssuer = tokenIssuer;
    }

    /**
     * {@code GET /api/v1/external-login/providers} : i provider attivi, da cui il frontend decide quali pulsanti mostrare.
     *
     * @return i provider, vuoto se la funzione è spenta
     */
    @GetMapping("/providers")
    public List<ExternalLoginProviderVM> getProviders() {
        return providers.ids().stream().map(ExternalLoginProviderVM::new).toList();
    }

    /**
     * {@code POST /api/v1/external-login/:provider/start} : avvia un accesso e manda il cookie che lo lega al browser.
     *
     * @param provider identificatore del provider
     * @param start le scelte della persona
     * @param request la richiesta, da cui si ricava l'indirizzo di ritorno
     * @param response la risposta, che riceve il cookie
     * @return {@code 200} con l'indirizzo del provider
     * @throws ExternalLoginException {@code 404} se il provider non esiste o è spento
     */
    @PostMapping("/{provider}/start")
    public ExternalLoginAuthorizationVM start(
        @PathVariable("provider") @Size(max = 50) String provider,
        @Valid @RequestBody ExternalLoginStartVM start,
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        boolean rememberMe = Boolean.TRUE.equals(start.rememberMe());
        return new ExternalLoginAuthorizationVM(starter.startSignIn(provider, rememberMe, start.langKey(), request, response));
    }

    /**
     * {@code POST /api/v1/external-login/complete} : consegna, una volta sola, l'esito dell'accesso del browser che
     * chiama. Un collegamento non lo conclude: dice solo che è da confermare, con {@link
     * ExternalIdentityResource#completeLink}. Accetta solo JSON, che una pagina di un altro sito non può inviare senza il
     * permesso del CORS.
     *
     * @param request la richiesta, con il cookie
     * @param response la risposta, che toglie il cookie se il tentativo è stato consumato
     * @return {@code 200} con il token dell'app, o con il provider da collegare
     * @throws ExternalLoginException {@code 400} o {@code 403} con il motivo
     */
    @PostMapping(path = "/complete", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ExternalLoginCompletionVM complete(HttpServletRequest request, HttpServletResponse response) {
        ExternalLoginCompletion completion;
        try {
            completion = externalLoginService.complete(ExternalLoginCookie.read(request).orElse(null));
        } catch (ExternalLoginException e) {
            if (e.getReason() != ExternalLoginException.Reason.EXPIRED) {
                ExternalLoginCookie.clear(request, response);
            }
            // Con EXPIRED il cookie resta: può appartenere a un accesso ancora in corso.
            throw e;
        }
        UserWithId user = completion.user();
        if (user == null) {
            // Il cookie serve ancora, per la conferma.
            return new ExternalLoginCompletionVM(Outcome.LINK_PENDING, null, null, completion.provider());
        }
        ExternalLoginCookie.clear(request, response);
        var authentication = UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities());
        String token = tokenIssuer.createToken(authentication, completion.rememberMe());
        return new ExternalLoginCompletionVM(Outcome.SIGNED_IN, token, completion.rememberMe(), null);
    }
}
