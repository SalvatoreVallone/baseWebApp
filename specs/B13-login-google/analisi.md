# B13 — Login con Google (poi Apple)

**Stato:** approvata (2027-01-01: D1 = B, D2 = A, D3 = A) · **Ambito:** framework · **Autore:** analista · **Data:** 2027-01-01

## Contesto e obiettivo

Chi usa una webapp deve poter entrare con il proprio account Google e, in seguito, Apple. La funzione sta nella base e i
consumer la ereditano. Google e Apple dicono solo **chi è** la persona: utenti, ruoli, permessi (B9, B9b, B9c) e token JWT
restano i nostri, e il login con password resta.

- **B13a** — Google e tutta la struttura comune: è la parte specificata qui.
- **B13b** — Apple: solo delineata in fondo, con i vincoli che la struttura di B13a deve già rispettare. Avrà una spec propria.

Già deciso con l'utente: si parte da Google; flusso lato server (Authorization Code); nessuno script di Google nelle pagine;
CSP di produzione invariata; credenziali per app in variabili d'ambiente; senza credenziali la funzione è spenta e il pulsante
non si vede. Le tre decisioni (D1–D3) sono in _Decisioni dell'utente_.

### Come funziona, in breve

Con le credenziali impostate può entrare **chiunque abbia un account Google** (D1 = B), e nessuno viene riconosciuto dall'email:

1. **Persona nuova**: preme _Accedi con Google_ e nasce un utente attivo con il ruolo base. Dalla volta dopo ritrova lo stesso utente.
2. **Persona che ha già un utente**: entra una volta con la password, apre _Impostazioni_, preme _Collega Google_ e riscrive la password.
   Da lì in poi basta Google. Se prova prima, legge un messaggio che spiega proprio questo.
3. **App riservata** (per esempio un gestionale interno): con `EXTERNAL_LOGIN_SIGN_UP=false` Google non crea utenti, e vale solo il punto 2.

## Stato attuale

`java/` = `src/main/java/com/basewebapp/`, `app/` = `src/main/webapp/app/`.

| Fatto                                                                                                        | Dove                                                                                          | Conseguenza                                                                                                  |
| ------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------ |
| CSRF spento e nessuna sessione                                                                               | `java/config/SecurityConfiguration.java:88`, `:160`                                           | Il flusso standard di Spring, che usa la sessione, non va bene così com'è                                    |
| Un test vieta all'app `Cookie`, `ResponseCookie`, `@CookieValue`, `HttpSession`                              | `src/test/java/com/basewebapp/SecurityRulesTest.java:100`; `docs/sicurezza.md` §3.3           | Serve un'eccezione stretta e motivata (R5)                                                                   |
| Il token contiene `userId` solo se il principal è `UserWithId`; senza, l'API lo rifiuta                      | `java/web/rest/AuthenticateController.java:99`, `:116`                                        | Il login con Google usa lo stesso emettitore di token                                                        |
| Il token sta in `sessionStorage`, o in `localStorage` con _Ricordami_                                        | `app/core/auth/state-storage.service.ts:24-32`                                                | La pagina deve riceverlo via JSON, mai nell'indirizzo                                                        |
| La pagina richiesta prima del login è in `sessionStorage`                                                    | `app/core/auth/state-storage.service.ts:11`; `account.service.ts:109`                         | Il ritorno alla pagina di partenza resta nel browser: il server non accetta nessun indirizzo di ritorno      |
| Un `401` fa uscire l'utente e lo porta a `/login`                                                            | `app/core/interceptor/auth-expired.interceptor.ts:18`                                         | I nuovi endpoint pubblici non rispondono mai `401`                                                           |
| I limiti di richieste guardano solo i `POST`                                                                 | `java/web/filter/AbstractRateLimitFilter.java:45`                                             | L'avvio è un `POST`                                                                                          |
| Una risposta riuscita **azzera** il contatore dei login falliti                                              | `java/web/filter/LoginRateLimitFilter.java:64`                                                | L'avvio **non** può stare in quel limite: chi prova password lo userebbe per azzerarlo                       |
| `password_hash` obbligatoria, 60 caratteri                                                                   | `java/domain/User.java:49-52`                                                                 | Un utente nato da Google riceve una password casuale, come quelli creati dall'admin (`UserService.java:250`) |
| Login: 50 caratteri, regex, unico. Email facoltativa, 254, unica                                             | `java/domain/User.java:43-45`, `:62-65`; `java/config/Constants.java:9`                       | Il login non può essere sempre l'email                                                                       |
| Utente cancellato con `userRepository.delete` in tre punti                                                   | `java/service/UserService.java:225`, `:382`, `:510`                                           | La cancellazione a cascata sta nel database                                                                  |
| Stato e ruoli letti a ogni richiesta, cache di 60 secondi                                                    | `java/security/access/UserAccessService.java:53`, `:84`                                       | Disattivare un utente chiude anche le sessioni nate da Google                                                |
| `/api/v1/**` chiede un token, i `permitAll` stanno fra le regole di framework                                | `java/config/SecurityConfiguration.java:110-158`; `AbstractApiAuthorizationMatrixIT.java:137` | Regole esplicite, e matrice aggiornata                                                                       |
| I percorsi pubblici ignorano il token allegato                                                               | `java/config/SecurityConfiguration.java:182-193`                                              | Anche quelli nuovi, altrimenti un token scaduto blocca il login                                              |
| In prod `forward-headers-strategy: native`; Caddy è l'unico proxy del target server                          | `application-prod.yml:131`; `src/main/docker/prod/Caddyfile:24`                               | Schema e host pubblici già disponibili (R13)                                                                 |
| In dev il proxy Angular passa solo `/api`, `/management`, `/v3/api-docs`                                     | `proxy.config.mjs:8`                                                                          | Il percorso di ritorno sta sotto `/api`                                                                      |
| `allow-credentials: true` con origini scelte dal deploy                                                      | `application-prod.yml:161`                                                                    | Contano `SameSite` e l'assenza di dati nelle risposte ad altri siti                                          |
| In prod nessun server SMTP                                                                                   | `docs/deploy.md` §1.7                                                                         | Chi non conosce la propria password non può chiederne una nuova finché non c'è la posta                      |
| Nei log di debug si mascherano i valori il cui nome contiene `password`, `key`, `token`, `secret`, `content` | `java/aop/logging/LoggingAspect.java:34`                                                      | `state`, `nonce`, `verifier`, `ticket`, `subject` non sono coperti                                           |

## Requisiti

**Attivazione**

- **R1** Google è attivo solo con `GOOGLE_LOGIN_CLIENT_ID` **e** `GOOGLE_LOGIN_CLIENT_SECRET`. Un valore vuoto o di soli spazi vale
  come assente, perché il compose passa le variabili vuote. Con una sola delle due l'app **non parte** e l'errore nomina quella che manca,
  senza scrivere valori.
- **R2** `GET /api/v1/external-login/providers`, pubblico, elenca i provider attivi (`[{"id":"google"}]`, `[]` se spento). Il
  frontend mostra pulsanti e sezione solo in base a questo elenco; se la chiamata fallisce resta il login con password, senza avvisi.
- **R3** Chi può entrare: `EXTERNAL_LOGIN_SIGN_UP=true` (default, anche nuovi utenti) o `false` (solo utenti esistenti). D1. Una variabile
  vuota vale il default. Senza le credenziali di R1 non ha effetto.

**Andata e ritorno**

- **R4** `POST /api/v1/external-login/google/start` crea un **tentativo** nel database e risponde con l'indirizzo di Google, a cui la
  pagina va. Il tentativo contiene `state`, `nonce`, verificatore PKCE, scopo (accesso o collegamento), _Ricordami_, lingua e scadenza a
  10 minuti. All'avvio si cancellano anche i tentativi scaduti.
- **R5** Il tentativo è legato al browser da un cookie con un valore casuale di 256 bit; nel database ce n'è solo l'impronta
  SHA-256. Cookie `HttpOnly`, `SameSite=Lax`, `Path=/`, 10 minuti, `Secure` e prefisso `__Host-` su HTTPS. Senza quel cookie il
  ritorno è rifiutato. Una sola classe può usare i cookie: `SecurityRulesTest` la esclude per nome e continua a vietarli al resto.
- **R6** Il ritorno, `GET /api/v1/external-login/google/callback`, è gestito da una **catena di sicurezza separata**, limitata a quel
  percorso e presente solo con almeno un provider attivo. Porta sempre a `/login/external`, senza parametri. Un ritorno senza un
  tentativo valido non chiama Google.
- **R7** Si accetta il token d'identità solo se sono validi firma (RS256), `iss`, `aud`/`azp`, scadenza e `nonce`. Con `state` diverso
  il tentativo in corso resta valido. Provider del percorso e del tentativo devono coincidere. Chiamate a Google con tempi massimi:
  2 secondi per la connessione, 5 per la risposta, nessuna transazione aperta nel frattempo.
- **R8** `POST /api/v1/external-login/complete` consuma il tentativo, una volta sola, e cancella il cookie. Per un accesso restituisce lo
  stesso JWT del login con password, con la stessa durata: 24 ore, o 30 giorni con _Ricordami_. Dopo il ritorno da Google il
  tentativo dura altri 2 minuti. Token di Google mai conservati.
- **R8b** Un **collegamento** non si conclude al ritorno né con il solo cookie. Il ritorno conserva nel tentativo l'identità verificata;
  `complete` risponde `LINK_PENDING` senza consumarlo; il collegamento si scrive solo con `POST /api/v1/external-identities/link/complete`,
  autenticato, se l'utente del JWT è quello che lo ha avviato scrivendo la password. Con un altro utente il tentativo si annulla e la
  risposta è quella di un tentativo scaduto. Chiude il caso del computer condiviso trovato in revisione (2027-01-01).

**Identità e utenti**

- **R9** Nuova tabella `user_external_identity`. L'utente si trova **solo** con la coppia provider e `sub`, mai con l'email. Un'identità
  appartiene a un solo utente; un utente ha al massimo un'identità per provider. Cancellando l'utente spariscono identità e tentativi.
- **R10** Stato e ruoli si leggono dal database quando si emette il token. Utente disattivato, amministratore (D3) o identità non
  collegata danno la **stessa** risposta; la causa va solo in log e metriche.
- **R11** Con `EXTERNAL_LOGIN_SIGN_UP=true` un'identità sconosciuta crea un utente attivo con `ROLE_USER`, solo se `email_verified` è
  vero e nessuno ha già quell'email (confronto senza maiuscole). Una registrazione **mai confermata** con la stessa email viene sostituita,
  come fa oggi `registerUser`. Login generato: parte locale dell'email ridotta ai caratteri ammessi, al massimo 40, più `-` e 6
  caratteri casuali. Nome e cognome tagliati a 50, facoltativi; password casuale; immagine non salvata.

**Collegamento dal profilo**

- **R12** In _Impostazioni_ un utente può collegare e scollegare Google. Entrambe le azioni chiedono la password attuale e contano nel
  limite di registrazione e cambio password. Un amministratore legge che può usare solo la password (D3), ma può scollegare
  un'identità collegata prima di diventarlo.

**Contorno**

- **R13** L'indirizzo di ritorno si ricava dalla richiesta, come vista dietro il proxy: HTTPS e dominio pubblico su Caddy e Cloud Run,
  `http://localhost:4200` in sviluppo con Angular.
- **R14** Avvio con un limite proprio: 30 richieste ogni 10 minuti per indirizzo, configurabile. Non tocca i contatori di login e
  registrazione.
- **R15** Log di audit per identità collegata, scollegata e utente creato; contatore dei login esterni per provider ed esito. Mai nei log
  `sub`, email di Google, codice, `state`, `nonce`, verificatore, cookie o token, a nessun livello del codice dell'app.
- **R16** Pulsante conforme alle linee guida di Google, con il logo servito dall'app. Testi in tutte le lingue, uso da tastiera e con
  lettore di schermo.
- **R17** Un consumer che si aggiorna senza impostare nulla non vede cambiamenti, a parte due tabelle vuote e i nuovi endpoint, che
  rispondono come spenti.

## Fuori ambito

- Apple (B13b), altri provider, domini aziendali ammessi (Google Workspace).
- App native: il flusso è per il browser sullo stesso dominio dell'API.
- Uso delle API di Google a nome dell'utente; aggiornamento di nome o email da Google dopo la creazione.
- Email di avviso quando si collega un account: in prod non c'è SMTP. Resta il log di audit.
- Inviti e gestione delle identità altrui da parte di un amministratore o di chi ha `users.manage`.
- Chiusura delle sessioni già aperte quando si scollega Google: il token resta valido fino a scadenza, come oggi dopo un cambio
  password (`docs/sicurezza.md` §6).

## Criteri di accettazione

**Attivazione**

- **AC1** — Dato nessuna variabile impostata, o variabili vuote, quando l'app parte, allora l'elenco dei provider è `[]`, l'avvio risponde
  `404`, il percorso di ritorno `401`, e nelle pagine di accesso e _Impostazioni_ non c'è traccia di Google. I test esistenti passano senza
  modifiche alle attese, salvo matrice degli accessi e regola sui cookie.
- **AC2** — Dato solo una delle due credenziali, quando l'app parte, allora si ferma e l'errore nomina la variabile mancante e non contiene il
  valore dell'altra.
- **AC3** — Dato le due credenziali, quando si chiede l'elenco, allora contiene `google` e la risposta non contiene client id né segreto.

**Flusso**

- **AC4** — Dato Google attivo, quando si chiama l'avvio, allora la risposta ha l'indirizzo di Google con `response_type=code`, `state`, `nonce`,
  `code_challenge_method=S256`, `prompt=select_account` e un `redirect_uri` senza parametri; il cookie ha gli attributi di R5 e il
  suo valore non è nel database.
- **AC5** — Dato un utente attivo con Google collegato, quando completa il flusso, allora riceve un JWT con cui `GET /api/account` restituisce il
  suo utente; durata di 24 ore, o 30 giorni con _Ricordami_. Né l'indirizzo di ritorno né il cookie contengono il JWT.
- **AC6** — Dato un ritorno senza cookie, con il cookie di un altro tentativo, con `state` diverso o scaduto, allora nessun accesso, nessuna
  chiamata a Google, e la pagina finale mostra "scaduto o non valido". Un tentativo valido in corso nello stesso browser resta utilizzabile
  dopo un ritorno con `state` sbagliato.
- **AC7** — Dato un token d'identità con firma, `iss`, `aud`, `azp`, scadenza o `nonce` sbagliati, o senza `nonce`, allora nessun accesso in
  ognuno dei casi.
- **AC8** — Dato un tentativo già completato, quando si ripete `complete`, allora `400`. Con due richieste contemporanee una sola riceve il
  token. Ricaricare l'indirizzo di ritorno non annulla un accesso riuscito e non ancora completato.
- **AC9** — Dato un avvio sull'istanza 1, quando ritorno e completamento arrivano all'istanza 2 con lo stesso database, allora l'accesso
  riesce.
- **AC10** — Dato `next`, `redirect`, `returnUrl` o `action` aggiunti ad avvio o ritorno, allora la destinazione resta `/login/external`. Dopo
  l'accesso si torna alla pagina richiesta prima del login, solo interna.
- **AC11** — Dato che la persona annulla su Google, allora legge "accesso annullato" e può riprovare o usare la password. Se Google non
  risponde entro i tempi massimi, legge un errore generico e l'app resta utilizzabile.

**Utenti**

- **AC12** — Dato `EXTERNAL_LOGIN_SIGN_UP=false`, quando entra un'identità non collegata, anche con la stessa email di un utente, allora `403`
  `error.externalLoginNotAllowed`, nessun utente creato e nessun collegamento.
- **AC13** — Dato un utente collegato ma disattivato, o amministratore (qualsiasi ruolo in radice), allora la stessa risposta di AC12. Un utente
  disattivato o promosso **fra** ritorno e completamento è rifiutato. Un rifiuto deciso al ritorno resta tale: chi viene declassato in
  quel momento riprova.
- **AC14** — Dato il default (`EXTERNAL_LOGIN_SIGN_UP` assente, vuota o `true`) e un'identità nuova con email verificata e libera, allora nasce un utente attivo con solo
  `ROLE_USER` e login valido per la regex e i 50 caratteri, anche con email lunga, con accenti o con un nome già usato. Al secondo accesso si
  ritrova lo stesso utente, anche se l'email su Google è cambiata.
- **AC15** — Dato la stessa impostazione, con email assente, non verificata o già di un utente (anche disattivato), allora la risposta di AC12 e
  nessuna modifica. Una registrazione mai confermata con quell'email viene invece sostituita.
- **AC16** — Dato due primi accessi contemporanei con la stessa identità, allora un solo utente e nessun errore `500`.
- **AC17** — Dato un utente con identità collegata, quando viene cancellato (da un admin, o dalla pulizia notturna), allora l'operazione riesce e non
  restano righe sue. Il `409` dell'ultimo amministratore è invariato.

**Profilo**

- **AC18** — Dato un utente con la password giusta, quando collega Google e completa il flusso, allora _Impostazioni_ mostra "Collegato" con la
  data, e può uscire e rientrare con Google. Con la password sbagliata, `400` e nessun tentativo creato.
- **AC18b** — Dato un collegamento avviato dall'utente A, quando sullo stesso browser lo prosegue l'utente B, o nessuno è entrato, allora
  l'identità scelta non viene collegata ad A, né al ritorno né con `complete`, e il tentativo di A non è più utilizzabile da B.
- **AC19** — Dato un account Google già collegato a un altro utente, allora il collegamento dà `409` `error.externalIdentityInUse` e nulla cambia.
  Chi ha già un'identità Google riceve `409` prima di andare su Google.
- **AC20** — Dato un utente collegato, quando scollega con la password giusta, allora Google non lo fa più entrare e la password sì; con la
  password sbagliata, `400` e il collegamento resta. Chi è nato da Google e non ha mai impostato una password non può quindi scollegarsi, e
  legge come impostarne una.
- **AC21** — Dato un amministratore, quando apre _Impostazioni_, allora non vede _Collega_ ma la spiegazione; chiamando l'API riceve `403`
  `error.externalIdentityAdministrator`. Nemmeno un utente promosso durante il collegamento viene collegato.

**Sicurezza e contorno**

- **AC22** — Dato 30 avvii in 10 minuti dallo stesso indirizzo, allora il trentunesimo riceve `429` con `Retry-After`. Quattro login
  sbagliati, un avvio riuscito e altri due login sbagliati danno comunque `429` sul login.
- **AC23** — Dato ogni esito, riuscito o no, con i log dell'app a `DEBUG`, allora nei log non compare nessuno dei valori vietati da R15, e il
  contatore `security.authentication.external-logins` cresce con il provider e l'esito giusti.
- **AC24** — Dato `X-Forwarded-Proto: https` da un proxy fidato, allora `redirect_uri` è `https://<dominio>/api/v1/external-login/google/callback` e il
  cookie è `Secure`; da un indirizzo non fidato l'header è ignorato. Con il proxy Angular, `http://localhost:4200/...`.
- **AC25** — Dato il compose di produzione, allora lo smoke test passa, la CSP è identica a prima e le pagine non caricano risorse da
  domini di Google.
- **AC26** — Dato le pagine di accesso, di ritorno e _Impostazioni_, allora pulsanti raggiungibili da tastiera con nome accessibile, esito
  annunciato ai lettori di schermo, controllo i18n `--rigoroso` verde.
- **AC27** — Dato un consumer creato con `create-app` e uno aggiornato con `update-from-base`, allora compilano, i test passano e la funzione
  è spenta.

## Soluzione tecnica

### Endpoint

| Metodo e percorso (`/api/v1`)                 | Accesso                      | Corpo → risposta                                                                              |
| --------------------------------------------- | ---------------------------- | --------------------------------------------------------------------------------------------- |
| `GET /external-login/providers`               | pubblico                     | → `[{"id"}]`                                                                                  |
| `POST /external-login/{provider}/start`       | pubblico                     | `{rememberMe, langKey}` → `{authorizationUrl}` e cookie                                       |
| `GET /external-login/{provider}/callback`     | pubblico, catena separata    | → `302 /login/external`                                                                       |
| `POST /external-login/complete`               | pubblico, con il cookie      | → `{outcome: "SIGNED_IN", id_token, rememberMe}` oppure `{outcome: "LINK_PENDING", provider}` |
| `GET /external-identities`                    | autenticato                  | → `{linkAllowed, identities: [{provider, linkedAt}]}`                                         |
| `POST /external-identities/{provider}/link`   | autenticato, utente corrente | `{password}` → `{authorizationUrl}` e cookie                                                  |
| `POST /external-identities/link/complete`     | autenticato, con il cookie   | → `{provider, linkedAt}`                                                                      |
| `POST /external-identities/{provider}/unlink` | autenticato, utente corrente | `{password}` → `204`                                                                          |

Le regole stanno fra quelle di framework di `SecurityConfiguration`, prima dei customizer dei consumer. I tre endpoint pubblici
dell'applicazione ignorano il token allegato. `unlink` è un `POST` perché porta la password nel corpo.

Errori RFC 7807, tutti con type `.../problem/external-login`, tranne password sbagliata (quello già esistente) e `429`:

| Stato | `message`                             | Quando                                                                              |
| ----- | ------------------------------------- | ----------------------------------------------------------------------------------- |
| 404   | `error.http.404`                      | provider sconosciuto o spento                                                       |
| 400   | `error.externalLoginExpired`          | cookie assente, tentativo sconosciuto, scaduto o già usato                          |
| 400   | `error.externalLoginCancelled`        | annullato su Google                                                                 |
| 400   | `error.externalLoginFailed`           | Google non risponde o risposta non valida                                           |
| 403   | `error.externalLoginNotAllowed`       | identità non collegata, utente disattivato o amministratore, email non utilizzabile |
| 409   | `error.externalIdentityInUse`         | identità già di un altro utente                                                     |
| 409   | `error.externalIdentityAlreadyLinked` | l'utente ha già un'identità di quel provider                                        |
| 403   | `error.externalIdentityAdministrator` | un amministratore prova a collegare                                                 |

### S1 — Dove stanno `state`, `nonce` e PKCE

**Scelta: riga nel database, cookie con il solo identificatore casuale.** Funziona con più istanze, dopo uno scale-to-zero e durante un
rilascio; è davvero monouso; lo stesso meccanismo serve a consegnare il JWT (S2); non aggiunge chiavi da gestire.

| Alternativa                                                                                                               | Perché no                                                                                                                                |
| ------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------- |
| Sessione HTTP (il default di Spring: l'unica implementazione fornita è `HttpSessionOAuth2AuthorizationRequestRepository`) | Memoria per istanza, e contro la regola "niente sessione"                                                                                |
| Cookie cifrato con tutti i dati                                                                                           | Nessuna scrittura per un anonimo, ma serve cifratura con una chiave propria, non è monouso e per il JWT servirebbe un secondo meccanismo |
| `state` firmato, senza cookie                                                                                             | Non lega il flusso al browser: un aggressore può far entrare la vittima nel **proprio** account (_login CSRF_)                           |

Costo accettato: una scrittura per ogni avvio anonimo, contenuta da limite (R14), scadenza e pulizia all'avvio successivo. La pulizia non
usa un job notturno, che con lo scale-to-zero può non partire.

Il cookie non autentica le richieste all'API e non riapre il problema del CSRF: serve solo a `callback` e `complete`, è `SameSite=Lax` e quindi
non parte con un `POST` da un altro sito, `complete` accetta solo JSON e la risposta non è leggibile da altre origini. `docs/sicurezza.md` §3.3
va aggiornato con questa eccezione.

### S2 — Consegna del JWT

**Scelta: il ritorno non porta nulla nell'indirizzo; la pagina chiama `complete` e il cookie fa da codice monouso.** Rispetto a un codice
nell'indirizzo scambiato via `POST`, non c'è niente da copiare dalla cronologia, dai log o dall'header `Referer`, e il codice vale solo in quel
browser. Anche gli errori viaggiano così: un link costruito da altri non può far comparire messaggi falsi.

Scartati: JWT nell'indirizzo o nel frammento (cronologia, log); JWT in un cookie leggibile dalla pagina; `postMessage` da una finestra popup
(bloccata spesso sui telefoni, e più superficie d'attacco).

### S3 — Catena di sicurezza separata, flusso di Spring

`oauth2Login` di Spring Security in una seconda `SecurityFilterChain` con `@Order` precedente e `securityMatcher` sul solo ritorno. La catena
attuale resta identica quando la funzione è spenta. Scartati: `oauth2Login` nella catena principale, che tocca entry point e filtri di tutta l'app;
un client OIDC scritto a mano, che rifarebbe controlli delicati.

Dipendenza: `spring-boot-starter-oauth2-client`, versione del parent (4.2.1). Porta Spring Security 7.2.1.

Dettagli verificati sui sorgenti di Spring Security 7.2.1, facili da sbagliare:

1. **`nonce`**: se il tentativo riletto non ha l'attributo `nonce`, `OidcAuthorizationCodeAuthenticationProvider` **salta il controllo senza errore**.
   Il repository dei tentativi deve rimettere `nonce`, `code_verifier` e `registration_id` e rifiutare una riga incompleta.
2. **PKCE** è attivo di default per il flusso con codice; resta il verificatore da conservare.
3. **Token di accesso**: il deposito predefinito è una mappa in memoria senza scadenza. Serve un `OAuth2AuthorizedClientRepository` che non salva nulla.
4. **Provider nel percorso**: il filtro usa il provider salvato nel tentativo, non quello dell'indirizzo. Il confronto lo fa il nostro repository.
5. **Messaggi d'errore**: quello di un token non valido contiene i valori dei claim. Nei log va solo il codice dell'errore.
6. **Tempi massimi**: `OidcIdTokenDecoderFactory` non permette di impostarli. Serve una `JwtDecoderFactory` propria con RS256 e gli stessi
   controlli (`OidcIdTokenValidator` e scadenza), e un client HTTP con tempi massimi per il codice.
7. **Endpoint di Google fissi nel codice**: la lettura automatica all'avvio fermerebbe l'app con Google irraggiungibile. `CommonOAuth2Provider.GOOGLE`
   usa per il token un indirizzo diverso da quello pubblicato oggi da Google (`https://oauth2.googleapis.com/token`): si usano i valori
   del documento di Google, letto il 2027-01-01. Endpoint non configurabili dal deploy.
8. **Proprietà**: non si usa `spring.security.oauth2.client.registration.*`, che con un client id vuoto non permette di restare spenti. Proprietà
   proprie in `ApplicationProperties`, sotto `application.security.external-login`.

L'avvio non usa il filtro di Spring (`GET`): un controller chiama `DefaultOAuth2AuthorizationRequestResolver` e salva il tentativo.

Dati richiesti a Google: `openid email profile` con il default; solo `openid` con `EXTERNAL_LOGIN_SIGN_UP=false`, perché basta il `sub`. Non si
chiama l'endpoint _userinfo_: bastano i dati del token d'identità.

### S4 — Modello dati

Un changelog nuovo, `<timestamp>_updated_entity_UserExternalIdentity_login_esterno.xml`, prima della needle incrementale (`docs/guida-entita-jdl.md`
§3.3). Entità scritte a mano, come `AppRole`: non vanno nel JDL, non hanno CRUD.

| Tabella                  | Colonne                                                                                                                                                                                            | Vincoli                                                                                                           |
| ------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------- |
| `user_external_identity` | `id`, `user_id`, `provider` (20), `subject` (255), `created_date`                                                                                                                                  | unico (`provider`, `subject`); unico (`user_id`, `provider`); chiave esterna a `jhi_user` con `ON DELETE CASCADE` |
| `external_login_attempt` | `id`, `ticket_hash` (64), `provider` (20), `purpose`, `user_id` facoltativo, `remember_me`, `lang_key`, `state`, `nonce`, `code_verifier`, `subject` (255), `redirect_uri`, `status`, `expires_at` | unico (`ticket_hash`); indice su `expires_at`; chiave esterna con `ON DELETE CASCADE`                             |

Nessuna cache: due letture per accesso, e una cache allungherebbe la vita di un'identità scollegata. Nessuna modifica a `jhi_user`. L'email di
Google non si conserva nell'identità, per minimizzare i dati: il profilo mostra la data.

Vita di un tentativo: `STARTED` → (ritorno, preso una sola volta cercando impronta del cookie **e** `state`; `state`, `nonce` e verificatore
cancellati) → `SIGNED_IN` con id utente, `LINK_PENDING`, `CANCELLED`, `FAILED` o `NOT_ALLOWED` → riga cancellata da `complete`, o da
`link/complete` per `LINK_PENDING`. Ogni passaggio prende il lock della riga. `complete` su un tentativo ancora `STARTED` risponde "scaduto" ma
non cancella né riga né cookie (AC6); su `LINK_PENDING` non cancella nulla.

`subject` è pieno solo in `LINK_PENDING`: è l'identità verificata in attesa della conferma (R8b). Sparisce con la riga, alla conferma o alla pulizia
dopo i 2 minuti; non va mai nei log. Stato, ruoli e identità già collegate si controllano solo alla conferma, quindi gli esiti di un
collegamento (in uso, già collegata, amministratore) non hanno uno stato nel tentativo.

Errori del database: `logServerErrorDetail=false` nel driver PostgreSQL, per tutta l'app. Senza, l'errore di un vincolo unico contiene l'email e
Hibernate lo scrive nei log.

### S5 — Utenti senza password conosciuta

Esistono con il default, non con `EXTERNAL_LOGIN_SIGN_UP=false`. Non serve una colonna "ha la password": chiedere la password per scollegare impedisce da solo di restare
senza modo di entrare, perché chi la conosce può ancora usarla.

- **Impostare una password**: con _Password dimenticata_, che usa l'email verificata da Google. Richiede un server SMTP.
- **Cambiare password**: chiede quella attuale, quindi prima serve il punto precedente. La pagina non cambia.
- **Cambiare email**: resta possibile come oggi; l'identità non dipende dall'email.

Scartato: confermare con Google al posto della password. Su un computer lasciato aperto la conferma può riuscire senza che la persona sia
presente.

### S6 — Interazioni con il resto

| Area                        | Comportamento                                                                                                                                                                                                              |
| --------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Ultimo amministratore (B9a) | Regole invariate: nessuna nuova strada toglie amministratori. Chi è nato da Google e viene promosso non può più entrare con Google: deve avere **prima** una password. Lo scrivono `guida-permessi-ruoli.md` e `deploy.md` |
| Gestione delegata (B9c)     | Gli utenti nati da Google hanno `ROLE_USER`, quindi li gestisce solo un amministratore. Chi ha `users.manage` e non è amministratore può usare Google                                                                      |
| Utenti predefiniti (B10)    | Invariati: `admin` è amministratore, `user` è disattivato in prod                                                                                                                                                          |
| Registrazione               | Invariata, anche con Google attivo                                                                                                                                                                                         |
| Audit                       | Righe nuove in `AccessAudit`: `External identity linked`, `External identity unlinked`, `User created by external login`, con login e provider, dopo il commit                                                             |
| Emissione del token         | Emissione estratta da `AuthenticateController` in un componente usato da entrambi i login; risposta e contenuto invariati                                                                                                  |

### S7 — Frontend

- **Accesso**: pulsante sotto il form, con separatore "oppure". Usa la casella _Ricordami_ del form.
- **Ritorno**: nuova rotta `login/external`, dichiarata prima di `login`. Chiama `complete`, salva il token, legge l'account e va alla pagina richiesta
  prima o alla home; dopo un collegamento torna a _Impostazioni_. In caso di errore mostra il messaggio e un link al login. Gli errori si mostrano nella
  pagina, senza l'avviso globale (`SKIP_ERROR_ALERT`).
- **Impostazioni**: sezione _Accesso con Google_ con stato, _Collega_ o _Scollega_, campo password.
- **Logo**: `content/images/google-g.png`, la "G" ritagliata senza ritocchi dal PNG ufficiale 4x (_signin-assets.zip_); l'SVG usa
  `foreignObject`, che come immagine non è affidabile in tutti i browser. Si mostra a 20×20. `img-src 'self'` basta.
- **Pulsante** (regole di Google lette il 2027-01-01, ultimo aggiornamento 2026-07-07): tema chiaro, fondo `#FFFFFF`, bordo interno 1px
  `#747775`, testo `#1F1F1F` 14/20 peso 500, altezza 40, spazi 12 – logo – 10 – testo – 12, logo a colori su fondo bianco, visibilità pari
  almeno agli altri accessi. Il testo si può tradurre. Carattere: `'Google Sans', Roboto, Arial, sans-serif`; Google Sans non si distribuisce
  con l'app, quindi di solito si vede il ripiego.
- **Service worker**: oggi spento (`app.config.ts:56`). Un consumer che lo accende deve escludere `/api/**` dalle navigazioni, altrimenti il ritorno
  da Google riceve `index.html`. Si documenta.

### S8 — Test senza Google

**Scelta: provider OIDC finto dentro i test**, con il server HTTP del JDK e chiavi RSA generate al momento. Nessuna dipendenza né immagine in più,
e si producono facilmente token sbagliati (firma, `aud`, `nonce`, scadenza), risposte lente ed errori. Scartati: Keycloak o un server OIDC finto in
Testcontainers, più lenti, con un'immagine da tenere aggiornata e poco adatti a emettere token volutamente sbagliati.

I test sostituiscono la definizione del provider con un bean di test: in produzione gli endpoint non si possono cambiare. Il finto non
prova che Google accetti davvero la configurazione: serve la prova manuale U4.

### Configurazione

| Variabile                                                                    | Default     | Segreto | Significato                                             |
| ---------------------------------------------------------------------------- | ----------- | ------- | ------------------------------------------------------- |
| `GOOGLE_LOGIN_CLIENT_ID`                                                     | vuota       | No      | Identificatore dell'app su Google                       |
| `GOOGLE_LOGIN_CLIENT_SECRET`                                                 | vuota       | **Sì**  | Segreto dell'app. Su Cloud Run va in Secret Manager     |
| `EXTERNAL_LOGIN_SIGN_UP`                                                     | `true`      | No      | `false`: entra solo chi ha già un utente collegato (D1) |
| `EXTERNAL_LOGIN_RATE_LIMIT_MAX_REQUESTS`, `EXTERNAL_LOGIN_RATE_LIMIT_WINDOW` | `30`, `10m` | No      | Limite degli avvii                                      |

Il compose passa le prime tre all'app; `EXTERNAL_LOGIN_SIGN_UP` con il default esplicito `true`.

## Impatti

| Area           | Impatto                                                                                                                                                                                                                                                              | Riferimento                              |
| -------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------- |
| API            | Sette endpoint nuovi, otto righe di errore nuove                                                                                                                                                                                                                     | `docs/convenzioni-api.md` §1.1, §2       |
| Modello dati   | Due tabelle nuove, un changelog nuovo, nessuna modifica a `jhi_user` né al JDL                                                                                                                                                                                       | `docs/guida-entita-jdl.md` §3.3          |
| Sicurezza      | Seconda catena, eccezione sui cookie, limite nuovo, audit, metriche, dipendenza nuova sotto scansione                                                                                                                                                                | `docs/sicurezza.md` §3.3, §4.1, §4.2, §8 |
| Dati personali | Nuovo dato conservato: il `sub`. Il consumer che accende la funzione cita Google nella propria informativa                                                                                                                                                           | `docs/sicurezza.md` §7                   |
| CORS           | Nessuna modifica. Il flusso richiede frontend e API sulla stessa origine                                                                                                                                                                                             | `docs/convenzioni-api.md` §4             |
| Frontend       | Accesso, pagina di ritorno, _Impostazioni_                                                                                                                                                                                                                           | S7                                       |
| Starter AI/ML  | Nessuno                                                                                                                                                                                                                                                              | —                                        |
| Consumer       | Spenta di default. Conflitti possibili in `update-from-base`: `SecurityConfiguration`, `login.html`, `settings.html`, `application-prod.yml`, `compose.yml`, `master.xml`. Chi ha un proprio elenco `account-rate-limit.paths` aggiunge collegamento e scollegamento | `docs/create-app.md` §5.1                |

Documenti da aggiornare: `sicurezza.md` (§3.3, §4.1, nuova §4.5, elenco dei file toccati a mano), `convenzioni-api.md` §2, `deploy.md` (§1.2, §1.7, §2.4, §3.5 e una
procedura per Google), `guida-permessi-ruoli.md`, `create-app.md` (§4, §5.1), `sviluppo-autonomo.md` (roadmap e registro), `piattaforma-base.md` §4, `indice.md` della skill `leggi-docs`.

## Passi manuali dell'utente (Google Cloud Console)

La procedura aggiornata, con i nomi dei menu, è in `docs/deploy.md` §1.9. In sintesi:

1. Creare un progetto, uno per app, e configurare la schermata di consenso: nome dell'app, email di assistenza, dominio, tipo _esterno_.
2. Creare una credenziale _OAuth client ID_ di tipo _Web application_.
3. Negli indirizzi di ritorno autorizzati inserire, identici carattere per carattere:
   - `https://<dominio>/api/v1/external-login/google/callback`
   - per lo sviluppo, meglio in una credenziale separata: `http://localhost:4200/api/v1/external-login/google/callback` e lo stesso con `8080`.
4. Mettere client id e segreto in `.env` o in Secret Manager. Mai in git né in chat.
5. In modalità di prova entrano solo gli utenti elencati a mano: pubblicare l'app prima di aprirla a tutti.

## B13b — Apple, solo delineata

Vincoli letti nella documentazione di Apple il 2027-01-01:

| Vincolo                                                                                                                                                      | Cosa chiede alla struttura di B13a                                                                                                                                     |
| ------------------------------------------------------------------------------------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Chiedendo nome o email, `response_mode` deve essere `form_post`: Apple risponde con un `POST` da un altro sito, a cui un cookie `SameSite=Lax` non si allega | Provider con modo di risposta proprio; il ritorno potrà accettare un `POST` e trasformarlo in un `GET` sullo stesso sito, senza passare a `SameSite=None` (da provare) |
| Senza chiedere nome né email è ammesso `query`                                                                                                               | Con "solo utenti esistenti" basta il `sub`: Apple potrebbe usare lo stesso flusso di Google                                                                            |
| Il segreto è un JWT firmato ES256 che dura al massimo 6 mesi                                                                                                 | Segreto fornito da un componente, non da un valore fisso: l'app lo genererà dalla chiave privata                                                                       |
| Il nome arriva solo alla prima autorizzazione, fuori dal token d'identità, e non è firmato                                                                   | Nome facoltativo, da trattare come testo scritto dall'utente                                                                                                           |
| L'email può essere di inoltro, uguale per tutte le app dello stesso team; per scriverle va registrato il dominio mittente                                    | Mai riconoscere l'utente dall'email (già R9)                                                                                                                           |
| Ritorno solo HTTPS, niente `localhost` né indirizzi IP                                                                                                       | Prove su un dominio vero; test automatici con il provider finto                                                                                                        |

B13a quindi non scrive "google" in tabelle, percorsi o pagine, se non come identificatore del provider. Da verificare in B13b: supporto di PKCE, validità
del `sub` fra app dello stesso team, costo dell'account sviluppatore, regole del pulsante.

## Testi e chiavi i18n

Lingue: `en` (nativa) e `it`. File nuovo `external-login.json`, tranne `error.*` in `error.json`. `{{ provider }}` è il nome proprio ("Google").

| Chiave                                 | en                                                                                                                                | it                                                                                                                                         | Dove                                         |
| -------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------ | -------------------------------------------- |
| `externalLogin.or`                     | or                                                                                                                                | oppure                                                                                                                                     | accesso                                      |
| `externalLogin.button.google`          | Sign in with Google                                                                                                               | Accedi con Google                                                                                                                          | accesso                                      |
| `externalLogin.startFailed`            | <strong>{{ provider }} sign-in is not available right now.</strong> Please try again or use your password.                        | <strong>L'accesso con {{ provider }} non è al momento disponibile.</strong> Si prega di riprovare o di usare la password.                  | accesso, impostazioni                        |
| `externalLogin.return.title`           | Operation in progress                                                                                                             | Operazione in corso                                                                                                                        | titolo della pagina di ritorno               |
| `externalLogin.return.pageTitle`       | External account                                                                                                                  | Account esterno                                                                                                                            | titolo della scheda                          |
| `externalLogin.return.wait`            | Completing the operation, please wait…                                                                                            | Completamento dell'operazione, si prega di attendere…                                                                                      | ritorno                                      |
| `externalLogin.return.errorTitle`      | Operation not completed                                                                                                           | Operazione non completata                                                                                                                  | ritorno                                      |
| `externalLogin.return.backToLogin`     | Back to sign in                                                                                                                   | Torna all'accesso                                                                                                                          | ritorno                                      |
| `externalLogin.return.backToSettings`  | Back to settings                                                                                                                  | Torna alle impostazioni                                                                                                                    | ritorno                                      |
| `externalLogin.settings.title`         | Sign in with {{ provider }}                                                                                                       | Accesso con {{ provider }}                                                                                                                 | impostazioni                                 |
| `externalLogin.settings.notLinked`     | Link your {{ provider }} account to sign in without typing your password.                                                         | Collegando il tuo account {{ provider }} si può accedere senza scrivere la password.                                                       | impostazioni                                 |
| `externalLogin.settings.linkedSince`   | Linked since {{ date }}.                                                                                                          | Collegato dal {{ date }}.                                                                                                                  | impostazioni                                 |
| `externalLogin.settings.administrator` | Administrators can sign in only with their password.                                                                              | Gli amministratori possono accedere solo con la password.                                                                                  | impostazioni                                 |
| `externalLogin.settings.passwordHint`  | Your current password is required.                                                                                                | Serve la tua password attuale.                                                                                                             | impostazioni                                 |
| `externalLogin.settings.setPassword`   | Never set a password? Receive a link by email                                                                                     | Mai impostata una password? Ricevi un link via email                                                                                       | impostazioni, verso `/account/reset/request` |
| `externalLogin.settings.link`          | Link {{ provider }}                                                                                                               | Collega {{ provider }}                                                                                                                     | impostazioni                                 |
| `externalLogin.settings.unlink`        | Unlink {{ provider }}                                                                                                             | Scollega {{ provider }}                                                                                                                    | impostazioni                                 |
| `externalLogin.settings.linked`        | <strong>{{ provider }} account linked!</strong>                                                                                   | <strong>Account {{ provider }} collegato!</strong>                                                                                         | impostazioni                                 |
| `externalLogin.settings.unlinked`      | <strong>{{ provider }} account unlinked!</strong>                                                                                 | <strong>Account {{ provider }} scollegato!</strong>                                                                                        | impostazioni                                 |
| `externalLogin.settings.wrongPassword` | The password is not correct.                                                                                                      | La password non è corretta.                                                                                                                | impostazioni                                 |
| `error.externalLoginExpired`           | The request has expired or is not valid. Please try again.                                                                        | La richiesta è scaduta o non è valida. Si prega di riprovare.                                                                              | ritorno                                      |
| `error.externalLoginCancelled`         | The operation was cancelled.                                                                                                      | L'operazione è stata annullata.                                                                                                            | ritorno                                      |
| `error.externalLoginFailed`            | The operation did not succeed. Please try again later or use your password.                                                       | L'operazione non è riuscita. Si prega di riprovare più tardi o di usare la password.                                                       | ritorno                                      |
| `error.externalLoginNotAllowed`        | This account can't be used to sign in. If you already have a user, sign in with your password and link the account from Settings. | Questo account non può essere usato per accedere. Se hai già un utente, accedere con la password e collegare l'account dalle Impostazioni. | ritorno                                      |
| `error.externalIdentityInUse`          | This account is already linked to another user.                                                                                   | Questo account è già collegato a un altro utente.                                                                                          | ritorno                                      |
| `error.externalIdentityAlreadyLinked`  | Your user already has a linked account of this type.                                                                              | Il tuo utente ha già un account collegato di questo tipo.                                                                                  | impostazioni                                 |
| `error.externalIdentityAdministrator`  | Administrators can sign in only with their password.                                                                              | Gli amministratori possono accedere solo con la password.                                                                                  | impostazioni, ritorno                        |

Chiavi dinamiche: `externalLogin.button.<provider>` (oggi solo `google`) e `error.*` dal corpo dell'errore.

## Rischi e decisioni

- **Dipendenza nuova in un punto delicato**: una falla in `oauth2-client` riguarda tutti i consumer, anche a funzione spenta. È già coperta
  dalle scansioni esistenti.
- **Redirect dietro Cloud Run non misurato** (`docs/sicurezza.md` §4.1, B4a): se l'app non riconosce HTTPS, Google rifiuta l'indirizzo di ritorno.
  L'errore è visibile, non insicuro; si corregge con `SERVER_TOMCAT_REMOTEIP_*`.
- **Due schede insieme**: il secondo avvio sostituisce il cookie del primo, che risponde "scaduto". Accettato.
- **Codice di Google nei log del front end** (Cloud Run registra gli indirizzi): vale una volta e non serve senza segreto e verificatore PKCE. Accettato.
- **Persona che perde l'account Google**: entra con la password. Chi è nato da Google e non ha SMTP disponibile resta fuori: con
  il default serve la posta. In produzione oggi non c'è: `deploy.md` lo scrive fra i passi per accendere la funzione.
- **App interna accesa senza pensarci** (D1 = B): chi imposta le credenziali in un gestionale apre a chiunque. Gli utenti nuovi hanno solo
  `ROLE_USER`; `deploy.md` e `.env.example` chiedono di scegliere `EXTERNAL_LOGIN_SIGN_UP` insieme alle credenziali.
- **Enumerazione**: la risposta unica di R10 non distingue i casi. "Già collegato a un altro utente" lo legge solo chi controlla quell'account Google e
  conosce la password di un utente.
- **Cookie in sviluppo**: su `http://localhost` senza `Secure` né prefisso, perché non tutti i browser accettano lì i cookie `Secure`.

### Da verificare

Verificati il 2027-01-01 su `developers.google.com`: regole del pulsante, `prompt=select_account`, `sub` fino a 255 caratteri ASCII,
`email_verified` presente con `email`, nome non garantito. Non raggiungibile da qui: `docs.spring.io`. I fatti su Spring vengono dai sorgenti pubblicati, gli endpoint da
`accounts.google.com/.well-known/openid-configuration`, quelli su Apple da `developer.apple.com`. Restano da verificare prima dei task indicati:

- regole di Google su app in prova, pubblicazione, domini autorizzati e indirizzi `localhost` (U1–U3);
- comportamento dei cookie su `localhost` in Safari (T12).

## Decisioni dell'utente (2027-01-01)

- [x] **D1 = B — Chi può entrare con Google?** È un'impostazione di ogni app; qui si decide il valore di partenza.
  - **A** — Solo chi ha già un utente. Nessuno sconosciuto entra per sbaglio, e si può aprire a tutti app per app.
  - **B** — Chiunque abbia un account Google, con il ruolo base. Comodo per un'app aperta al pubblico; in un gestionale interno
    chiunque avrebbe un utente. Richiede anche un server di posta.
- [x] **D2 = A — Se l'email di Google è già di un nostro utente, cosa succede?**
  - **A (raccomandata)** — Niente di automatico: la persona entra con la password e collega Google dal profilo, una volta sola.
  - **B** — Collegamento automatico se Google dice che l'email è verificata. Un passaggio in meno, ma chi controlla quella casella prende
    l'utente senza conoscere la password, e le nostre email inserite da un amministratore non sono verificate.
- [x] **D3 = A — Gli amministratori possono entrare con Google?**
  - **A (raccomandata, per iniziare)** — No, solo con la password: se un account Google viene rubato, non apre l'amministrazione.
  - **B** — Sì, dopo averlo collegato. Più comodo, e un account Google con la verifica in due passaggi può essere più protetto della sola password;
    però la sicurezza dell'amministrazione dipende da come ognuno protegge il proprio account Google.
