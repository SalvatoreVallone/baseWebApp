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
| A01 Broken Access Control | ✅ buono | `/api/**` default `authenticated()`; admin via `hasAuthority(ADMIN)`; endpoint pubblici solo con matcher esplicito; `@PreAuthorize` sui resource sensibili. Isolamento per-utente: responsabilità del dominio (vedi §7). |
| A02 Cryptographic Failures | ✅/⚠️ | Password con BCrypt; JWT firmato. TLS: demandato al reverse proxy/host (HSTS ora forzato, §4). Cifratura at-rest dati sensibili: a carico del consumer. |
| A03 Injection (SQLi/XSS) | ✅ buono | Solo Spring Data JPA parametrizzato (nessuna query nativa/concatenata). XSS: API JSON + auto-escaping Angular + CSP. Vedi §3. |
| A04 Insecure Design | ✅ | Stateless, separazione ruoli, principio del minimo privilegio sugli endpoint. |
| A05 Security Misconfiguration | ⚠️→✅ | Hardening B2: CSP prod più stretta, HSTS, esposizione actuator minima, prometheus non pubblico (§4). |
| A06 Vulnerable Components | ⚠️ gestito | Scansione dipendenze aggiunta (OWASP dependency-check + `npm audit` + CI, §5). Da eseguire con continuità. |
| A07 Auth Failures | ✅ | JWT, BCrypt e, dallo step B2b, **rate limit sui tentativi di autenticazione** (§4.1). Lockout permanente dell'account: volutamente non implementato (è a sua volta un vettore di DoS sugli utenti). |
| A08 Integrity Failures | ✅ | Dipendenze da repository ufficiali; lockfile npm; `enforce-dependencyConvergence` nel pom. |
| A09 Logging/Monitoring | ✅/⚠️ | Logging strutturato disponibile; audit degli accessi di dominio a carico del consumer (§7). |
| A10 SSRF | ✅ n/a | La base non effettua fetch verso URL forniti dall'utente. Attenzione negli adapter dello starter AI/ML (B3). |

---

## 3. Dettaglio injection / XSS / CSRF (verifica richiesta)

### 3.1 SQL injection — nessun rischio nella base
Tutto l'accesso dati è via **Spring Data JPA** (metodi derivati, binding dei parametri). Nessuna
`@Query` custom, nessuna query **nativa**, nessuna concatenazione di stringhe in SQL/JPQL.
**Regola per il futuro:** se serve una query custom, usare sempre parametri (`:param` / `@Param`),
mai concatenazione di input.

### 3.2 XSS — baseline buona
- Il backend espone **JSON**, non HTML templato.
- Angular applica **auto-escaping** contestuale; evitare `bypassSecurityTrust*`.
- Due `innerHTML` interni a JHipster (alert e direttiva i18n) sono alimentati da stringhe
  **controllate dallo sviluppatore** (messaggi/traduzioni), non da input utente → rischio basso.
  Non introdurne di nuovi legati a input utente.
- **CSP** attiva; in prod è stata irrigidita (§4.1).

### 3.3 CSRF — corretto by-design
`csrf.disable()` è appropriato **perché** l'autenticazione è JWT **stateless** con token in
`localStorage`, inviato come header `Authorization: Bearer` solo a URL same-origin
(`auth.interceptor.ts`). Il browser non invia il token automaticamente cross-site → CSRF non
applicabile.
> ⚠️ **Se** si passa ad auth basata su cookie, il CSRF **va riattivato** (token CSRF + `SameSite`).

---

## 4. Hardening applicati (B2, B2b)

| Area | Modifica | File |
|------|----------|------|
| HSTS | `Strict-Transport-Security` esplicito (1 anno, includeSubDomains); attivo su HTTPS | `config/SecurityConfiguration.java` |
| CSP prod | Rimossi `'unsafe-eval'` e allowlist `storage.googleapis.com` da `script-src`; aggiunti `object-src 'none'`, `base-uri 'self'`, `form-action 'self'`, `frame-ancestors 'self'` | `config/application-prod.yml` (`jhipster.security.content-security-policy`) |
| Actuator | In prod esposti solo `health,info,prometheus,metrics` (niente `env`/`configprops`/`liquibase`/`threaddump`) | `config/application-prod.yml` |
| Metriche | `/management/prometheus` non più pubblico: ricade sotto ADMIN | `config/SecurityConfiguration.java` |
| Dipendenze | Profilo Maven `security` (OWASP dependency-check) + script `npm audit` + workflow CI | `pom.xml`, `package.json`, `.github/workflows/security.yml` |
| Brute-force login *(B2b)* | Rate limit dei tentativi di autenticazione falliti per client: oltre soglia `429` con `Retry-After` | `security/LoginRateLimiter.java`, `web/filter/LoginRateLimitFilter.java` (§4.1) |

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
| `paths` | `/api/authenticate` | — | Percorsi POST protetti (es. aggiungere `/api/account/reset-password/init`) |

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


## 5. Scansione delle dipendenze

```bash
# Frontend: fallisce su vulnerabilità High/Critical
npm run security:audit:frontend          # = npm audit --omit=dev --audit-level=high

# Backend: OWASP dependency-check (primo run lento; una NVD_API_KEY velocizza molto)
NVD_API_KEY=... ./mvnw -Psecurity org.owasp:dependency-check-maven:check
# report in target/dependency-check-report.html
```

In **CI** ([`.github/workflows/security.yml`](../.github/workflows/security.yml)): `npm audit`,
dependency-check (con `secrets.NVD_API_KEY` se configurata) e **CodeQL** (query
`security-extended` per Java e TypeScript) su push/PR e con schedulazione settimanale.

Dallo step **B2c** c'è anche un job `npm audit` **completo** (incluse le dipendenze di sviluppo),
**informativo e non bloccante**: le dipendenze di sviluppo non vengono distribuite, ma girano sulle
macchine degli sviluppatori e sui runner, quindi le loro vulnerabilità vanno almeno viste. Il gate
che blocca resta quello sulle dipendenze di **produzione**.

Sempre da B2c i test del progetto vengono eseguiti in CI
([`ci.yml`](../.github/workflows/ci.yml)): prima nessuna automazione li eseguiva, e i test di
integrazione (che richiedono Docker) non girando né in locale né in CI non verificavano nulla.

### 5.1 Aggiornamenti applicati in B2c (2026-11-03)

| Dipendenza | Da → a | Motivo |
|------------|--------|--------|
| `@angular/*` (runtime) | 22.1.6 → 22.2.4 | Due advisory **High** di DoS su `@angular/router` (GHSA-ff3f-86qr-9cv3, GHSA-62vg-58rm-qff7), sfruttabili solo in SSR — non usato qui, ma il range vulnerabile era dichiarato |
| `@angular/build`, `@angular/cli` | 22.1.8 → 22.2.5 | Allineamento al runtime e, di conseguenza, `zod` 4.4.3 → 4.6.6: advisory **High** di esaurimento memoria (GHSA-mrhx-c7xc-m3w5), transitiva via `@angular/forms` |
| `concurrently` | 10.0.5 → 10.0.6 | Advisory **Critical** di command injection via `shell-quote` (dipendenza di sviluppo) |

Esito: `npm audit --omit=dev --audit-level=high` → **0 vulnerabilità**.

> **Nota (B2c1):** fino al 2026-11-03 il job CodeQL `javascript-typescript` **falliva in ogni run**
> di questo workflow — l'input era scritto `language` invece di `languages`, veniva quindi ignorato,
> e il job autorilevava anche Java/Kotlin fallendo senza build (exit 32). Nessuno se n'era accorto
> perché i run rossi non bloccavano niente. Corretto, con `build-mode` esplicito per linguaggio e
> `codeql-action` aggiornata a v4 (la v3 è in deprecazione da dicembre 2026).

> Per abilitare dependency-check veloce: creare una NVD API key gratuita
> (<https://nvd.nist.gov/developers/request-an-api-key>) e aggiungerla come secret `NVD_API_KEY`.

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

## 6. Raccomandazioni aperte (non ancora implementate)

- **Rate limit distribuito**: quello di B2b (§4.1) è in-memory e per-istanza. Prima di scalare a
  più istanze, replicarlo sul reverse proxy o adottare uno store condiviso.
- **`generator-jhipster` → `simple-git` / `yeoman-generator`** (dipendenze di **sviluppo**, senza
  fix a monte): advisory Critical/High di command execution su `simple-git` ≤ 4.0.1, che
  `generator-jhipster` 9.4.0 (l'ultima disponibile) pinna a `3.36.0`. L'unico "fix" proposto da
  `npm audit` è il downgrade a `generator-jhipster` 6.10.5, inaccettabile. Non riguarda il runtime
  né l'immagine Docker: si attiva solo eseguendo il generatore. Mitigazione: eseguire
  `jhipster` solo su repository fidati; rivalutare alla prossima release del generatore.
- **PII nei log**: il codice generato logga email e login a livello `DEBUG` (`MailService`,
  `UserService`, `UserResource`). In prod il livello è `INFO`, quindi non vengono stampate, ma per un
  consumer che tratta dati sensibili (§7) va deciso se ridurli comunque: toccare quei call site significa divergere
  dal codice generato da JHipster, con attrito a ogni rigenerazione. Emerso dal triage §5.2.
- **Rotazione/scadenza token**: valutare refresh token e TTL più corto per i client sensibili.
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
- **Minimizzazione**: raccogliere solo i dati necessari; niente PII né segreti nei log.
- **Cifratura at-rest** dei dati sensibili dove previsto; cifratura in transito (TLS).
- **Audit degli accessi** ai dati sensibili (chi, cosa, quando).
- **Data retention / cancellazione** (GDPR art. 17) e base giuridica del trattamento; per le
  categorie particolari (art. 9: salute, biometria, ...) obblighi rafforzati.
- **Domini regolati** (es. sanità, finanza): nessuna funzionalità che ricada nella regolamentazione
  senza le verifiche che essa richiede.

---

## 8. Checklist ricorrente (gate Definition of Done)

Da verificare a **ogni** step (vedi [`sviluppo-autonomo.md`](sviluppo-autonomo.md) §4):

- [ ] Nessuna query nativa/concatenata non parametrizzata introdotta.
- [ ] Ogni nuovo endpoint ha access control esplicito (matcher o `@PreAuthorize`); default autenticato.
- [ ] Nessun `innerHTML` / `bypassSecurityTrust` alimentato da input utente.
- [ ] Nessun segreto committato (chiavi, password, token).
- [ ] `npm audit` e dependency-check senza vulnerabilità High/Critical nuove.
- [ ] Se si introduce auth via cookie → CSRF riattivato.
- [ ] Per dati sensibili: isolamento per-utente verificato con test.
