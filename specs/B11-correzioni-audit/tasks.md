# B11 — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | Lingua: componente in `service` che normalizza `langKey` (lingue da `classpath*:i18n/messages_*.properties`, confronto senza maiuscole), usato da `UserService` e `MailService`; test unitario e casi in `MailServiceIT`, `AccountResourceIT`, `UserResourceIT` | coder | AC1, AC2 | — | [ ] | `messages_pt_BR` corrisponde a `pt-br` |
| T2 | `UserService` e `UserResource`: `Locale.ENGLISH` in ogni `toLowerCase`; `PUT` senza `authorities`; `Set<@NotNull String>` in `AdminUserDTO`; IT | coder | AC5, AC7 | T1 | [ ] | Il test con lingua turca ripristina `Locale.getDefault()` |
| T3 | `AuthorityResource`: `ROLE_USER` non eliminabile (`BadRequestAlertException`, `builtinauthority`); `@Pattern` su `Authority.name`; IT | coder | AC3, AC4 | — | [ ] | `ExceptionTranslatorIT.testDataIntegrityViolation` usa `ROLE_USER`: passa a un'altra authority assegnata |
| T4 | `ExceptionTranslator`: detail generico dal 500 in su in prod, 409 per la causa di concorrenza, 400 per l'ordinamento (`PropertyReferenceException` e `UnknownPathException` nella catena delle cause); `ExceptionTranslatorTest` e IT | coder | AC8, AC9, AC10 | — | [ ] | `shouldKeepAMessageWithoutClassNamesInProduction` descrive il comportamento che cambia: va riscritto |
| T5 | Cache: togliere `usersByLogin`, `usersByEmail`, il loro svuotamento e `findOneWithAuthoritiesByEmailIgnoreCase`; adattare `UserResourceIT` e `UserAccessIT`; IT su `/api/account` | coder | AC16 | T2 | [ ] | `userAccessService.evictAfterTransaction` resta. Negli IT le modifiche con `JdbcTemplate` vanno in una transazione (`auto-commit: false`) |
| T6 | `removeNotActivatedUsers` con `lockUserByActivationKey`; IT con attivazione concorrente | coder | AC17 | T5 | [ ] | Serve `maximum-pool-size=5`, come in `UserAccessIT` |
| T7 | Rate limit: `account-rate-limit` in `ApplicationProperties` (soglia di D1), logica delle finestre condivisa con `LoginRateLimiter`, filtro in `SecurityConfiguration`, percorsi verificati all'avvio, `message` `error.http.429` nel corpo di entrambi i 429; `application.yml` commentato, `application-prod.yml`; test unitari e IT | coder | AC11, AC12, AC14 | — | [ ] | Aggiornare `SecurityConfigurationSlice`; limite spento in `src/test/resources/config/application.yml` e acceso nel suo IT. `LoginRateLimiter.protectedPaths()` esclude i percorsi del nuovo limite. Stessa metrica del login, descrizione aggiornata |
| T7a | R9a: intervallo fra due email di reset in `UserService.requestPasswordReset`, con blocco della riga; proprietà e documentazione; IT con richieste ripetute, concorrenti e dopo un reset completato | coder | AC11a | T7 | [ ] | Gli IT esistenti che chiedono più reset di fila non vanno indeboliti: si imposta la data |
| T8 | Log: `User.toString()`, `MailService`, `LoggingAspect` (argomenti il cui nome contiene `password`, `key`, `token` o `secret` → `***`; di una `ResponseEntity` stato e corpo, senza header); IT che cattura i log | coder | AC15 | — | [ ] | Provare con l'aspetto registrato: nei test il profilo `dev` è spento |
| T9 | `SecurityJwtConfiguration`: `Unsupported algorithm` e `Another algorithm expected` → `trackTokenUnsupported`; `TokenAuthenticationSecurityMetersIT` | coder | AC18 | — | [ ] | Aggiornare il Javadoc «never calls it today» |
| T10 | Frontend: validatore dei 72 byte UTF-8 (errore `maxlength`) in registrazione, nuova password, cambio password; messaggio 429 nelle ultime due; pattern nel form authority; testi di riserva nei template uguali a quelli `en`; test Vitest | coder | AC4, AC6, AC13 | — | [ ] | La richiesta reset mostra già l'errore con `jhi-alert-error`: basta `message` di T7 |
| T11 | Chiavi e testi della sezione *Testi* di `analisi.md`, in `en` e `it` | etichette | AC3, AC4, AC6, AC11a, AC13 | — | [ ] | Tre chiavi esistenti cambiano solo testo |
| T12 | `controlla-append-only.mjs`: protetta tutta `config/liquibase/` tranne `master.xml`, confronto dei blob per ignorare i soli permessi; test | coder | AC19 | — | [ ] | Un changelog incluso da fuori `config/liquibase/` resta non controllato: scriverlo nell'intestazione |
| T13 | Starter: timeout nell'auto-configuration con `JdkClientHttpRequestFactory`, `raw` che ammette null; test con un server HTTP locale lento; README e CHANGELOG `0.1.1` | coder | AC20 | — | [ ] | Nessuna release in questo task: vedi D2 |
| T14 | Documenti: `guida-entita-jdl.md` §3 e `create-app.md` (Prettier anche su `src/main/webapp/app/entities/**/*.html`), `sicurezza.md` §4.1 (nuovo limite, consiglio sbagliato tolto), §4.2, §5.2, `convenzioni-api.md` §2 e §3, `deploy.md` §1, roadmap | coder | AC21 | T1–T10, T12, T13 | [ ] | |
| T15 | Prova su un'app con tre entità, una relazione molti-a-molti e una `ManyToOne`: ordinamento, `prettier:check`, `verify` | coder | AC10, AC21 | T14 | [ ] | JDL della prova: `Invoice` con `customer(lastName)` e `Tag`, `filter` su `Customer`, DTO su tutte |

T11 può procedere in parallelo agli altri. Un commit per task.

**Dopo il merge, se D2 = A:** l'utente pubblica `0.1.1` con la procedura del README dello starter; poi una PR porta
`ai-ml-integration-starter.version` a `0.1.1` in `pom.xml`.

## Verifica finale

- [ ] Comandi della skill `verifica` per le aree toccate, con esito riportato (starter e `consumer-check` compresi)
- [ ] Controllo i18n con `--rigoroso`, senza chiavi mancanti
- [ ] Checkstyle, `SecurityRulesTest` e ESLint senza violazioni (regole di B12)
- [ ] Revisione del `revisore` senza punti bloccanti
