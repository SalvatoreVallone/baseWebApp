---
name: stile-codice
description: "Stile e convenzioni di codice di baseWebApp e delle webapp che la usano: backend Java/Spring Boot (layering, configurazione, errori, log, test) e frontend Angular (componenti standalone, signal, i18n, test). Da usare prima di scrivere o revisionare codice; ogni convenzione è ricavata dal codice esistente e dagli step già fatti."
---

# Stile del codice

Le regole valgono per il framework e per i consumer. Sono **ricavate dal codice reale**, non da gusti
generali: quando una regola cita un esempio, l'esempio è nel repo.

## Come usarla senza sprecare contesto

Leggi **solo** il file della parte che tocchi:

- backend Java, configurazione, test JUnit → [`java.md`](java.md)
- frontend Angular, template, test Vitest → [`frontend.md`](frontend.md)

## Principi trasversali

1. **Coerenza prima dell'originalità.** Prima di introdurre un pattern, cerca come il repo fa già la
   stessa cosa e seguilo. Un pattern nuovo si introduce solo se la spec lo richiede, e va aggiunto in
   fondo a questo file (sotto).
2. **Codice generato vs codice nostro.** Il generato da JHipster si tocca il meno possibile: ogni
   modifica si perde o va riconciliata a ogni rigenerazione. Il codice nostro vive in punti
   riconoscibili (`web/rest/api`, `security/LoginRateLimiter`, `starters/`, ...).
3. **Lingue.** Commenti e Javadoc del codice **nostro** in italiano; codice generato, messaggi di log,
   messaggi di errore delle API e nomi in inglese.
4. **Niente segreti né PII nei log**: token, chiavi di attivazione/reset, password, email (vedi
   `docs/sicurezza.md` §5.2 e §7).
5. **Formattazione**: Prettier (Java, TS, HTML, JSON, YAML), `printWidth` 140, apici singoli in TS. Si
   applica con `npx prettier --write <file>` sui soli file toccati.

## Convenzioni aggiunte

Quando l'utente approva una convenzione nuova in uno sviluppo, va registrata qui (data, regola,
motivo, esempio), così coder e revisore la applicano da subito.

| Data | Regola | Motivo | Esempio |
|------|--------|--------|---------|
| 2026-12-19 | Ogni endpoint nuovo sotto `/api/**` ha una regola esplicita (bean `ApiAuthorizationCustomizer` o `@PreAuthorize`) oppure un'eccezione dichiarata in `exceptions()` della sottoclasse di `AbstractApiAuthorizationMatrixIT`; non si modifica `SecurityConfiguration` per aprire un endpoint di dominio | B7: il default di `/api/**` è `ROLE_ADMIN` e il test della matrice fallisce su ogni apertura non dichiarata, anche nei consumer | `ApiAuthorizationCustomizerIT.TestCustomizers` (customizer), `ApiAuthorizationMatrixSelfTestIT.DeclaredOpening` (eccezione) |
| 2026-12-19 | Ogni entità del JDL è annotata `@EntityAuthority(ROLE_ADMIN)`; le letture si aprono con `@EntityReadAuthority(<ruolo>)` più un `ApiAuthorizationCustomizer` (doppia chiave) | B7, decisione dell'utente dopo la revisione: senza l'annotazione `<Entità>ResourceIT` generato gira come `ROLE_USER` e riceve 403; l'annotazione sopravvive alle rigenerazioni | `docs/guida-entita-jdl.md` §2 e §4, `JdlEntityAuthorityTest` |
| 2026-12-20 | I changelog Liquibase scritti a mano si chiamano `<timestamp UTC>_updated_entity_<Entità>_<cosa>.xml` (timestamp di `date -u +%Y%m%d%H%M%S`), hanno `author` uguale al `baseName` dell'app (mai `jhipster`) e si includono in `master.xml` subito prima della needle `jhipster-needle-liquibase-add-incremental-changelog`; un changelog già in `main` non si modifica | B8 (D6): si distinguono da quelli generati e restano nell'ordine di applicazione; il controllo append-only e `SchemaEntitaCoerenzaIT` fermano la CI sugli errori | `docs/guida-entita-jdl.md` §3.2–§3.3 |
| 2026-12-27 | Javadoc completi, nessun nome di classe qualificato, controlli di sicurezza su ogni metodo e API; dopo ogni `jhipster jdl` si esegue `tools/regole-java/completa-generato.mjs` | B12, richiesta dell'utente: regole verificate da Checkstyle, `SecurityRulesTest` ed ESLint (i Javadoc da B12b) | `java.md` §*Javadoc, import, sicurezza dei metodi*, `frontend.md` §*Sicurezza* |
