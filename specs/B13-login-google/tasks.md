# B13 — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

Spec **approvata** il 2027-01-01 con D1 = B (chiunque, di partenza), D2 = A, D3 = A. Due PR, entrambe innocue a funzione spenta: **backend** (T1–T11) e **frontend** (T12–T18).

## B13a — Google e struttura comune

### Backend

| Id  | Task                                                                                                                                                                                                                                                   | Proprietario | AC                           | Dipende da     | Stato | Nota                                                                                                     |
| --- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------ | ---------------------------- | -------------- | ----- | -------------------------------------------------------------------------------------------------------- |
| T1  | Dipendenza `spring-boot-starter-oauth2-client`; proprietà `application.security.external-login` con controllo all'avvio; definizione di Google con endpoint fissi, dati richiesti in base a R3. Unit test: spento, vuoto, una sola credenziale, acceso | coder        | AC1, AC2                     | —              | [x]   | Credenziali vuote = spento; `sign-up` non valido ferma l'app. Nessun bean `ClientRegistrationRepository` |
| T2  | Changelog, entità `UserExternalIdentity` ed `ExternalLoginAttempt`, repository con lock. IT: vincoli unici, cascata, `SchemaEntitaCoerenzaIT`                                                                                                          | coder        | AC17                         | —              | [x]   | Changelog `20270101161334`; `subject` e `LINK_PENDING` nel tentativo (R8b)                               |
| T3  | Estrarre l'emissione del JWT da `AuthenticateController` in un componente comune                                                                                                                                                                       | coder        | AC5                          | —              | [x]   | `TokenIssuer`                                                                                            |
| T4  | Cookie in una sola classe; eccezione per nome in `SecurityRulesTest` e prova in `SecurityRulesSelfTest` che un'altra classe fallisce ancora                                                                                                            | coder        | AC4, AC24                    | —              | [x]   | `ExternalLoginCookie`                                                                                    |
| T5  | Servizio dei tentativi: creazione, presa al ritorno con impronta e `state`, esito, consumo unico, pulizia degli scaduti. Adattatore `AuthorizationRequestRepository` che ripristina `nonce`, verificatore e provider. Test, anche concorrenti          | coder        | AC4, AC6, AC8                | T2, T4         | [x]   | `ExternalLoginAttempts`, `AttemptAuthorizationRequestRepository`                                         |
| T6  | Catena separata per il ritorno: header di sicurezza come la principale, `Referrer-Policy: no-referrer`, decoder e client HTTP con tempi massimi, nessun salvataggio dei token di Google, redirect fisso                                                | coder        | AC1, AC6, AC7, AC10, AC11    | T1, T5         | [x]   | `ExternalLoginConfiguration`, attiva solo con le credenziali                                             |
| T7  | Risoluzione dell'utente: identità collegata, stato e ruoli dal database, creazione con `EXTERNAL_LOGIN_SIGN_UP` (login generato, email libera, registrazione mai confermata, corsa fra due primi accessi)                                              | coder        | AC12–AC16                    | T2             | [x]   | `ExternalIdentityLinker`, `UserService.createExternalUser`                                               |
| T8  | Endpoint pubblici (`providers`, `start`, `complete`) e del profilo (`external-identities`), errori RFC 7807, regole in `SecurityConfiguration`, percorsi che ignorano il token, matrice degli accessi                                                  | coder        | AC1, AC3–AC5, AC8, AC18–AC21 | T3, T5, T6, T7 | [x]   | `ExternalLoginResource`, `ExternalIdentityResource`                                                      |
| T9  | Limite proprio degli avvii; `link` e `unlink` nell'elenco predefinito di `account-rate-limit.paths`                                                                                                                                                    | coder        | AC22                         | T8             | [x]   | `ExternalLoginRateLimiter`                                                                               |
| T10 | Audit, contatore per provider ed esito, causa dei rifiuti nei log senza valori; maschera di `LoggingAspect` estesa se serve                                                                                                                            | coder        | AC23                         | T7, T8         | [x]   | Email tolta da `User.toString()` (codice generato)                                                       |
| T11 | Provider OIDC finto in-process e IT del flusso completo: ogni riga di AC7, annullamento, risposta lenta, due contesti sullo stesso database, header del proxy, log a `DEBUG`                                                                           | coder        | AC4–AC16, AC18–AC24          | T6–T10         | [x]   | Provati anche togliendo un controllo alla volta                                                          |

### Frontend

| Id  | Task                                                                                                                                                     | Proprietario | AC                         | Dipende da | Stato | Nota                                 |
| --- | -------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------ | -------------------------- | ---------- | ----- | ------------------------------------ |
| T12 | Servizio e rotta `login/external`: completamento, salvataggio del token, ritorno alla pagina richiesta, errori nella pagina, annuncio dell'esito. Vitest | coder        | AC5, AC8, AC10, AC11, AC26 | T8         | [ ]   | La rotta va prima di `login`         |
| T13 | Pulsante in `login.html` guidato da `providers`, con logo locale. Vitest: spento, acceso, elenco non raggiungibile, `429`, _Ricordami_                   | coder        | AC1, AC25, AC26            | T8, U0     | [ ]   | Linee guida da verificare alla fonte |
| T14 | Sezione in _Impostazioni_: stato, collegamento, scollegamento, password sbagliata, amministratore. Vitest                                                | coder        | AC1, AC18–AC21, AC26       | T8, T12    | [ ]   |                                      |
| T15 | Chiavi della sezione _Testi e chiavi i18n_ in `en` e `it`                                                                                                | etichette    | AC26                       | —          | [ ]   | In parallelo; controllo `--rigoroso` |

### Deploy, consumer, documenti

| Id  | Task                                                                                                                                                                                                              | Proprietario | AC        | Dipende da    | Stato | Nota                       |
| --- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------ | --------- | ------------- | ----- | -------------------------- |
| T16 | Variabili in `application-prod.yml`, `compose.yml`, `.env.example`; smoke test: elenco dei provider leggibile, avvio con provider sconosciuto `404`, nessun cookie sulla pagina principale. Test dello smoke test | coder        | AC2, AC25 | T8            | [ ]   | CSP invariata              |
| T17 | Prova di `create-app` e `update-from-base` su un consumer con entità                                                                                                                                              | coder        | AC27      | T13, T14, T16 | [ ]   | Annotare i conflitti reali |
| T18 | Documenti elencati negli _Impatti_, con procedura per Google, regola sull'amministratore nato da Google e nota sul service worker                                                                                 | coder        | AC27      | T17           | [ ]   |                            |

## Passi dell'utente

| Id  | Cosa                                                                                                    | Prima di | Nota                                                                                        |
| --- | ------------------------------------------------------------------------------------------------------- | -------- | ------------------------------------------------------------------------------------------- |
| U0  | Consegnare il logo ufficiale del pulsante, o autorizzare l'accesso a `developers.google.com`            | T13      | Fatto il 2027-01-01: sito autorizzato                                                       |
| U1  | Progetto e schermata di consenso su Google Cloud                                                        | U4       | Procedura nell'analisi                                                                      |
| U2  | Credenziale _Web application_ con gli indirizzi di ritorno                                              | U4       |                                                                                             |
| U3  | Credenziali nell'ambiente                                                                               | U4       | Mai in git né in chat                                                                       |
| U4  | Prova con un account Google vero, in locale e poi sul dominio: collegare, uscire, rientrare, scollegare | chiusura | Il provider finto non prova la configurazione di Google. Il target Cloud Run dipende da B4a |

## B13b — Apple

Nessun task: spec propria dopo la chiusura di B13a.

## Verifica finale

- [ ] Comandi della skill `verifica` per le aree toccate, con esito riportato
- [ ] Controllo i18n `--rigoroso` verde
- [ ] Controllo append-only dei changelog verde
- [ ] Scansione delle dipendenze senza nuove High o Critical
- [ ] Revisione del `revisore` senza punti bloccanti
