# B9 — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

Spec **approvata** il 2026-12-22. B9a si fa prima del go-live di San Pietro, B9b e B9c dopo. Si sviluppa in baseWebApp, una
PR per parte.

## B9a — Effetto immediato

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | `UserAccessService` con cache (60 s, svuotata alle modifiche) e convertitore del JWT che legge ruoli e stato dal database | coder | AC1, AC2, AC4 | — | [x] | D4. Cache per id utente, svuotata a fine transazione; id e login del token confrontati con il database; `401`/`503` problem+json; login ed endpoint pubblici dell'account ignorano il token. Revisione: `@DynamicUpdate` su `User` e lock in modifica e attivazione, login senza cache, `403` con corpo, `userId` solo intero |
| T2 | Protezione dell'ultimo admin in `UserService`, con lock; `409` problem+json | coder | AC3 | — | [x] | Lock sulla riga `ROLE_ADMIN`; `409` con `message` `error.lastAdmin`, anche per `DELETE /api/authorities/ROLE_ADMIN` |
| T3 | IT: stesso token prima e dopo la modifica, token alterato nei ruoli, concorrenza, numero di letture; adattare i test con token senza utente; aggiornare `sicurezza.md` | coder | AC1–AC4 | T1, T2 | [x] | `UserAccessIT`, `UserAccessTokenIT`, `UserAccessServiceTest`, `UserAccessAuthoritiesConverterTest`. Test esistenti toccati: vedi sotto |
| T4 | Chiave `error.lastAdmin` | etichette | AC15 | T2 | [x] | `error.json` it/en, fatta dal coder; verificata in `alert-error.spec.ts`. Revisione: aggiunte `error.http.401` e `error.http.503` |
| T4a | Account disattivati non sostituibili in registrazione; limite di login sul percorso decodificato | coder | R4a, R4b | T1 | [x] | Aggiunto dopo la revisione. `AccountResourceIT.testRegisterDoesNotRemoveADeactivatedAccount`, `LoginRateLimitIT` |

**Test esistenti adattati in T3** (supporto e configurazione; nessuna asserzione cambiata o tolta):

- `JwtAuthenticationTestUtils`: i token di prova hanno anche `userId`, come quelli veri; senza, ora sono rifiutati.
- `SecurityConfigurationSlice`: aggiunto `TestUserAccessService`, utenti fissi per i contesti senza
  database. I ruoli vengono da lì e non dal token.
- `ProdManagementExposureIT`: tolta `OAuth2ResourceServerAutoConfiguration`, che serviva solo a leggere il claim `auth`.
- `src/test/resources/config/application.yml`: tolta la proprietà `authorities-claim-name`, come in quello principale.
- `alert-error.spec.ts`: aggiunti i casi del `409` e della risposta senza corpo.

## B9b — Permessi e ruoli

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T5 | `PermissionContributor`, catalogo e validazione all'avvio | coder | AC7, AC8 | T1 | [x] | `PermissionCatalog`: codici `area.azione` in minuscolo, avvio fermato se duplicati o malformati. La base non ne dichiara |
| T6 | Tabelle `app_role` (con padre) e `app_role_permission`, ruoli di sistema, ruoli iniziali creati una volta sola | coder | AC7, AC9 | T5 | [x] | Changelog `20261228114051_…`. In più la tabella `app_initial_role`, che ricorda i ruoli già creati (AC9), e `async-start` a `false`. `InitialRoles`, bean `InitialRole` sempre sotto un padre |
| T7 | `RoleService` con albero (permessi entro quelli del padre, spostamento, cicli, cascata, ruoli in radice) e API `/api/v1/permissions`, `/api/v1/roles`; chiusura delle scritture su `/api/authorities`; audit | coder | AC5–AC7, AC10, AC15 | T6 | [x] | `RoleService` con lo stesso lock dell'ultimo admin; errori in `convenzioni-api.md` §2; scritture su `/api/authorities` tolte (`405`); `PUT /api/admin/users` rifiuta i ruoli inesistenti (`422`). `RoleResourceIT` |
| T8 | Permessi, e `ROLE_ADMIN` per i ruoli in radice, nelle authority della richiesta e in `/api/account` | coder | AC5, AC6, AC6b | T5, T6 | [x] | Una sola query per utente, cache svuotata per tutti a ogni modifica dei ruoli; `DefaultAccountsGuard` conta i ruoli in radice |
| T9 | Test di matrice di B7 esteso ai permessi | coder | AC11 | T8 | [x] | `AccessRule.withPermission`; gli endpoint admin si provano anche con tutti i permessi del catalogo |
| T10 | Frontend: `hasPermission`, direttiva, guard, pagina *Ruoli* ad albero, nomi dei ruoli nella gestione utenti | coder | AC6a–AC6c, AC12 | T7, T8 | [x] | Direttiva `*jhiHasPermission` (ESLint impone il prefisso `jhi`). La pagina *Ruoli* sostituisce quelle generate delle authority; `app.routes.spec.ts` fallisce se una rigenerazione completa dell'app (es. aggiornamento di JHipster) rimette la rotta; il `jhipster jdl` della guida non la rimette. Al primo `403` il menu si aggiorna (`access-changed.interceptor.ts`) |
| T11 | Chiavi i18n (it, en) | etichette | AC15 | T10 | [x] | `roles.json` e 11 `error.role*` in it e en, fatte dal coder con la skill `etichette-i18n` |
| T12 | Prova di aggiornamento di un consumer senza contributor; guida per dichiarare permessi e ruoli iniziali | coder | AC13 | T5–T10 | [x] | `docs/guida-permessi-ruoli.md`, applicata a un consumer con due ruoli iniziali; consumer senza contributor aggiornato da `origin/main` con il suo database. Fase `permessi` in `verifica-consumer.sh` |

**Dopo la revisione del backend.** Nomi dei ruoli con almeno una lettera o cifra e senza caratteri invisibili, uniformati in NFC;
`administrator=true|false` nell'audit; `RoleResourceIT` e `InitialRolesIT` indipendenti da permessi e ruoli iniziali del consumer.
`application.liquibase.async-start` resta: `ApplicationProperties` rifiuta i nomi sconosciuti, quindi toglierla fermerebbe chi la
imposta. Il divieto di metterla a `true` è in `sicurezza.md` §4.3.

**Test esistenti cambiati**: `AuthorityResourceIT` (creazione ed eliminazione ora `405`), `UserAccessIT` (idem per
`ROLE_ADMIN`), costruttori e mock di `UserAccessServiceTest`, `UserAccessTokenIT`, `TestUserAccessService` e
`DefaultAccountsGuardTest`; `ExceptionTranslatorIT` prova la violazione vera della chiave esterna da un controller di test,
perché `DELETE /api/authorities` non c'è più; `SchemaEntitaCoerenzaIT` controlla anche le tabelle delle `@ElementCollection`.

## B9c — Gestione utenti delegata

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T13 | Servizio con le regole dell'albero (R18) e facciate `/api/v1/managed-users` | coder | AC14, AC15 | B9b | [x] | D5. `ManagedUserService`, `ManageableRoles`, `users.manage` dichiarato dalla base. Solo creare, disattivare e assegnare ruoli: niente modifica dei dati, riattivazione o eliminazione. Prove in `ManagedUserResourceIT` |
| T14 | Frontend: gestione utenti per chi ha `users.manage`, solo con i ruoli assegnabili | coder | AC14 | T13 | [x] | Pagina *Utenti* (`app/managed-users`); caselle dei ruoli in comune con la gestione utenti (`role-checkboxes`). Un amministratore usa la sua pagina |
| T15 | Chiavi i18n (it, en) | etichette | AC15 | T14 | [x] | `managed-users.json`, `error.roleNotAssignable`, `error.rolesNotTogether`; `roles.emptyCatalog` riscritta. Fatto dal coder con la skill `etichette-i18n`, su richiesta |

**Scelte dove la spec lasciava spazio**, sempre la più restrittiva: i ruoli di un utente stanno tutti sotto **lo stesso** ruolo di chi
gestisce; con `ROLE_USER` insieme ad altri, un'authority vecchia o nessun ruolo l'utente resta agli amministratori; login o email già usati
si possono scoprire e la creazione è nel limite di richieste di B11. Motivi in `sicurezza.md` §4.4.

**Dopo la revisione.** Una pagina oltre il limite di JPA dà `400` su tutte le liste (`PaginationConfiguration`); senza ruoli assegnabili
*Nuovo utente* lo spiega invece di mostrare il modulo; elenco e paginazione stanno in 360 px. Il limite di richieste resta in comune con
le registrazioni: un conteggio per utente è in `sicurezza.md` §6.

**Test esistenti cambiati**: `roles.spec.ts` e `role-update.spec.ts` (il catalogo non è più vuoto), `AbstractApiAuthorizationMatrixIT`
(regola di framework in più), `AccountRateLimitIT` (percorso in più).

## Verifica finale (per ogni parte)

- [ ] Comandi della skill `verifica` per le aree toccate, con esito riportato
- [ ] Skill `security-review` sulla PR
- [x] Prova nel browser: ruolo creato, assegnato, tolto con la sessione aperta (B9b)
- [x] Prova nel browser: tre livelli di ruoli, creazione, ruoli, disattivazione, permesso tolto con la pagina aperta (B9c)
- [ ] Revisione del `revisore` senza punti bloccanti
