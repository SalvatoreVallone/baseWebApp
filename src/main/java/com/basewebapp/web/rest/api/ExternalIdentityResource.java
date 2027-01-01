package com.basewebapp.web.rest.api;

import com.basewebapp.service.InvalidPasswordException;
import com.basewebapp.service.dto.ExternalIdentitiesDTO;
import com.basewebapp.service.dto.ExternalIdentityDTO;
import com.basewebapp.service.externallogin.ExternalIdentityService;
import com.basewebapp.service.externallogin.ExternalLoginException;
import com.basewebapp.service.externallogin.ExternalLoginService;
import com.basewebapp.web.externallogin.ExternalLoginCookie;
import com.basewebapp.web.externallogin.ExternalLoginStarter;
import com.basewebapp.web.rest.vm.CurrentPasswordVM;
import com.basewebapp.web.rest.vm.ExternalLoginAuthorizationVM;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Account esterni dell'utente corrente (B13). Aperto a ogni utente autenticato in {@code SecurityConfiguration}: nessuno può
 * indicare un altro utente.
 */
@ApiV1
@RequestMapping("/external-identities")
public class ExternalIdentityResource {

    private final ExternalIdentityService externalIdentityService;

    private final ExternalLoginService externalLoginService;

    private final ExternalLoginStarter starter;

    public ExternalIdentityResource(
        ExternalIdentityService externalIdentityService,
        ExternalLoginService externalLoginService,
        ExternalLoginStarter starter
    ) {
        this.externalIdentityService = externalIdentityService;
        this.externalLoginService = externalLoginService;
        this.starter = starter;
    }

    /**
     * {@code GET /api/v1/external-identities} : gli account collegati all'utente corrente.
     *
     * @return gli account, e se ne può collegare
     */
    @GetMapping
    public ExternalIdentitiesDTO getExternalIdentities() {
        return externalIdentityService.findMine();
    }

    /**
     * {@code POST /api/v1/external-identities/:provider/link} : avvia il collegamento di un account all'utente corrente.
     *
     * @param provider identificatore del provider
     * @param confirmation la password attuale
     * @param request la richiesta, da cui si ricava l'indirizzo di ritorno
     * @param response la risposta, che riceve il cookie
     * @return {@code 200} con l'indirizzo del provider
     * @throws ExternalLoginException {@code 404} se il provider è spento, {@code 403} per un amministratore, {@code 409} se
     *     l'utente ha già un account di quel provider
     * @throws InvalidPasswordException {@code 400} se la password è sbagliata
     */
    @PostMapping("/{provider}/link")
    public ExternalLoginAuthorizationVM link(
        @PathVariable("provider") @Size(max = 50) String provider,
        @Valid @RequestBody CurrentPasswordVM confirmation,
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        Long userId = externalIdentityService.checkLink(provider, confirmation.password());
        return new ExternalLoginAuthorizationVM(starter.startLink(provider, userId, request, response));
    }

    /**
     * {@code POST /api/v1/external-identities/link/complete} : conclude il collegamento tornato dal provider in questo
     * browser, se l'utente corrente è quello che lo ha avviato.
     *
     * @param request la richiesta, con il cookie
     * @param response la risposta, che toglie il cookie se il tentativo è stato consumato
     * @return {@code 200} con l'account collegato
     * @throws ExternalLoginException {@code 400} se il collegamento non c'è, è scaduto o è di un altro utente, {@code 403} per
     *     un amministratore, {@code 409} se l'account è di un altro utente o l'utente ne ha già uno di quel provider
     */
    @PostMapping(path = "/link/complete", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ExternalIdentityDTO completeLink(HttpServletRequest request, HttpServletResponse response) {
        Long userId = externalIdentityService.currentUserId();
        ExternalIdentityDTO identity;
        try {
            identity = externalLoginService.completeLink(ExternalLoginCookie.read(request).orElse(null), userId);
        } catch (ExternalLoginException e) {
            if (e.getReason() != ExternalLoginException.Reason.EXPIRED) {
                ExternalLoginCookie.clear(request, response);
            }
            // Con EXPIRED il cookie resta: può appartenere a un accesso ancora in corso.
            throw e;
        }
        ExternalLoginCookie.clear(request, response);
        return identity;
    }

    /**
     * {@code POST /api/v1/external-identities/:provider/unlink} : scollega un account dall'utente corrente. Non è un
     * {@code DELETE} perché la password sta nel corpo.
     *
     * @param provider identificatore del provider
     * @param confirmation la password attuale
     * @return {@code 204}, anche se non era collegato
     * @throws ExternalLoginException {@code 404} se il provider è spento
     * @throws InvalidPasswordException {@code 400} se la password è sbagliata
     */
    @PostMapping("/{provider}/unlink")
    public ResponseEntity<Void> unlink(
        @PathVariable("provider") @Size(max = 50) String provider,
        @Valid @RequestBody CurrentPasswordVM confirmation
    ) {
        externalIdentityService.unlink(provider, confirmation.password());
        return ResponseEntity.noContent().build();
    }
}
