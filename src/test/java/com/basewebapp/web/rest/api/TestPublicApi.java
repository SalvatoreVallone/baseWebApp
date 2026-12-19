package com.basewebapp.web.rest.api;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Facciata {@link ApiV1} di test su {@code /api/v1/test-public} (B7), senza {@code @PreAuthorize}:
 * verifica che il default di {@code /api/v1/**} resti "autenticato" e che un
 * {@code ApiAuthorizationCustomizer} possa aprirla agli anonimi. Vive solo in {@code src/test}.
 */
@ApiV1
@RequestMapping("/test-public")
public class TestPublicApi {

    @GetMapping("")
    public ResponseEntity<Void> get() {
        return ResponseEntity.ok().build();
    }
}
