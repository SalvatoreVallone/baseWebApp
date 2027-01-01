# Sicurezza — postura della piattaforma base

> Deliverable dello step **B2 — Security review & hardening**
> ([`piattaforma-base.md`](piattaforma-base.md) §4.1). Documenta la postura di sicurezza della base
> JHipster, l'esito della review (OWASP Top-10/ASVS), gli hardening applicati in B2 e la checklist
> ricorrente che ogni step successivo deve rispettare (gate in [`sviluppo-autonomo.md`](sviluppo-autonomo.md) §4).
>
> La base è generica: i consumer ereditano questa postura e **aggiungono** i controlli specifici
> del proprio dominio (vedi §7 per chi tratta dati sensibili).

---

## 1. Modello di minaccia (sintesi)

- **Attore**: client web/mobile non fidati su rete pubblica; utenti autenticati con ruoli diversi.
- **Asset**: credenziali, token JWT, dati applicativi (per i consumer che trattano categorie
  particolari di dati — salute, biometria, ... — vale l'art. 9 GDPR).
- **Superficie**: API REST (`/api`, `/api/v1`), endpoint di management, SPA Angular, DB PostgreSQL.
- **Fuori ambito base**: sicurezza fisica dell'host, hardening del DB gestito (demandato al provider),
  sicurezza dei modelli ML integrati dai consumer (a carico di ciascun consumer).

---

## 2. Esito della review per categoria (OWASP Top-10)

| Categoria | Stato base | Note |
|-----------|-----------|------|
| A01 Broken Access Control | ✅ buono | Dallo step B7: CRUD generati e ogni altro `/api/**` non di framework riservati a `ROLE_ADMIN` (default sicuro: un'entità nuova nasce chiusa), `/api/v1/admin/**` solo admin (B12) e il resto di `/api/v1/**` autenticato, `/api/account/**` autenticato, `GET /api/users` admin; aperture solo con un bean `ApiAuthorizationCustomizer` del consumer, valutato dopo le regole di framework (che comprendono `/management/**` e `/v3/api-docs/**`: il consumer non può aprirli); entità del JDL annotate `@EntityAuthority(ROLE_ADMIN)`, quindi anche con `@PreAuthorize` admin sul controller generato; endpoint pubblici solo con matcher esplicito; `@PreAuthorize` per regole fini. Il test della matrice degli accessi (`AbstractApiAuthorizationMatrixIT`) verifica anonimo/utente/admin su ogni endpoint registrato. Dettaglio in [`convenzioni-api.md`](convenzioni-api.md) §7. Dallo step B9 ruoli e stato dell'account si leggono dal database a ogni richiesta, non dal token, e l'ultimo admin attivo non si può togliere (§4.2). Isolamento per-utente: responsabilità del dominio (vedi §7). |
| A02 Cryptographic Failures | ✅/⚠️ | Password con BCrypt; JWT firmato. TLS: demandato al reverse proxy/host (HSTS ora forzato, §4). Cifratura at-rest dati sensibili: a carico del consumer. |
| A03 Injection (SQLi/XSS) | ✅ buono | Solo Spring Data JPA parametrizzato (nessuna query nativa/concatenata). XSS: API JSON + auto-escaping Angular + CSP. Vedi §3. |
| A04 Insecure Design | ✅ | Stateless, separazione ruoli, principio del minimo privilegio sugli endpoint. |
| A05 Security Misconfiguration | ⚠️→✅ | Hardening B2: CSP prod più stretta, HSTS, esposizione actuator minima, prometheus non pubblico (§4). |
| A06 Vulnerable Components | ⚠️ gestito | Scansione dipendenze aggiunta (OWASP dependency-check + `npm audit` + CI, §5). Da eseguire con continuità. |
| A07 Auth Failures | ✅ | JWT, BCrypt e, dallo step B2b, **rate limit sui tentativi di autenticazione** (§4.1). Dallo step B9 un account disattivato o cancellato perde l'accesso subito, anche con un token non scaduto (§4.2). Lockout permanente dell'account: volutamente non implementato (è a sua volta un vettore di DoS sugli utenti). |
| A08 Integrity Failures | ✅ | Dipendenze da repository ufficiali; lockfile npm; `enforce-dependencyConvergence` nel pom. |
| A09 Logging/Monitoring | ✅/⚠️ | Logging strutturato disponibile; audit degli accessi di dominio a carico del consumer (§7). |
| A10 SSRF | ✅ n/a | La base non effettua fetch verso URL forniti dall'utente. Attenzione negli adapter dello starter AI/ML (B3). |

---

## 3. Dettaglio injection / XSS / CSRF (verifica richiesta)

Ultima verifica completa: B12, 2026-12-23, su tutti gli endpoint e sul codice generato da JHipster. Le
regole automatiche sono in `SecurityRulesTest` (ArchUnit) e in `eslint.config.ts`, e valgono anche nei
consumer.

### 3.1 SQL injection — nessun rischio nella base
Tutto l'accesso dati è via **Spring Data JPA**: metodi derivati e `@Query` JPQL con parametri `:param`
(`UserRepository`, `UserAccessRepository`). Nessuna query **nativa**, nessuna concatenazione di stringhe
in SQL/JPQL. Provati `' or 1=1 --` e simili su activate e authorities: 400 e 404.

- **Regola:** una query custom usa sempre parametri (`:param` / `@Param`), mai concatenazione di input.
  `SecurityRulesTest` vieta JDBC (anche quello di Spring), query native, `JpaSort.unsafe` e il JPQL da
  stringa (`createQuery`, `createSelectionQuery`, `createMutationQuery`, tranne i `*WithBagRelationshipsImpl` generati, con testo fisso).
- **Valori nulli:** un metodo derivato con argomento `null` cerca `is null` e può trovare più righe. In B12
  corretti il reset della password senza chiave e l'email assente in `/api/account` e
  `/api/admin/users`, che rispondevano 500.
- **Ordinamento:** `UserResource` e `PublicUserResource` ammettono solo un elenco di proprietà. I CRUD
  generati no: `?sort=proprietario.password` ordina per l'hash della password. **Accettato** finché
  l'endpoint è riservato agli admin; se si apre ad altri l'elenco ammesso è obbligatorio.

### 3.2 XSS — baseline buona
- Il backend espone **JSON**, non HTML templato; le email Thymeleaf usano solo `th:text` e `th:href`.
- Angular applica **auto-escaping** contestuale. ESLint vieta `innerHTML`, `outerHTML`, `srcdoc`,
  `insertAdjacentHTML`, `document.write` e `bypassSecurityTrust*`, nel codice e nei template.
- Tre eccezioni, con il motivo accanto: i due template degli avvisi, il cui messaggio è sanificato da
  `AlertService`, e la direttiva `jhiTranslate`, che da B12 passa da `DomSanitizer.sanitize`. Prima un
  valore dei `translateValues` scritto da un utente arrivava intatto nella pagina.
- **CSP** attiva; in prod è stata irrigidita (§4.1).
- Il token è in `localStorage`/`sessionStorage`, quindi un XSS potrebbe leggerlo: **rischio accettato**,
  ed è il motivo delle regole sopra. L'alternativa (cookie `HttpOnly`) richiede di riattivare il CSRF.

### 3.3 CSRF — corretto by-design
`csrf.disable()` è appropriato **perché** l'autenticazione è JWT **stateless** con token in
`localStorage`, inviato come header `Authorization: Bearer` solo a URL same-origin
(`auth.interceptor.ts`). Il browser non invia il token automaticamente cross-site → CSRF non
applicabile.

Resta vero finché nessun cookie o sessione autentica, il token non si accetta da cookie o indirizzo e il
CORS elenca solo origini fidate. `SecurityRulesTest` vieta `Cookie`, `ResponseCookie`, `@CookieValue` e `HttpSession`;
`TokenAuthenticationIT` verifica che un token valido in un cookie o nell'indirizzo riceva `401`,
`AuthenticateControllerIT` che il login non imposti cookie.

**Un'eccezione (B13).** `ExternalLoginCookie` è l'unica classe che usa un cookie: `SecurityRulesTest` la esclude per nome, e
`SecurityRulesSelfTest` prova che un'altra classe fallisce ancora. Il cookie lega al browser un accesso con Google in corso:
contiene solo un valore casuale, dura 10 minuti, è `HttpOnly`, `SameSite=Lax` e, su HTTPS, `Secure` con il prefisso `__Host-`. **Non
autentica le richieste all'API**, quindi il CSRF resta non applicabile: con `SameSite=Lax` un `POST` da un altro sito non lo porta, la
consegna dell'esito accetta solo JSON e non è leggibile da un'altra origine, il collegamento di un account chiede anche il token.

> ⚠️ **Se** si passa ad auth basata su cookie, il CSRF **va riattivato** (token CSRF + `SameSite`).

### 3.4 Regola per ogni endpoint (B12)

| Controllo | Come si verifica |
|-----------|------------------|
| Accesso esplicito | Test della matrice (B7); `@PreAuthorize` su tutti gli endpoint di un controller o su nessuno (`SecurityRulesTest`) |
| Corpo validato: `@Valid` o un vincolo su ogni `@RequestBody`, tranne le `PATCH`, dove il corpo è parziale | `SecurityRulesTest` |
| `String` di percorso e query con `@Pattern` o `@Size` | Revisione |
| Elenco ammesso per `Sort`/`Pageable` se aperto a non admin | Revisione |

Rischi accettati, oltre a quelli sopra: gli errori di validazione riportano il valore rifiutato a chi l'ha
inviato (in prod il messaggio è mascherato); `PUT /api/admin/users/{login}` usa l'id del corpo e ignora il
login del percorso (solo admin, comportamento di JHipster).

---

## 4. Hardening applicati (B2, B2b)

| Area | Modifica | File |
|------|----------|------|
| HSTS | `Strict-Transport-Security` esplicito (1 anno, includeSubDomains); attivo su HTTPS | `config/SecurityConfiguration.java` |
| CSP prod | Rimossi `'unsafe-eval'` e allowlist `storage.googleapis.com` da `script-src`; aggiunti `object-src 'none'`, `base-uri 'self'`, `form-action 'self'`, `frame-ancestors 'self'` | `config/application-prod.yml` (`jhipster.security.content-security-policy`) |
| Actuator | In prod esposti solo `health,info,prometheus,metrics,jhimetrics` (B4d: `jhimetrics`, sola lettura e sotto ADMIN, aggrega gli stessi dati di `prometheus`/`metrics` per la pagina Metrics). Niente `env`/`configprops`/`liquibase`/`threaddump`/`loggers`. Riesporre un endpoint è una scelta del deploy, con i rischi sotto | `config/application-prod.yml` |
| Metriche | `/management/prometheus` non più pubblico: ricade sotto ADMIN | `config/SecurityConfiguration.java` |
| Info pubblico *(B4f)* | In prod `/management/info` resta pubblico ma non pubblica `git` (commit, branch, describe) né `build` (artifact, group, versione, data): solo `activeProfiles` e `display-ribbon-on-profiles`, che il frontend legge anche da anonimo | `config/application-prod.yml` (`management.info.*`) |
| Dipendenze | Profilo Maven `security` (OWASP dependency-check) + script `npm audit` + workflow CI | `pom.xml`, `package.json`, `.github/workflows/security.yml` |
| Brute-force login *(B2b)* | Rate limit dei tentativi di autenticazione falliti per client: oltre soglia `429` con `Retry-After` | `security/LoginRateLimiter.java`, `web/filter/LoginRateLimitFilter.java` (§4.1) |
| Effetto immediato dei ruoli *(B9)* | Ruoli e stato dell'account dal database a ogni richiesta con token; `409` se si toglie l'ultimo admin attivo | `security/access/`, `service/UserService.java` (§4.2) |
| Accesso con Google *(B13)* | Flusso dal server, spento senza credenziali; utente trovato solo dall'identificatore di Google, mai dall'email; amministratori esclusi | `config/ExternalLoginConfiguration.java`, `service/externallogin/`, `web/externallogin/` (§4.5) |
| Ruoli e permessi configurabili *(B9b)* | Catalogo dei permessi definito dal codice, albero dei ruoli gestito dall'amministratore, audit di ogni modifica | `security/access/`, `service/RoleService.java`, `web/rest/api/RoleResource.java` (§4.3) |

**Endpoint dell'actuator e pagine di amministrazione (B4d).** Il menu *Amministrazione* mostra
Metrics, Configuration, Logs e API solo se il deploy espone i loro endpoint: il frontend legge, solo
per un `ROLE_ADMIN`, la discovery `GET /management` (sotto ADMIN come tutto `/management/**`) e le
rotte digitate a mano portano a `/404`. Con il default di prod si vedono Metrics (senza il blocco
dei thread) e Health. Un deploy può riesporre un endpoint con `MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE`
([`deploy.md`](deploy.md) §1.2), sapendo che:

- **`env` e `configprops`: mai in prod.** Anche con i valori mascherati elencano i nomi di tutte le
  proprietà e di **tutte le variabili d'ambiente** del processo (la mappa dell'infrastruttura); con
  `show-values` attivo Spring Boot non maschera per parola chiave, e segreto JWT e password del DB
  comparirebbero in chiaro.
- **`loggers`** (pagina Logs): utile per diagnosticare senza riavvio, ma permette di cambiare i
  livelli a runtime senza traccia di audit. `DEBUG`/`TRACE` su `org.hibernate.orm.jdbc.bind`,
  `org.springframework.security` o sul codice applicativo può scrivere nei log parametri SQL, dati
  personali e header, e molto volume di log. Le modifiche si perdono al riavvio. Per i consumer con
  dati sensibili vedi §7.
- **`threaddump`** (blocco *Threads* di Metrics): nomi dei thread e stack trace con classi e
  librerie interne, utili a chi ruba un token admin per la ricognizione; ogni chiamata porta la JVM
  a un safepoint. Serve di rado (deadlock).
- **`jhiopenapigroups`** con il profilo `api-docs` (pagina API): l'intero contratto API, inclusi gli
  endpoint di management. Escluso in prod ([`deploy.md`](deploy.md) §1.2).

**`/management/info` in prod (B4f).** L'endpoint resta `permitAll` perché il frontend lo chiama
all'avvio anche da anonimo (nastro dei profili, voce API della navbar). La risposta in prod è
`{"display-ribbon-on-profiles":"dev","activeProfiles":["prod"]}`: niente commit né branch, che
permetterebbero di confrontare il codice pubblico e capire quali correzioni mancano. La versione
mostrata nella navbar non viene da qui (è fissata nel bundle a compile-time) ed è comunque pubblica.
Rischi residui, accettati:

- **Profili attivi pubblici.** Un deploy che aggiunge profili (es. `api-docs`, sconsigliato in
  [`deploy.md`](deploy.md) §1.2) li rende visibili a chiunque.
- **Ogni proprietà `info.*` è pubblica** (`management.info.env.enabled: true`, che serve a
  `display-ribbon-on-profiles`), comprese le variabili d'ambiente `INFO_*`: mai segreti né dati
  interni sotto `info.*`.
- **Riattivazione dal deploy.** `MANAGEMENT_INFO_GIT_ENABLED=true` o `MANAGEMENT_INFO_BUILD_ENABLED=true`
  rendono di nuovo pubblici commit e dati di build: sconsigliato. La versione in esecuzione si
  ricava dal tag `sha-<7>` o dal digest dell'immagine ([`deploy.md`](deploy.md) §1.1).

> **Nota di verifica (aggiornata il 2026-12-05, step B4):** gli hardening sono verificati
> **solo in CI e in locale**, non ancora su un'istanza pubblica (i due target di
> [`deploy.md`](deploy.md) sono "verificati solo in CI"; la verifica reale è lo step **B4a**).
>
> *Verificato, e dove:*
>
> - **Job `image` sulle PR** (`.github/workflows/image.yml`): immagine `-Pprod`, compose di
>   produzione con Caddy in **TLS interno** su `localhost`, poi `src/main/docker/prod/smoke-test.sh`:
>   CSP **identica** a quella di `application-prod.yml` (letta dal file, non duplicata), HSTS,
>   redirect HTTP → HTTPS, `/management/health` UP senza dettagli, `/management/prometheus` e
>   documentazione API non accessibili senza token, `429` con `Retry-After` e
>   `application/problem+json` dopo la soglia, `X-Forwarded-For` inventati che **non** aggirano il
>   limite, `index.html` senza script inline né CSS in attesa di uno script. Nello stesso job:
>   fail-fast senza segreto JWT, e lo scenario cloud (app da sola verso Postgres con TLS).
> - **IT `ForwardedHeadersIT`** (in `ci.yml`, gira anche in locale): con `forward-headers-strategy`
>   `native` il 429 scatta per l'IP inoltrato e non per il proxy, HSTS è emesso con
>   `X-Forwarded-Proto: https`, gli header inoltrati da un peer non fidato sono ignorati.
> - **Prova dell'utente nel browser**, in locale con il compose di produzione: ha trovato il **CSS
>   principale bloccato dalla CSP** (l'inlining del CSS critico di Angular lo carica con
>   `media="print"` e lo attiva con uno script inline, vietato da `script-src 'self'`) e lo script
>   inline di JHipster sul caricamento lento bloccato. Corretto in B4: `inlineCritical: false` in
>   `angular.json`, script spostato in `content/js/loading-error.js`; lo smoke test ora lo controlla.
>
> *Non verificato* (fino a B4a): certificato reale di **Let's Encrypt** (in CI la CA è quella
> interna di Caddy), comportamento della SPA in un **browser su istanza pubblica**, rate limit
> provato da **due reti reali**, client **IPv6** (vedi §4.1, limite 2).

---

### 4.1 Rate limit dei tentativi di autenticazione (B2b)

Mitiga brute-force e credential stuffing su `POST /api/authenticate`, che è `permitAll()` per
necessità. Implementato **senza nuove dipendenze** (nessun bucket4j/Redis): il vincolo del progetto
è costo zero e singola istanza.

**Come funziona**

- Conta i tentativi **falliti** (risposta non 2xx) per client in una **finestra a lunghezza fissa**.
  Superata la soglia, il client riceve `429 Too Many Requests` fino alla scadenza della finestra,
  con header `Retry-After` (secondi) e corpo `application/problem+json` (RFC 7807, vedi
  [`convenzioni-api.md`](convenzioni-api.md) §2).
- Un'autenticazione **riuscita azzera** il contatore: un utente legittimo non viene penalizzato dai
  propri accessi, nemmeno dopo qualche errore di digitazione.
- Chiave = **indirizzo remoto** del client. Le richieste respinte **non raggiungono** la catena di
  autenticazione (nessun accesso al DB, nessun confronto BCrypt).
- Riguarda solo il **POST**: il `GET /api/authenticate`, che verifica la sessione corrente, non è
  limitato. Il frontend mostra un messaggio dedicato sul 429 (`login.messages.error.ratelimited`).
- Il percorso si confronta **decodificato**, con lo stesso matcher della security chain: prima dello
  step B9 `POST /api/%61uthenticate` faceva il login senza essere contato.
- Metrica Micrometer `security.authentication.rate-limited` per allertare sui tentativi respinti
  (esposta su `/management/prometheus`, che è sotto ADMIN).

**Configurazione** (`application.security.login-rate-limit.*`; default nel codice in
`config/ApplicationProperties.java`, in prod tarabile via env — vedi `config/application-prod.yml`):

| Proprietà | Default | Env (prod) | Significato |
|-----------|---------|------------|-------------|
| `enabled` | `true` | `LOGIN_RATE_LIMIT_ENABLED` | Attiva/disattiva il rate limit |
| `max-attempts` | `5` | `LOGIN_RATE_LIMIT_MAX_ATTEMPTS` | Tentativi falliti consentiti per client nella finestra |
| `window` | `5m` | `LOGIN_RATE_LIMIT_WINDOW` | Ampiezza della finestra di conteggio |
| `max-tracked-clients` | `10000` | `LOGIN_RATE_LIMIT_MAX_TRACKED_CLIENTS` | Tetto ai client tracciati in memoria |
| `paths` | `/api/authenticate` | — | Percorsi POST di login protetti (es. il login di un altro client). Registrazione, reset e cambio password hanno il loro limite, qui sotto: non vanno aggiunti qui |

**Registrazione, reset e cambio password (B11).** Un secondo limite, con un conteggio separato da quello del login. Conta
**ogni** richiesta, anche riuscita: una registrazione o un reset riusciti mandano un'email, e il conteggio dei soli falliti
non le fermerebbe. Stessa finestra a lunghezza fissa, stesso `429` con `Retry-After`, stessa metrica; `message` del corpo
è `error.http.429` per tutti e due i limiti. Configurazione in `application.security.account-rate-limit.*`:

| Proprietà | Default | Env (prod) | Significato |
|-----------|---------|------------|-------------|
| `enabled` | `true` | `ACCOUNT_RATE_LIMIT_ENABLED` | Attiva/disattiva il limite |
| `max-requests` | `10` | `ACCOUNT_RATE_LIMIT_MAX_REQUESTS` | Richieste consentite per client nella finestra, in totale fra i percorsi |
| `window` | `10m` | `ACCOUNT_RATE_LIMIT_WINDOW` | Ampiezza della finestra di conteggio |
| `max-tracked-clients` | `10000` | `ACCOUNT_RATE_LIMIT_MAX_TRACKED_CLIENTS` | Tetto ai client tracciati in memoria |
| `paths` | `/api/register`, `/api/account/reset-password/init`, `/api/account/reset-password/finish`, `/api/account/change-password`, `/api/v1/managed-users` (B9c), `/api/v1/external-identities/*/link` e `/api/v1/external-identities/*/unlink` (B13) | — | Percorsi POST protetti: un elenco proprio **sostituisce** il default |

- Un percorso scritto in tutti e due gli elenchi segue solo il limite di registrazione e reset, anche quando quel limite è
  spento. Il confronto è fra testi uguali: un percorso con caratteri jolly fra quelli del login (es. `/api/**`) non è
  escluso, e vale con entrambi i limiti.
- Un percorso non valido in uno dei due elenchi, per esempio senza `/` iniziale, **ferma l'avvio** con un errore che lo
  nomina: prima faceva fallire ogni `POST` dell'app.

**Un elenco `paths` proprio va completato a ogni percorso nuovo.** Collegare e scollegare Google chiedono la password: un consumer con
un proprio `account-rate-limit.paths` senza le due voci di B13 permette di provarla senza limite, a chi ha una sessione aperta.

**Avvio dell'accesso con Google (B13).** Un terzo limite, con un conteggio proprio: ogni avvio scrive una riga nel database. Non
sta in quello del login, che una risposta riuscita azzera: chi prova password lo userebbe per ricominciare da capo. Stesso `429` con
`Retry-After` e stessa metrica. In `application.security.external-login.rate-limit.*`:

| Proprietà | Default | Env | Significato |
|-----------|---------|-----|-------------|
| `max-requests` | `30` | `EXTERNAL_LOGIN_RATE_LIMIT_MAX_REQUESTS` | Avvii consentiti per client nella finestra |
| `window` | `10m` | `EXTERNAL_LOGIN_RATE_LIMIT_WINDOW` | Ampiezza della finestra di conteggio |

**Una email di reset ogni 2 minuti per account (B11).** Il limite per indirizzo non ferma chi ne usa molti. Una nuova
richiesta di reset entro `application.security.password-reset-interval` (default `2m`, env `PASSWORD_RESET_INTERVAL`, `0`
per non averne) dalla precedente non manda un'altra email e non cambia la chiave: il link già ricevuto resta valido. La
risposta è `200` come sempre, quindi non rivela se l'account esiste; la pagina dice di aspettare due minuti. Con un reset
completato si può chiederne subito un altro. Contano come richiesta anche la creazione dell'utente da parte dell'admin, che
manda la sua email, e un'email che il server di posta ha rifiutato. Il testo della pagina cita i due minuti: chi cambia
l'intervallo cambia anche `reset.request.messages.success`.

**Limiti noti (accettati, da rivalutare al deploy — step B4)**

1. **Stato in memoria, per-istanza**: il conteggio si perde al restart e, con più istanze dietro
   load balancer, la soglia effettiva si moltiplica per il numero di istanze. In quello scenario
   serve un rate limit anche sul reverse proxy (o uno store condiviso).
2. **Dietro reverse proxy serve `server.forward-headers-strategy`**: senza, l'indirizzo visto è
   quello del proxy e la soglia si applica all'intero traffico — un autogol da DoS. Il proxy deve
   inoltre **sovrascrivere** `X-Forwarded-For`, altrimenti un client può falsificarlo e aggirare il
   limite. **Risolto in configurazione in B4:** `server.forward-headers-strategy: native` in
   `application-prod.yml` (proxy fidati = default di Tomcat, reti private e loopback, sovrascrivibili
   con `SERVER_TOMCAT_REMOTEIP_*`), e Caddy del target server **senza `trusted_proxies`**, quindi
   imposta `X-Forwarded-For` all'IP reale della connessione ignorando quello del client. Verificato
   da `ForwardedHeadersIT` e dallo smoke test in CI (nota di §4). Limiti dichiarati:
   - **IPv6 sul target server**: con un record AAAA e Docker senza IPv6, Caddy vede l'IP del gateway
     Docker per tutti i client IPv6 e la chiave diventa unica ([`deploy.md`](deploy.md) §2.3: solo
     record A, oppure IPv6 abilitato in Docker). Da verificare su istanza reale in B4a.
   - **Target cloud**: indirizzo del peer e forma di `X-Forwarded-For` dietro il front end di Google
     non sono ancora misurati (B4a; eventuale `SERVER_TOMCAT_REMOTEIP_*`). Con più istanze o dopo uno
     scale-to-zero il conteggio si moltiplica o si perde (limite 1): il deploy usa
     `--max-instances=1` ([`deploy.md`](deploy.md) §3).
3. **NAT/IPv6**: client dietro lo stesso IP pubblico condividono la soglia; chi dispone di molti
   indirizzi può ruotarli. È una mitigazione, non una difesa completa: per attacchi distribuiti
   servono contromisure a monte (WAF, fail2ban, protezione dell'edge).
4. Sotto flood di chiavi diverse, il tetto `max-tracked-clients` può far evacuare anticipatamente
   finestre attive (si scartano prima quelle scadute, poi le più vecchie).

### 4.2 Ruoli e stato dell'account a ogni richiesta (B9)

Prima di B9 i ruoli si leggevano dal claim `auth` del token: un ruolo tolto o un account disattivato
o cancellato restavano validi fino alla scadenza (24 ore, 30 giorni con *Ricordami*).

**Come funziona**

- `UserAccessAuthoritiesConverter`, usato dal convertitore del JWT, prende dal token solo `userId` e
  login e chiede il resto a `UserAccessService`, che da B9b aggiunge i permessi (§4.3). Matcher, `@PreAuthorize` e codice generato non
  cambiano: vedono le authority lette dal database.
- Utente inesistente, disattivato, con un altro login, o token senza `userId` → **`401`**
  `application/problem+json` con `WWW-Authenticate`, sempre con lo stesso messaggio. Il confronto
  dell'id impedisce che un token vecchio passi a un nuovo account con lo stesso login. Cambiare il
  login di un utente chiude quindi le sue sessioni.
- Anche il `403` della security chain ha il corpo problem+json (`ProblemAccessDeniedHandler`).
- **Database non leggibile → `503`**, mai accesso e mai ripiego sul claim. Non è un `401` perché il
  frontend cancellerebbe un token ancora valido.
- Il claim **`auth` resta nel token** per compatibilità, ma non decide nulla: non va letto né nel
  backend né nei client, che usano `authorities` di `GET /api/account`.
- Login, registrazione, attivazione, reset della password, accesso con Google e `GET /management/info`
  **ignorano il token**: il frontend lo allega a ogni richiesta, e un token non più valido bloccherebbe
  anche un nuovo login.

**Cache.** Cache Ehcache `userAccess`, per id utente, **60 secondi**: al massimo una lettura al minuto
per utente attivo. `UserService` la svuota a ogni modifica, **dopo la fine della transazione**; una
lettura iniziata prima dello svuotamento non viene conservata. I 60 secondi sono il ritardo massimo
solo per ciò che non passa da `UserService`: un'altra istanza dell'app, una modifica scritta a mano nel
database. Codice del consumer che modifica utenti o ruoli senza `UserService` deve chiamare
`UserAccessService.evictAfterTransaction(userId)`, o `evictAllAfterTransaction()` per un ruolo.

**Scritture concorrenti.** Una modifica dell'utente (password, profilo, reset) non annulla una
disattivazione fatta nello stesso momento: `User` ha `@DynamicUpdate` e scrive solo le colonne cambiate.
La modifica dell'admin, l'attivazione, la richiesta di reset e la pulizia notturna delle registrazioni mai confermate leggono
l'utente dal database con un lock: chi si attiva durante la pulizia non viene cancellato (B11). Il link di
registrazione perde valore quando l'account viene attivato, anche se lo attiva l'admin: non può più
riattivare un account disattivato.

**Registrazione.** Login ed email di un account disattivato restano occupati: `POST /api/register`
risponde `400`. Una nuova registrazione prende il posto solo di una mai confermata, cioè con la chiave di
attivazione ancora presente. Prima dello step B9 chiunque poteva cancellare un account disattivato
registrandosi con il suo login o la sua email. Resta sostituibile solo un account che l'admin aveva
attivato a mano e poi disattivato **prima** dell'aggiornamento allo step B9: ha ancora la chiave di
attivazione e non si distingue da una registrazione in attesa.

**Nessuna cache dei dati dell'utente (B11).** Login, `GET /api/account` e dettaglio di un utente leggono dal database. Le
cache `usersByLogin` e `usersByEmail` di JHipster sono state tolte: duravano un'ora e una modifica fatta fuori dall'app, o a
cavallo di una lettura, si vedeva in ritardo. Resta solo `userAccess`, qui sopra, per ruoli e stato.

**Ultimo admin.** `UserService` rifiuta con **`409`** (`error.lastAdmin`) di eliminare, disattivare o
declassare l'unico admin **attivo**; da B9b è admin chi ha un qualsiasi ruolo in radice, e il controllo vale anche per
`RoleService` quando sposta o elimina uno di quei ruoli. Il controllo prende un lock sulla riga di
`ROLE_ADMIN` in `jhi_authority` fino al commit, così due admin che si tolgono a vicenda non passano
entrambi. Codice del consumer che scrive direttamente con `UserRepository` o `AppRoleRepository` aggira il controllo.

**Account predefiniti (B10).** Il changelog iniziale crea `admin`/`admin` e `user`/`user` in ogni ambiente. In `prod`
`DefaultAccountsGuard` li controlla a ogni avvio, dopo Liquibase e prima di aprire la porta: l'admin riceve
`INITIAL_ADMIN_PASSWORD`, ogni altro account con una password predefinita viene disattivato con una password casuale. Se
la variabile serve e manca, l'app non parte. Prende lo stesso lock dell'ultimo admin. Procedure in
[`deploy.md`](deploy.md) §1.5. Home e registrazione suggeriscono quegli account solo fuori produzione.

**Rigenerazione di JHipster.** Sono modificati a mano, e vanno ricontrollati, `SecurityConfiguration`,
`SecurityJwtConfiguration`, `CacheConfiguration`, `User` (`@DynamicUpdate`), `UserService`,
`DomainUserDetailsService`, `AuthorityResource`, `ExceptionTranslator`, `alert-error.ts` e
`application.yml` (tolta `spring.security.oauth2.resourceserver.jwt.authorities-claim-name`). Da B11 anche `UserRepository`
(senza cache), `UserResource`, `AccountResource`, `AdminUserDTO`, `Authority` (`@Pattern` sul nome), `MailService`,
`LoggingAspect`, `SecurityMetersService`, `application-prod.yml` e, nel frontend, i form di registrazione, nuova password,
cambio password e authority. Da B10 anche `src/main/docker/app.yml` e `src/main/docker/jib/entrypoint.sh`
(`INITIAL_ADMIN_PASSWORD`); la stessa variabile è in `application-prod.yml`. Nel frontend anche `home` e `register` (suggerimento degli account predefiniti).
`UserAccessIT` e `UserAccessTokenIT` falliscono se i ruoli tornano a venire dal token.

**Nei test.** Un token costruito a mano deve avere un `userId` di un utente presente nel database. Nei
contesti a fette, senza database, gli utenti sono quelli di `TestUserAccessService`.
`@WithMockUser` non passa dal token e non cambia.

### 4.3 Permessi e ruoli configurabili (B9b)

I **permessi** li definisce il codice, i **ruoli** l'amministratore. Un permesso è anche un'authority di Spring Security.

**Permessi.** Si dichiarano con bean `PermissionContributor`; il codice è `area.azione`, solo minuscole, cifre e trattini:
non può imitare un ruolo (`ROLE_…`). Codice duplicato o malformato: l'app non parte. La base ne dichiara uno, `users.manage` (§4.4). Si usano con
`hasAuthority('invoices.read')` in un `ApiAuthorizationCustomizer` o in `@PreAuthorize`; ogni apertura si dichiara nel test
della matrice con `AccessRule.withPermission` ([`convenzioni-api.md`](convenzioni-api.md) §7).

**Albero dei ruoli** (`app_role`, `app_role_permission`). Regole in `RoleService`:

- un ruolo **senza padre è amministratore**: ha tutti i permessi e riceve anche `ROLE_ADMIN`, quindi apre `/api/admin/**` e i
  CRUD generati. Crearlo, o spostare un ruolo in radice, richiede `confirmAdministrator`;
- un figlio ha solo permessi che ha anche il padre. Toglierne uno a un ruolo lo toglie ai discendenti, con `confirmCascade`;
- `ROLE_USER` non ha un padre ma sta **fuori dall'albero**: non è amministratore, non ha permessi e non può avere figli. La
  regola è in `AppRole.isAdministrator()` e in `AppRoleRepository.IS_ADMINISTRATOR`: una query nuova usa quella, mai solo
  `parentCode is null`;
- il nome ha almeno una lettera o una cifra e nessun carattere invisibile, nemmeno quelli delle emoji composte; a capo,
  tabulazioni, spazi doppi o unificatori e accenti separati si uniformano prima del confronto (`AppRole.normalizeText`), così due
  ruoli diversi non sembrano uguali;
- `ROLE_ADMIN` e `ROLE_USER` non si modificano; i codici degli altri (`ROLE_C_<n>`) sono generati e mai riusati.

**Concorrenza.** Ogni modifica dell'albero e ogni assegnazione di ruoli prende lo stesso lock dell'ultimo admin (§4.2), e
legge solo dopo: due spostamenti insieme non fanno un ciclo. Il lock dei ruoli si prende sempre **prima** di quelli degli
utenti. Dopo il commit si svuota tutta la cache `userAccess`: la modifica vale dalla richiesta successiva.

**Assegnazione.** `POST` e `PUT /api/admin/users` rifiutano con `422` un ruolo che non esiste (prima lo ignoravano). Le
scritture su `/api/authorities` sono chiuse (`405`). Un'authority creata a mano prima di B9b resta valida per chi la ha;
se ha il nome di un permesso del catalogo si ignora, con un avviso all'avvio.

**Permessi tolti dal codice.** Restano nel database ma non danno accesso: avviso all'avvio e `unknownPermissions` in
`GET /api/v1/roles`. Si perdono quando si salva il ruolo o uno che gli sta sopra.

**Ruoli iniziali.** Bean `InitialRole`, sempre sotto un altro ruolo. `app_initial_role` ricorda quelli già creati: uno
eliminato non ricompare. Servono le tabelle già all'avvio, quindi `application.liquibase.async-start` è `false` anche in `dev`
e **non va messo a `true`**: con Liquibase in background l'avvio può bloccarsi. La proprietà resta, perché toglierla
impedirebbe l'avvio a chi la imposta (`ApplicationProperties` rifiuta i nomi sconosciuti).

**Audit.** `AccessAudit` scrive dopo il commit una riga `INFO` per ogni ruolo creato, modificato (anche dalla cascata) o
eliminato e per ogni cambio dei ruoli di un utente fatto da un admin: autore, ruolo, padre, se è amministratore
(`administrator=true|false`), permessi o ruoli aggiunti e tolti. Non registra il `ROLE_USER` dato in registrazione. Chi alza il livello di `com.basewebapp` sopra `INFO` lo spegne.

**Frontend.** `permissions` di `GET /api/account` serve solo a mostrare o nascondere: `AccountService.hasPermission()`,
`*jhiHasPermission` e `data.permissions` sulle rotte. A decidere è sempre il server. Se una richiesta riceve `403`,
`access-changed.interceptor.ts` rilegge l'account e il menu si aggiorna; un permesso **aggiunto** si vede ricaricando la pagina. I
nomi dei ruoli sono testo scritto da una persona: `{{ }}` nelle pagine, `escapeHtmlParams` negli avvisi. Come si dichiarano permessi e
ruoli iniziali: [`guida-permessi-ruoli.md`](guida-permessi-ruoli.md).

**Rigenerazione di JHipster.** Le entità `AppRole` e `AppInitialRole` sono scritte a mano, fuori dal JDL. In più rispetto a
§4.2 è modificato `ApplicationProperties` (`asyncStart`); `AuthorityResource` rigenerato riaprirebbe le scritture:
`AuthorityResourceIT.writesShouldBeClosed` fallisce. Nel frontend una rigenerazione **completa** dell'app
(per esempio per aggiornare JHipster) ricrea la cartella `entities/admin/authority/` e la sua rotta in `entity.routes.ts`, che la
pagina *Ruoli* sostituisce: si cancellano di nuovo (`app.routes.spec.ts` fallisce finché la rotta c'è). Il `jhipster jdl` delle
entità (`guida-entita-jdl.md` §3) non le ricrea. Sono modificati anche `navbar`, `account.service.ts`, `account.model.ts`,
`user-route-access.service.ts`, `app.config.ts`, `alert-error.ts` e le pagine di `user-management`.

### 4.4 Gestione delegata degli utenti (B9c)

Chi ha `users.manage` gestisce gli utenti che stanno sotto di lui, da `/api/v1/managed-users` e dalla pagina *Utenti*.
`/api/admin/users` resta solo per gli amministratori. Le regole sono in `ManagedUserService`; la pagina mostra solo ciò che il
server restituisce.

| Può | Non può |
|-----|---------|
| vedere gli utenti gestibili, crearne, disattivarli, cambiarne i ruoli | cambiare email, login, nome o password di un utente esistente, riattivarlo, eliminarlo |

Con un'email cambiata e un reset della password chi gestisce prenderebbe l'account; riattivando annullerebbe il blocco di un
amministratore.

**Chi gestisce chi** (`ManageableRoles`):

- i ruoli dell'utente devono stare **tutti sotto lo stesso** ruolo di chi gestisce, a qualsiasi livello. Mai se stessi, un pari, un
  ruolo fratello, un superiore, un amministratore;
- chi ha `ROLE_USER`, anche insieme ad altri ruoli, un'authority creata a mano o nessun ruolo è gestibile solo da un
  amministratore. Un cliente registrato promosso a collaboratore entra nella gestione delegata quando un amministratore gli toglie
  `ROLE_USER`;
- si assegnano solo ruoli sotto il proprio, almeno uno e tutti sotto lo stesso: un utente che poi non si potrebbe gestire non si crea;
- vale ogni ruolo di chi gestisce, non solo quello che gli dà `users.manage`;
- un amministratore gestisce da qui tutti tranne se stesso; l'ultimo amministratore resta protetto (§4.2).

**Concorrenza.** Ogni modifica prende il lock dei ruoli (§4.3) e solo dopo rilegge chi gestisce, l'albero e l'utente: un permesso tolto o
un ruolo spostato mentre la richiesta aspetta ha effetto. Il lock dell'utente viene per ultimo, e solo se è gestibile. Le letture usano
una transazione `REPEATABLE READ`: elenco, ruoli e albero sono dello stesso istante.

**Che cosa si può scoprire.**

- Un utente non gestibile risponde `404` come uno che non esiste, con lo stesso corpo e le stesse query, anche se il ruolo scelto non è
  ammesso. Elenco, totale e pagine contano solo i gestibili; si ordina solo per proprietà visibili. Le risposte non hanno l'id, chi ha
  creato l'utente né quanti hanno un ruolo.
- **Non si può nascondere che un login o un'email sono già usati**: due utenti non possono averli uguali. La risposta è quella della
  registrazione pubblica, uguale per ogni proprietario, e arriva solo a chi ha scelto ruoli ammessi. Contro le prove a tappeto la creazione
  è nel limite di §4.1: 10 richieste per client in 10 minuti, in comune con registrazione e reset. Chi imposta un proprio elenco `paths`
  aggiunge `/api/v1/managed-users`.
- I tempi non sono resi uguali: un utente che esiste con molti ruoli richiede la lettura di qualche riga in più.

**Limite da conoscere.** Chi crea un utente ne sceglie l'email, che riceve il primo link per la password: può quindi creare un account che
controlla lui. Finché ha ruoli sotto il suo non ottiene nulla in più; prima di dare a quell'utente un ruolo più alto, un amministratore
controlla l'email.

**Audit.** `User roles changed` anche per la creazione, e `User deactivated: actor=… user=…`, una riga per ogni cambio vero.

**Rigenerazione di JHipster.** In più rispetto a §4.3 sono modificati `ErrorConstants`, `app.routes.ts` e, per le caselle dei ruoli in
comune, `user-management-update`.

### 4.5 Accesso con Google (B13)

Google dice solo **chi è** la persona. Utenti, ruoli, permessi e token restano quelli dell'app, e l'accesso con password resta.
Spento finché mancano `GOOGLE_LOGIN_CLIENT_ID` e `GOOGLE_LOGIN_CLIENT_SECRET`: come accenderlo è in [`deploy.md`](deploy.md) §1.9.

**Il percorso.** La pagina chiede l'avvio e va da Google; Google rimanda al server, che controlla la risposta e porta a
`/login/external`; quella pagina chiede l'esito con un `POST` e riceve il token nel corpo JSON.

- **Niente nell'indirizzo.** Né il token né l'esito passano dall'indirizzo, quindi non restano in cronologia, log o `Referer`. Un link
  costruito da altri non può far comparire un messaggio falso.
- **Nessun codice di Google nelle pagine.** Il pulsante e il logo sono dell'app, la CSP è quella di prima. La pagina va solo a un
  indirizzo `https`.
- **Legato al browser.** Il tentativo sta nel database (`external_login_attempt`), il browser ha un cookie con un valore casuale (§3.3) e nel
  database c'è solo la sua impronta. Vale una volta, 10 minuti per andare e tornare e 2 per ritirare l'esito.
- **Controlli sul token di Google**: firma RS256, emittente, destinatario, scadenza e `nonce`; PKCE e `state`; tempi massimi di 2 e 5
  secondi. I token di Google non si conservano. Gli endpoint sono fissi nel codice: un deploy non li può cambiare.
- **Catena di sicurezza separata**, solo per il ritorno e solo a funzione accesa.

**Chi entra.**

- L'utente si trova **solo** con l'identificatore che Google dà alla persona (`sub`), mai con l'email. Chi ha già un utente entra
  con la password e collega Google da *Impostazioni*.
- Con `EXTERNAL_LOGIN_SIGN_UP=true`, il valore di partenza, un'identità nuova crea un utente attivo con il solo `ROLE_USER`, se l'email è
  verificata e libera. Con `false` Google non crea utenti.
- **Gli amministratori entrano solo con la password**: un account Google rubato non apre l'amministrazione. Chi è nato da Google
  e diventa amministratore deve avere **prima** una password.
- Utente disattivato, amministratore, identità sconosciuta ed email già usata danno la **stessa** risposta (`403`
  `error.externalLoginNotAllowed`); la causa è solo nel log.
- Stato e ruoli si leggono dal database quando si emette il token, e poi a ogni richiesta (§4.2).

**Collegare e scollegare** chiedono la password attuale e contano nel limite di §4.1. Un collegamento si conclude solo con il token
dell'utente che lo ha avviato: su un computer condiviso chi arriva dopo non lega il proprio account Google all'utente di prima.
Scollegare non chiude le sessioni aperte, come un cambio di password (§6).

**Audit, metriche e log.** `External identity linked`, `External identity unlinked` e `User created by external login` in `AccessAudit`;
contatore `security.authentication.external-logins` per `provider` e `outcome`. Nei log dell'app non vanno mai `sub`, email di Google,
codice, `state`, `nonce`, verificatore, cookie o token, nemmeno a `DEBUG`.

- Il driver PostgreSQL ha `logServerErrorDetail: false` in `application.yml`, per tutta l'app: senza, l'errore di un vincolo unico contiene
  l'email e Hibernate la scrive nei log.
- **Il server PostgreSQL ha i propri log**, e quell'impostazione non li tocca: per un valore duplicato può scrivere la riga `DETAIL`
  con l'email o il `sub`. I log del database si trattano come dati personali; `log_error_verbosity = terse` sul server toglie quel
  dettaglio.

**Limiti noti.**

- Chi è nato da Google e non ha mai impostato una password dipende da Google: senza un server SMTP non può impostarne una.
- Due schede insieme: il secondo avvio sostituisce il primo, che risponde «scaduto».
- Frontend e API devono stare sulla stessa origine: un client di un'altra origine, o nativo, non può usare questo flusso.
- **Service worker**: oggi è spento (`app.config.ts`). Chi lo accende esclude `/api/**` dalle navigazioni (`navigationUrls` di
  `ngsw-config.json`), altrimenti il ritorno da Google riceve `index.html` e l'accesso non si conclude.

**`TokenIssuer` emette i token di tutti e due gli accessi.** `AuthenticateController.createToken` non c'è più: il codice di un consumer
che lo chiamava usa `TokenIssuer.createToken`, con gli stessi parametri.

**Rigenerazione di JHipster.** In più rispetto a §4.4 sono modificati `AuthenticateController`, `application.yml` (blocco `application:` in fondo e
`logServerErrorDetail`), `User` (niente email in `toString()`), le pagine `login` e `settings` (una riga ciascuna, più l'import) e
`app.routes.ts` (`login/external`, prima di `login`).

## 5. Scansione delle dipendenze e dell'immagine

> Rivista nello step **B2d — Vulnerabilità** (2026-12-06), che ha riparato dependency-check, ha
> aggiunto la scansione dell'immagine con Trivy e Dependabot, e ha deciso per ogni scansione se
> blocca o informa (decisione D3 della spec `specs/B2d-vulnerabilita/`).

| Scansione | Strumento | Cosa copre | Quando gira | Regola | Dove si vedono i risultati |
|-----------|-----------|------------|-------------|--------|----------------------------|
| Codice | **CodeQL** (query `security-extended`, Java e TypeScript, incluso lo starter) | Codice dell'app e dello starter | Push su `main`, PR, lunedì 06:00 UTC ([`security.yml`](../.github/workflows/security.yml)) | Informativa: gli alert si gestiscono con il triage (§5.2) | Scheda *Security → Code scanning* |
| Dipendenze npm di produzione | `npm audit --omit=dev --audit-level=high` | Pacchetti che finiscono nel bundle | Come sopra | **Bloccante** su High/Critical | Log del job `npm audit (frontend)` |
| Dipendenze npm complete | `npm audit --audit-level=high` | Anche le dipendenze di sviluppo e del generatore | Come sopra | Informativa (`continue-on-error`) | Log del job `npm audit (incluse dipendenze di sviluppo)` |
| Dipendenze Maven | **OWASP dependency-check 12.2.2**, soglia `failBuildOnCVSS` 7 | App (profilo `security`) e starter AI/ML, senza lo scope di test | Come sopra | Informativa: il job non fallisce mai | Riepilogo del job; report HTML e JSON di app e starter nell'artefatto `dependency-check-report` |
| Immagine della PR | **Trivy** (`aquasecurity/trivy-action` v0.36.0, fissata per SHA) su `basewebapp:ci` | Pacchetti dell'OS e jar in `/app/libs` | Ogni PR ([`image.yml`](../.github/workflows/image.yml), job `pr-scenarios`) | **Bloccante** su CRITICAL/HIGH con fix | Riepilogo del job (conteggio per severità, anche se zero, e tabella); SARIF nella scheda *Security* (categoria `trivy-image`) |
| Immagine pubblicata | Trivy, stessa soglia | `sha-<7>` dopo la pubblicazione, `:main` ogni settimana | Job `publish-scan` di `image.yml` dopo `publish`; [`image-scan.yml`](../.github/workflows/image-scan.yml) il lunedì alle 06:00 UTC e a mano (`workflow_dispatch`) | Informativa | Riepilogo del job; SARIF nella scheda *Security* |
| Aggiornamenti | **Dependabot** ([`.github/dependabot.yml`](../.github/dependabot.yml)) | Maven (app e starter), npm, GitHub Actions | Settimanale | PR da rivedere come le altre | Scheda *Pull requests*; alert nella scheda *Security* se attivati nelle impostazioni |

**Comandi locali**

```bash
# npm: il gate bloccante (produzione) e l'audit completo, informativo
npm run security:audit:frontend          # = npm audit --omit=dev --audit-level=high
npm audit --audit-level=high

# dependency-check dell'app: versione e soglia dalle proprietà del pom.xml
# (dependency-check-maven.version, dependency-check-maven.failBuildOnCVSS)
NVD_API_KEY=... npm run security:audit:backend   # = ./mvnw -ntp -Psecurity org.owasp:dependency-check-maven:check
# report in target/dependency-check-report.{html,json}

# dependency-check dello starter, con la stessa versione e la stessa soglia
DC=$(./mvnw -q help:evaluate -Dexpression=dependency-check-maven.version -DforceStdout)
SOGLIA=$(./mvnw -q help:evaluate -Dexpression=dependency-check-maven.failBuildOnCVSS -DforceStdout)
./mvnw -ntp -f starters/ai-ml-integration-starter/pom.xml "org.owasp:dependency-check-maven:$DC:check" \
  -DfailBuildOnCVSS="$SOGLIA" -Dformats=HTML,JSON -DskipTestScope=true -DnvdApiKeyEnvironmentVariable=NVD_API_KEY

# Trivy sull'immagine, con la soglia del workflow (.github/actions/trivy-image)
./mvnw -ntp -Pprod -DskipTests package jib:dockerBuild -Djib.to.image=basewebapp:ci -Djib.from.platforms=linux/amd64
docker save basewebapp:ci -o basewebapp-ci.tar
trivy image --input basewebapp-ci.tar --scanners vuln --severity CRITICAL,HIGH --ignore-unfixed --exit-code 1
```

**dependency-check.** La 12.2.2 corregge `Value too long for column "URL"` e il parsing delle date
dell'NVD, che rompevano l'aggiornamento del database con la 12.1.9. In CI:

- il database NVD sta in una **cache dedicata** (`~/.cache/dependency-check-data`), separata dalla
  cache Maven di `setup-java`; la chiave cambia a ogni run e il ripristino prende la più recente. Si
  salva **solo fuori dalle PR** (una cache creata su una PR è visibile solo a quella PR) e **solo se
  il report dell'app esiste**, cioè se il database è stato aggiornato e usato davvero;
- la **chiave NVD** arriva dal segreto `NVD_API_KEY` come variabile d'ambiente, mai sulla riga di
  comando né nel log. Il job non la richiede per partire, ma **in pratica serve**: senza chiave NVD
  risponde 429 durante il primo download (run 47642010815: fermo a ~50.000 record su 439.364) e il
  riepilogo riporta "errore tecnico" invece dei risultati. La chiave è gratuita
  (<https://nvd.nist.gov/developers/request-an-api-key>) e si salva in *Settings → Secrets and
  variables → Actions*;
- la telemetria introdotta nella 12.2.0 è disattivata con `DO_NOT_TRACK`;
- il riepilogo distingue **"vulnerabilità sopra soglia"** (tabella con dipendenza, vulnerabilità e
  CVSS dal report JSON) da **"errore tecnico"** (NVD irraggiungibile, database non aggiornato,
  timeout, report mancante), che non è un esito sulle vulnerabilità. In entrambi i casi un'annotazione
  lo rende visibile nel run.

**Trivy.** Considera solo CRITICAL e HIGH **con fix** (`ignore-unfixed`): una CVE dell'OS senza patch
non è correggibile da chi apre la PR, e un gate sempre rosso finirebbe ignorato. La soglia sta in un
solo punto, l'azione composita [`.github/actions/trivy-image`](../.github/actions/trivy-image/action.yml),
usata da tutte e tre le scansioni. Sulla PR gli scenari di deploy girano comunque e il job fallisce
nel passo finale "Esito della scansione Trivy". Dopo la pubblicazione e nella schedulazione la
scansione è **informativa** e avviene in job separati: `publish-scan` (che chiama `image-scan.yml`)
ha `packages: read` e `security-events: write`, `publish` ha `packages: write`, e i due permessi non
stanno mai nello stesso job. Dell'immagine multi-arch si scansiona solo **`linux/amd64`**. Il SARIF
viene caricato da job a parte, gli unici con `security-events: write`; se il caricamento fallisce
resta il riepilogo.

**Prova della soglia** (AC8): l'immagine nota vulnerabile `eclipse-temurin:21.0.1_12-jre-jammy`,
fissata per digest e scansionata con la stessa azione, fa uscire Trivy con codice 1 con **8 HIGH e
0 CRITICAL** (run 47641225953 e 47642010771 di `image.yml`, job "Prova della soglia Trivy"): la soglia
non è vuota.

**Release dello starter su Maven Central (B4b).** Un artefatto pubblicato su Central è pubblico e
**immutabile**, quindi la pubblicazione ha una barriera propria
([`starter-release.yml`](https://github.com/SalvatoreVallone/baseWebApp/blob/main/.github/workflows/starter-release.yml), procedura nel
[README dello starter](https://github.com/SalvatoreVallone/baseWebApp/blob/main/starters/ai-ml-integration-starter/README.md), §*Build, release e publishing*):

- gli artefatti (pom, jar, sources, javadoc) sono **firmati con GPG** con una chiave dedicata
  dell'utente, RSA 4096 con passphrase e scadenza, pubblicata su keys.openpgp.org; il certificato di
  revoca resta offline;
- i quattro segreti (`CENTRAL_TOKEN_USERNAME`, `CENTRAL_TOKEN_PASSWORD`, `GPG_PRIVATE_KEY`,
  `GPG_PASSPHRASE`) esistono **solo** nell'environment `maven-central`, raggiungibile solo dai tag
  `starter-v*` e con l'utente come **revisore obbligatorio**. Arrivano ai comandi solo tramite `env:`
  o gli input di `setup-java`: mai sulla riga di comando, mai in un `echo`, mai con `-X`, `--debug` o
  `set -x`;
- i controlli (`release-check.sh`: tag uguale alla versione del pom, SemVer di release, commit su
  `main`, versione non ancora su Central) girano in un job senza segreti prima dell'approvazione, e di
  nuovo subito prima della firma;
- un ruleset sui tag `starter-v*` riserva la creazione agli amministratori e vieta spostamenti e
  cancellazioni; il workflow non ha trigger `pull_request`, ha `permissions: {}` in testa e
  `contents: read` nei job, e le azioni sono fissate per SHA;
- il job della PR (*Starter AI/ML (prova della release)* in `ci.yml`) prova firma e bundle con una
  chiave **effimera**, senza segreti e senza caricare nulla;
- il pom pubblicato non contiene email (solo nome e profilo GitHub dello sviluppatore) né metadati
  ereditati da Spring Boot. Rotazione di chiave e token dopo una scadenza o un'esposizione: README
  dello starter, §*Rotazione di chiave e token*.

**Numeri misurati in B2d (2026-12-06)**

| Scansione | Prima | Dopo |
|-----------|-------|------|
| `npm audit --omit=dev` | 0 | 0 |
| `npm audit` completo | 38 (32 moderate, 3 high, 3 critical) | 37 (32 moderate, 3 high, 2 critical) — residue in §6 |
| Trivy sull'immagine della PR | 14 correggibili: 4 CRITICAL, 10 HIGH (run 47641225953) | 0 (run 47642010771) |

dependency-check, primo run sulla PR (47642010815, senza chiave NVD): **errore tecnico** sia
sull'app sia sullo starter, perché NVD ha risposto 429 durante il download del database. Il job
resta verde (è informativo) e il riepilogo lo dice chiaramente; i numeri per severità arrivano dal
primo run con la chiave (azione U1 della spec B2d) e vanno riportati qui.

Le 14 dell'immagine erano tutte in jar gestiti da Spring Boot 4.1.1: 4 CRITICAL in
`tomcat-embed-core` 11.0.24 (CVE-2026-65182, CVE-2026-65905, CVE-2026-68525, CVE-2026-65637) e
10 HIGH in `jackson-core`/`jackson-databind` 2.21.5 e `tools.jackson` 3.1.5 (CVE-2026-89407,
CVE-2026-89425, CVE-2026-68497, CVE-2026-91776, CVE-2026-91777). Corrette portando il parent a
Spring Boot 4.1.3 (§5.1).

### 5.1 Aggiornamenti applicati (B2c 2026-11-03, B2d 2026-12-06, B6 2026-12-19)

**B2c (2026-11-03)**

| Dipendenza | Da → a | Motivo |
|------------|--------|--------|
| `@angular/*` (runtime) | 22.1.6 → 22.2.4 | Due advisory **High** di DoS su `@angular/router` (GHSA-ff3f-86qr-9cv3, GHSA-62vg-58rm-qff7), sfruttabili solo in SSR — non usato qui, ma il range vulnerabile era dichiarato |
| `@angular/build`, `@angular/cli` | 22.1.8 → 22.2.5 | Allineamento al runtime e, di conseguenza, `zod` 4.4.3 → 4.6.6: advisory **High** di esaurimento memoria (GHSA-mrhx-c7xc-m3w5), transitiva via `@angular/forms` |
| `concurrently` | 10.0.5 → 10.0.6 | Advisory **Critical** di command injection via `shell-quote` (dipendenza di sviluppo) |

Esito: `npm audit --omit=dev --audit-level=high` → **0 vulnerabilità**. Da B2c c'è anche il job
`npm audit` **completo**, informativo: le dipendenze di sviluppo non vengono distribuite, ma girano
sulle macchine degli sviluppatori e sui runner, quindi le loro vulnerabilità vanno almeno viste. Sempre da B2c i test del progetto vengono eseguiti
in CI ([`ci.yml`](../.github/workflows/ci.yml)): prima nessuna automazione li eseguiva, e i test di
integrazione (che richiedono Docker) non girando né in locale né in CI non verificavano nulla.

> **Nota (B2c1):** fino al 2026-11-03 il job CodeQL `javascript-typescript` **falliva in ogni run**
> di questo workflow — l'input era scritto `language` invece di `languages`, veniva quindi ignorato,
> e il job autorilevava anche Java/Kotlin fallendo senza build (exit 32). Nessuno se n'era accorto
> perché i run rossi non bloccavano niente. Corretto, con `build-mode` esplicito per linguaggio e
> `codeql-action` aggiornata a v4 (la v3 è in deprecazione da dicembre 2026).

**B2d (2026-12-06)**

| Dipendenza | Da → a | Motivo |
|------------|--------|--------|
| Parent `spring-boot-starter-parent` (app) | 4.1.1 → 4.1.3 | Le 14 CRITICAL/HIGH dell'immagine (§5): porta Tomcat 11.0.27, Jackson 2.21.8 e 3.1.8. Solo patch, scelta dell'utente; la 4.1.1 era quella allineata a JHipster 9.4. Lo **starter resta su 4.1.1**: è una libreria e non finisce nell'immagine |
| `jib-maven-plugin` | 3.5.2 → 3.5.3 | Non invia più i refresh token OAuth2 su HTTP in chiaro (#4542) |
| `commons-text` | 1.15.0 fissata in `dependencyManagement` | `liquibase-core` porta la 1.15.0 e, via `opencsv`, la 1.13.1: l'enforcer avvisava della divergenza |
| `cross-spawn` (lockfile) | 7.0.6 → 7.1.2 | Advisory **Critical** in una dipendenza di sviluppo; aggiornamento mirato, diff del lockfile di 3 righe |
| `dependency-check-maven` | 12.1.9 → 12.2.2 | Corregge gli errori di aggiornamento del database NVD che facevano fallire il job (§5) |

**B6 (2026-12-19)** — aggiornamento a JHipster 9.5.0 ([`specs/B6-jhipster-9.5/`](https://github.com/SalvatoreVallone/baseWebApp/blob/main/specs/B6-jhipster-9.5/analisi.md))

| Dipendenza | Da → a | Motivo |
|------------|--------|--------|
| `generator-jhipster`, `jhipster-framework` | 9.4.0 → 9.5.0 | Aggiornamento di JHipster (step B6) |
| Parent `spring-boot-starter-parent` (app, starter, `consumer-check`) | 4.1.3 → **4.2.1** | JHipster 9.5 usa la 4.2.0 e forza `tomcat.version` 11.0.29 (la 4.2.0 porta Tomcat 11.0.27, vulnerabile). La 4.2.1 porta già Tomcat **11.0.30**, Jackson 3.1.9, Hibernate 7.4.18, Liquibase 5.0.5: la proprietà `tomcat.version` del generatore è tolta, perché farebbe scendere Tomcat. **Scostamento di patch da JHipster** (4.2.1 invece di 4.2.0), dello stesso tipo di B2d; alla prossima rigenerazione 9.5.x il generatore rimetterà la proprietà, da togliere di nuovo finché Spring Boot porta un Tomcat più recente |
| `commons-text` | voce in `dependencyManagement` tolta | La regola `DependencyConvergence` dell'enforcer è configurata con `fail=false`: avvisa e non blocca, e senza la voce si risolve comunque la 1.15.0 (dipendenza più vicina, da `liquibase-core`). Con Liquibase 5.0.5 avvisa anche per `commons-collections4` (4.6.0 contro 4.5.0 di `opencsv`), stesso caso |
| Immagine `entrypoint.sh` | `-XX:-UseBASE64Intrinsics` dopo `JAVA_OPTS` | Dal generatore 9.5: mitigazione della CVE-2026-114938 ("Java4Shell") finché il JDK dell'immagine non è corretto; costa solo velocità di Base64 |
| Postgres (dev, Testcontainers, compose di produzione, scenario cloud) | 18.6 → 18.7 | Dal generatore; i file di produzione allineati a mano |

Dependabot ([`.github/dependabot.yml`](../.github/dependabot.yml)) propone gli aggiornamenti ogni
lunedì per `maven` (app e starter), `npm` e `github-actions`, comprese le azioni composite in
`.github/actions/`: un'unica PR per ecosistema con minor e patch, le major in PR singole, con un
limite di PR aperte per ecosistema. **Eccezione (B2d1):** per Spring Boot (`org.springframework.boot:*`),
JHipster (`tech.jhipster:*`) e `generator-jhipster` Dependabot propone solo le patch. Le minor e le
major si fanno insieme, con un aggiornamento di JHipster (step dedicato), perché ogni versione di
JHipster è allineata a una versione di Spring Boot (9.4 → 4.1.x, 9.5 → 4.2.x).

---

### 5.2 Triage degli alert CodeQL (B3b, 2026-11-24)

CodeQL ha iniziato a produrre alert solo dopo il fix di B2c1 (prima il job falliva senza analizzare nulla, vedi la nota
in §5): i **17 alert** su `main` sono quindi la **prima fotografia reale** della base, vecchi quanto
il codice che li genera e non introdotti dagli step recenti. Le query attive sono
`security-extended`, più ampie del set di default: il conteggio include findings a confidenza bassa.

| Query | N° | Esito | Motivo |
|-------|----|-------|--------|
| Insertion of sensitive information into log files (`UserService`) | 1 | **Corretto in B3b** | `LOG.debug` stampava la **reset key**: chi legge i log può reimpostare la password di quell'utente. Rimossa dal messaggio (stessa cosa per la activation key a `:57`) |
| Overly permissive regular expression range (`password-strength-bar.ts`) | 1 | **Corretto in B3b** | I range `$-/`, `:-?`, `{-~` coprivano intervalli ASCII poco evidenti. Caratteri ora enumerati: insieme **identico** (verificato su tutto l'ASCII stampabile), nessun cambio di comportamento |
| Log Injection (`MailService`, `UserService`, `UserResource`, `AuthorityResource`) | 12 | **Da chiudere: mitigato** | `logback-spring.xml` registra `CRLFLogConverter` (JHipster) e i pattern console/file usano `%crlf(%m)`: CR/LF nei messaggi sono neutralizzati. CodeQL non legge la configurazione di logback e segnala i call site |
| Disabled Spring CSRF protection (`SecurityConfiguration`) | 1 | **Da chiudere: corretto by design** | Sessione stateless, JWT nell'header `Authorization` e non in cookie → CSRF non applicabile (§3.3). Il caveat "se si passa ai cookie, riattivare il CSRF" è già documentato |
| Empty password in configuration file (`application-secret-samples.yml`, `grafana/.../datasource.yml`) | 2 | **Da chiudere: non è un segreto** | Il primo è il **template** dei segreti, che mostra le chiavi da valorizzare; il secondo è il datasource Prometheus dello stack di monitoraggio **locale**, dove la password non è usata. Nessuna credenziale reale nel repo |

**Gli alert "da chiudere" vanno dismissati a mano** dall'interfaccia (l'API di code scanning richiede
autenticazione). Motivazioni pronte:

- *Log Injection (12)* — "Mitigato a livello di configurazione: `logback-spring.xml` applica
  `CRLFLogConverter` di JHipster via `%crlf(%m)` su console e file, quindi CR/LF nei valori loggati
  sono neutralizzati. CodeQL non analizza la configurazione di logback. Vedi `docs/sicurezza.md` §5.2."
  → motivo GitHub: *Won't fix* (rischio mitigato altrove).
- *Disabled Spring CSRF (1)* — "Scelta di progetto: autenticazione JWT stateless con token
  nell'header `Authorization`, nessun cookie di sessione, quindi il CSRF non è applicabile. Vedi
  `docs/sicurezza.md` §3.3." → motivo GitHub: *False positive*.
- *Empty password in configuration (2)* — "File di esempio dei segreti e stack di monitoraggio
  locale: nessuna credenziale reale, i valori di produzione arrivano da variabili d'ambiente. Vedi
  `docs/sicurezza.md` §5.2." → motivo GitHub: *Used in tests / non applicabile*.

**Attenuante misurata, non assunta:** in produzione `logging.level.com.basewebapp` è `INFO`
(`config/application-prod.yml`), quindi le `LOG.debug` coinvolte non vengono stampate; in **dev** il
livello è `DEBUG` e lì venivano stampate davvero — motivo per cui le due key sono state rimosse dal
messaggio invece di essere lasciate con un dismiss.

**Segreti nei log (B11).** Le due key restavano nei log di `dev` per altre strade: `User.toString()` con la chiave di
attivazione, il testo delle email scritto da `MailService`, e `LoggingAspect`, che in `dev` scrive argomenti e risultato di
ogni metodo di repository, servizi e controller. Ora:

- `User.toString()` non ha la chiave di attivazione e `MailService` non scrive il testo delle email;
- `LoggingAspect` scrive `***` al posto di un argomento il cui nome contiene `password`, `key`, `token`, `secret` o
  `content` (il testo di un'email), e di un testo restituito da un metodo con un nome così (`createToken`). Di una
  `ResponseEntity` scrive stato e corpo, non gli header: al login contengono il token.

Vale per i log scritti dal codice dell'app (`com.basewebapp`). Con `org.springframework.web` o
`org.springframework.security` a `DEBUG` o `TRACE` Spring scrive l'indirizzo di ogni richiesta, e quello di
`/api/activate?key=` contiene la chiave di attivazione: in produzione quei livelli non si usano, nemmeno per poco.

Il riconoscimento è **per nome**: un segreto in un argomento chiamato `value`, o dentro un oggetto il cui `toString()` lo
stampa, finisce ancora nel log di `dev`. Nel `toString()` di entità e DTO i segreti non si mettono. Lo verifica
`SecretsInLogsIT`, con l'aspetto acceso, su registrazione, attivazione, login, cambio e reset della password.

#### Alert della PR #52 (B9b, 2026-12-28)

Tre alert, nessuna modifica al codice. Si chiudono a mano, con queste motivazioni:

- *User-controlled bypass of sensitive method (2, high)*, `UserService.createUser` e `updateUser` — "La condizione segnalata,
  `userDTO.getAuthorities() != null`, non decide un controllo di accesso. L'endpoint è solo per amministratori
  (`/api/admin/**` e `@PreAuthorize`). Senza ruoli nel corpo, `createUser` crea un utente senza ruoli e `updateUser` lascia
  quelli che ci sono; il controllo sull'ultimo amministratore resta quando si disattiva un account. Vedi `docs/sicurezza.md`
  §5.2." → motivo GitHub: *False positive*.
  Test: `ApiAuthorizationMatrixIT` (accesso), `UserResourceIT.createUserWithoutAuthorities` e
  `updateUserWithoutLanguageAndAuthorities` (ruoli assenti), `UserAccessIT.lastAdminShouldBeKeptOnEveryRoute` (ultimo
  amministratore disattivato senza ruoli nel corpo).
- *Log Injection (1, medium)*, `MailService.sendEmailSync` — "Stesso caso dei 12 già valutati: `%crlf(%m)` in
  `logback-spring.xml` neutralizza CR/LF. Riappare perché B11 ha cambiato quella riga. Vedi `docs/sicurezza.md` §5.2."
  → motivo GitHub: *Won't fix*.

#### Alert aperti su `main` (2026-12-29)

Dodici alert, riletti sul codice di `main`: nessuno richiede una modifica al codice.

| Alert | Esito | Motivo GitHub |
|-------|-------|---------------|
| #46, #47 *User-controlled bypass* (`UserService`) | Falso positivo, motivazione qui sopra | *False positive* |
| #48, #49 (`MailService`), #50 (`UserResource`) *Log Injection* | Mitigato da `%crlf(%m)`, come i 12 già valutati | *Won't fix* |
| #18 *Disabled Spring CSRF* | Corretto by design (§3.3) | *False positive* |
| #16, #17 *Empty password* | Nessun segreto: template e monitoraggio locale | *Used in tests* |
| #2 *Sensitive information into log files*, #15 *Overly permissive regular expression range* | **Residui**: indicano le righe del codice del 2026-10-03, corretto in B3b | *False positive* |
| #41, #42 `login`/`passwd`, CVE-2026-150246 (Trivy) | Immagine base Temurin (B2d2): **non** si chiudono, spariscono con l'immagine corretta | — |

## 6. Raccomandazioni aperte (non ancora implementate)

- **Rate limit distribuito**: quello di B2b (§4.1) è in-memory e per-istanza. Prima di scalare a
  più istanze, replicarlo sul reverse proxy o adottare uno store condiviso.
- **Limite separato per la creazione delegata** *(possibile miglioramento, B9c)*: oggi `POST /api/v1/managed-users` si conta per
  indirizzo insieme a registrazione, reset e cambio password (§4.1), quindi un responsabile che crea molti utenti può bloccare
  le registrazioni di chi è dietro lo stesso NAT, e viceversa. Chi crea è autenticato: si potrebbe contare a parte, per utente.
- **Vulnerabilità accettate nelle dipendenze del generatore** (verificato il 2026-12-06 con
  `generator-jhipster` 9.4.0 e ricontrollato il 2026-12-19 con la 9.5.0 installata, B6: stesse 5
  High/Critical, `simple-git` 3.36.0 e `tar` 7.5.22 invariati; `npm audit` completo 34 prima e dopo). Sono le 5 High/Critical
  residue dell'`npm audit` completo (§5): tutte in dipendenze di **sviluppo** che servono solo a
  eseguire il generatore JHipster, assenti dal bundle del frontend e dall'immagine Docker
  (`npm audit --omit=dev` → 0). Mitigazione comune: eseguire `jhipster` solo su repository e
  blueprint fidati; rivalutare a ogni aggiornamento di JHipster (Dependabot propone solo le patch del generatore, §5.1).
  - **`simple-git` 3.36.0 e `@simple-git/argv-parser`** (Critical, command execution, simple-git
    ≤ 4.0.1): `generator-jhipster` fissa la versione in modo esatto, e anche la 9.5.0 tiene il pin a
    `3.36.0` (`npm view generator-jhipster@9.5.0 dependencies`). L'unico "fix" di `npm audit` è il
    downgrade a `generator-jhipster` 7.9.4, inaccettabile; un override a simple-git 4 su una
    dipendenza che esegue comandi git, senza CI che eserciti il generatore, è peggio dell'advisory,
    che si attiva solo eseguendo il generatore.
  - **`generator-jhipster` e `yeoman-generator`** (High): advisory aggregate, ereditate da
    `simple-git` e dalle altre dipendenze del generatore; non hanno un fix proprio.
  - **`tar` 7.5.22** (High, una ventina di advisory di estrazione: symlink fuori dalla directory,
    header PAX, esaurimento di memoria; quasi tutte corrette solo dalla 8): arriva da `pacote` e
    `node-gyp` tramite `yeoman-environment`. Un `overrides` a `tar` 8.1.3 è stato **provato e
    scartato** (B2d, T5): `jhipster info` e la rigenerazione passano, ma l'installazione di un
    blueprint (lo stesso percorso di `jhipster --blueprints`) fallisce con `TypeError: extract needs
    input or file` in `pacote`, perché la 8 non accetta più `tar.x(opts)` usato come stream.
    `npm audit fix` lo porterebbe solo a 7.5.24, che chiude una sola delle advisory.
- **PII nei log**: il codice generato logga email e login a livello `DEBUG` (`MailService`,
  `UserService`, `UserResource`). In prod il livello è `INFO`, quindi non vengono stampate, ma per un
  consumer che tratta dati sensibili (§7) va deciso se ridurli comunque: toccare quei call site significa divergere
  dal codice generato da JHipster, con attrito a ogni rigenerazione. Emerso dal triage §5.2.
- **Rotazione/scadenza token**: dallo step B9 un account disattivato perde l'accesso subito (§4.2), ma il
  cambio della password non invalida i token già emessi; valutare refresh token e TTL più corto per i client sensibili.
- **TLS end-to-end** *(configurato in B4, verificato solo in CI; reale in B4a)*. Target server:
  HTTPS terminato da Caddy con certificato ACME (staging per le prove, produzione per l'uso) e
  redirect da HTTP; Caddy → app e app → Postgres viaggiano in chiaro sulla rete interna del compose,
  non esposta. Target cloud: TLS del front end di Google; app → Neon con TLS (`sslmode=require`
  provato in CI con `pg_stat_ssl`; `verify-full` da provare in B4a). HSTS (1 anno, senza preload)
  arriva solo se l'app vede HTTPS, cioè con `forward-headers-strategy: native`. Aperto fino a B4a:
  certificato reale di Let's Encrypt, HSTS e CSP osservati su istanza pubblica.
- **Secret management** *(configurato in B4)*: in prod solo variabili d'ambiente — `.env` sulla VM
  (fuori da git, `chmod 600`, modello `.env.example` con soli segnaposto) e Secret Manager su Cloud
  Run ([`deploy.md`](deploy.md) §1 e §3). Il segreto JWT non ha default: senza valore l'app non
  parte (provato in CI). Mai `application-secret*.yml` con valori reali, né il profilo
  `secret-samples` in prod. Aperto fino a B4a: Secret Manager provato su un servizio reale.
- **Forward headers** *(chiuso in configurazione in B4, verificato in CI)*: vedi §4.1, limite 2.
  Aperto fino a B4a: chiave del rate limit osservata da due reti reali, IPv6 sul server, proxy fidati
  su Cloud Run.

---

## 7. Dati sensibili (per i consumer che li trattano)

Controlli **aggiuntivi** che un consumer deve implementare quando tratta dati personali o sensibili
(non sono nella base generica):

- **Isolamento per utente**: ogni query di dominio filtrata sull'utente proprietario; test di
  accesso negato cross-utente. Prerequisito prima di usare l'AI sui dati degli utenti.
- **Revoca dell'accesso** (B9): togliere un ruolo o disattivare l'account ha effetto dalla richiesta
  successiva (§4.2). I dati già scaricati dal client non si revocano.
- **Accesso con Google** (B13): chi lo accende cita Google nella propria informativa. L'app conserva l'identificatore di
  Google (`sub`) e la data del collegamento e, per un utente nuovo, email, nome e cognome. Con l'utente si cancella tutto.
- **Minimizzazione**: raccogliere solo i dati necessari; niente PII né segreti nei log.
- **Cifratura at-rest** dei dati sensibili dove previsto; cifratura in transito (TLS).
- **Audit degli accessi** ai dati sensibili (chi, cosa, quando).
- **Data retention / cancellazione** (GDPR art. 17) e base giuridica del trattamento; per le
  categorie particolari (art. 9: salute, biometria, ...) obblighi rafforzati.
- **Domini regolati** (es. sanità, finanza): nessuna funzionalità che ricada nella regolamentazione
  senza le verifiche che essa richiede.
- **Livelli di log a runtime** (B4d): l'endpoint `loggers` resta **chiuso** (default di prod).
  Riesporlo per usare la pagina Logs può portare dati personali nei log (§4, *Endpoint
  dell'actuator*): si fa solo accettando il rischio per iscritto, con la retention dei log
  adeguata.

---

## 8. Checklist ricorrente (gate Definition of Done)

Da verificare a **ogni** step (vedi [`sviluppo-autonomo.md`](sviluppo-autonomo.md) §4):

- [ ] Nessuna query nativa/concatenata non parametrizzata introdotta.
- [ ] Ogni nuovo endpoint ha access control esplicito (matcher, `ApiAuthorizationCustomizer` o
      `@PreAuthorize`); default `ROLE_ADMIN` su `/api/**` e `/api/v1/admin/**`, autenticato sul resto
      di `/api/v1/**`.
- [ ] `SecurityRulesTest` verde: corpi validati, `@PreAuthorize` su tutti gli endpoint del controller o su
      nessuno, niente SQL grezzo, niente cookie (§3, B12) fuori da `ExternalLoginCookie` (§3.3, B13).
- [ ] Endpoint con `Sort`/`Pageable` aperto a non admin: elenco ammesso delle proprietà (§3.1).
- [ ] Test della matrice degli accessi verde; ogni endpoint con accesso diverso dal default (aperto
      con un customizer o chiuso con `@PreAuthorize`) è dichiarato fra le eccezioni della sottoclasse
      di `AbstractApiAuthorizationMatrixIT` (B7).
- [ ] Ogni entità del JDL ha `@EntityAuthority(ROLE_ADMIN)` (`JdlEntityAuthorityTest` verde, B7).
- [ ] Nessuna decisione presa sul claim `auth` del token; chi modifica utenti o ruoli fuori da
      `UserService` svuota la cache `userAccess` e non toglie l'ultimo admin (§4.2, B9).
- [ ] Ogni permesso nuovo è richiesto da una regola e dichiarato nella matrice con `AccessRule.withPermission`; un ruolo è
      amministratore solo secondo `AppRole.isAdministrator()` (§4.3, B9b).
- [ ] Ogni nuova operazione su utenti aperta a non amministratori passa da `ManagedUserService`: controllo sotto lock, `404` uguale per chi
      non esiste e chi non è gestibile (§4.4, B9c).
- [ ] Nessun `innerHTML` / `bypassSecurityTrust` alimentato da input utente: `npm run lint` verde senza
      `eslint-disable` nuovi non motivati (§3.2).
- [ ] Nessun segreto committato (chiavi, password, token).
- [ ] Nessun account con una password nota attivo in produzione: un account nuovo caricato da un changelog non è coperto da
      `DefaultAccountsGuard`, che controlla solo `admin` e `user` (§4.2, B10).
- [ ] `npm audit` di produzione senza High/Critical (gate bloccante in CI) e Trivy sull'immagine della
      PR senza CRITICAL/HIGH con fix (gate bloccante in CI); `npm audit` completo e dependency-check
      (informativi) senza High/Critical **nuove** rispetto a quelle accettate in §6.
- [ ] Se si introduce auth via cookie → CSRF riattivato.
- [ ] Per dati sensibili: isolamento per-utente verificato con test.
