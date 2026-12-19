package com.basewebapp.web.rest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Controller di test che simula un CRUD generato da JHipster su {@code /api/test-entities} (B7):
 * stessi metodi e percorsi di un {@code <Entità>Resource} generato e, come quello, nessuna
 * annotazione di sicurezza. Serve a verificare il default di {@code SecurityConfiguration} per i
 * CRUD generati. Vive solo in {@code src/test}: l'applicazione non lo contiene.
 */
@RestController
@RequestMapping("/api/test-entities")
public class TestEntityResource {

    @PostMapping("")
    public ResponseEntity<Void> create() {
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @PutMapping("/{id}")
    public ResponseEntity<Void> update(@PathVariable("id") Long id) {
        return ResponseEntity.ok().build();
    }

    @PatchMapping(value = "/{id}")
    public ResponseEntity<Void> partialUpdate(@PathVariable("id") Long id) {
        return ResponseEntity.ok().build();
    }

    @GetMapping("")
    public ResponseEntity<Void> getAll() {
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Void> get(@PathVariable("id") Long id) {
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") Long id) {
        return ResponseEntity.noContent().build();
    }
}
