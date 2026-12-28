package com.basewebapp.web.rest.api;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Facciata {@link ApiV1} di test su {@code /api/v1/admin} (B12), senza {@code @PreAuthorize}: verifica
 * che il default di {@code /api/v1/admin/**} sia "solo admin" e che un
 * {@code ApiAuthorizationCustomizer} possa aprire una sola area. Vive solo in {@code src/test}.
 */
@ApiV1
@RequestMapping("/admin")
public class TestAdminAreaApi {

    @GetMapping("/test-area")
    public ResponseEntity<Void> getArea() {
        return ResponseEntity.ok().build();
    }

    @GetMapping("/test-other-area")
    public ResponseEntity<Void> getOtherArea() {
        return ResponseEntity.ok().build();
    }
}
