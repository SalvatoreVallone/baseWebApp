package com.basewebapp.web.rest.api;

import com.basewebapp.service.InvalidPasswordException;
import com.basewebapp.service.dto.ExternalIdentitiesDTO;
import com.basewebapp.service.externallogin.ExternalIdentityService;
import com.basewebapp.service.externallogin.ExternalLoginException;
import com.basewebapp.web.externallogin.ExternalLoginStarter;
import com.basewebapp.web.rest.vm.CurrentPasswordVM;
import com.basewebapp.web.rest.vm.ExternalLoginAuthorizationVM;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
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

    private final ExternalLoginStarter starter;

    public ExternalIdentityResource(ExternalIdentityService externalIdentityService, ExternalLoginStarter starter) {
        this.externalIdentityService = externalIdentityService;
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
