# B4 — Deploy costo-zero

**Stato:** bozza · **Ambito:** framework · **Autore:** analista · **Data:** 2026-12-05

## Contesto e obiettivo

Passo 3 di `docs/sviluppo-autonomo.md` §2.1 e riga B4 di `docs/piattaforma-base.md` §4. La base **non
è mai stata in produzione**: gli hardening di B2/B2b (CSP prod, HSTS, actuator ristretto, rate limit
del login) compilano e sono testati a fette, ma la nota di verifica di `docs/sicurezza.md` §4 dice
che header e SPA con la CSP stretta vanno confermati **su istanza avviata**. Tre raccomandazioni di
`sicurezza.md` §6 dipendono dal deploy: TLS fino al reverse proxy, gestione dei segreti,
`server.forward-headers-strategy` per il rate limit dietro proxy (anche §4.1, limite noto 2).

**Obiettivo:** una ricetta di deploy ripetibile e a costo zero (immagine pubblicata da CI, compose di
produzione con reverse proxy TLS, configurazione prod completa, `docs/deploy.md`), provata prima in CI
senza account e poi su **un'istanza reale**, con gli esiti scritti in `sicurezza.md`.

Il lavoro è diviso in tre blocchi, perché hanno prerequisiti diversi:

- **(a) Senza account** — tutto ciò che il coder fa e verifica da solo, in questo repository e in CI.
- **(b) Azioni dell'utente** — account, carta, segreti, dominio: nessun agente può farle.
- **(c) Verifica su istanza reale** — dopo (a) e (b).

Vincolo d'ambiente (§2.3 di `sviluppo-autonomo.md`): Docker non c'è nella sessione cloud né sulla
macchina locale, quindi **immagine e compose si verificano solo in CI** (il runner GitHub ha Docker).

## Stato attuale (verificato nel codice il 2026-12-05)

| Tema | Stato | Dove |
|------|-------|------|
| Build dell'immagine | **Jib** (nessun Dockerfile): base `eclipse-temurin:25-jre-noble`, `user 1000`, porta 8080, entrypoint `src/main/docker/jib/entrypoint.sh`, immagine `basewebapp:latest`. Architettura fissata a **`amd64`** (`jib-maven-plugin.architecture`): **un'immagine così non gira su una VM ARM** (es. Oracle Ampere A1) | `pom.xml` (righe ~45 e ~612), `src/main/docker/jib/` |
| Versione Java | `java.version` 21 nel pom e in CI; l'immagine usa una JRE 25. Funziona (bytecode 21 su JRE 25), ma la documentazione parla di Java 25: disallineamento da annotare, non da risolvere qui | `pom.xml`, `.github/workflows/ci.yml` |
| Entrypoint | Legge `JAVA_OPTS`; supporta `*_FILE` solo per datasource e Liquibase, **non** per il segreto JWT | `src/main/docker/jib/entrypoint.sh` |
| Compose esistenti | Solo di sviluppo (`app.yml`: profili `prod,api-docs,secret-samples`, Postgres `trust` senza password, `_JAVA_OPTIONS=-Xmx512m -Xms256m`). Nessun reverse proxy, nessun compose di produzione | `src/main/docker/app.yml`, `postgresql.yml` |
| Profilo prod | Postgres `localhost`, Liquibase `contexts: prod`, mail `localhost:25`, `jhipster.mail.base-url` segnaposto, CSP stretta, actuator `health,info,prometheus,metrics`. **Manca `server.forward-headers-strategy`** (c'è solo in `application-dev.yml`: `native`) | `src/main/resources/config/application-prod.yml` |
| Segreti | JWT: `jhipster.security.authentication.jwt.base64-secret` letto con `@Value` **senza default** → senza valore l'app non parte (fail-fast già presente). Il valore di esempio sta in `application-secret-samples.yml`, profilo che in prod **non** va attivato | `config/SecurityJwtConfiguration.java`, `application-secret-samples.yml` |
| Variabili d'ambiente | Binding rilassato di Spring: `SPRING_DATASOURCE_URL/USERNAME/PASSWORD`, `JHIPSTER_SECURITY_AUTHENTICATION_JWT_BASE64_SECRET`, `CORS_ALLOWED_ORIGINS`, `CORS_ALLOWED_ORIGIN_PATTERNS`, `LOGIN_RATE_LIMIT_*`, `SPRING_MAIL_*`, `JHIPSTER_MAIL_BASE_URL`. Nessun elenco documentato | `application-prod.yml`, `application.yml` |
| Liquibase in prod | Gira all'avvio (`contexts: prod`). Il changelog iniziale carica **sempre** gli utenti `admin`/`admin` e `user`/`user` (`loadData` senza contesto): su un'istanza pubblica sono credenziali note | `config/liquibase/changelog/00000000000000_initial_schema.xml`, `data/user.csv` |
| Health/actuator | `/management/health`, `/health/**`, `/info` pubblici; dettagli solo ad ADMIN; probe liveness/readiness attive (readiness include `db`); `/management/prometheus` sotto ADMIN | `SecurityConfiguration.java`, `application.yml` |
| HSTS | Spring Security lo scrive **solo se la richiesta è sicura** (`request.isSecure()`). Dietro un proxy che termina TLS, la richiesta arriva in HTTP: senza `forward-headers-strategy` che legga `X-Forwarded-Proto`, **HSTS non viene emesso** | `SecurityConfiguration.java` riga ~70 |
| IP del client nel rate limit | `LoginRateLimitFilter` usa `request.getRemoteAddr()`: dietro proxy, senza `forward-headers-strategy`, è l'IP del proxy per tutti | `web/filter/LoginRateLimitFilter.java` riga ~109 |
| Docker Compose di Spring | `spring.docker.compose.enabled: true` in `application.yml`, ma la dipendenza sta nel profilo Maven `docker-compose` (`activeByDefault`), che si disattiva quando si passa `-Pprod` | `application.yml`, `pom.xml` |
| Memoria | Nessuna misura reale. `piattaforma-base.md` §6 stima ~420 MB per la JVM (~105 MB native): **stima, non misura** | |
| CI | `ci.yml` (test) e `security.yml`; nessun workflow pubblica immagini; `permissions: contents: read` | `.github/workflows/` |

## Confronto delle opzioni di hosting

> **Avvertenza:** i limiti dei free tier cambiano spesso e senza preavviso. Quanto segue riflette ciò
> che risulta all'analista fino a metà 2026; ogni cifra va **riverificata sulla pagina ufficiale del
> provider al momento della scelta**. Dove non c'è certezza è scritto "da verificare".

| | **A. Oracle Cloud Always Free** (VM Ampere A1 + Compose) | **B. Google Cloud Run + Postgres gestito free** (Neon o Supabase) | **C. Render** (web service free + Postgres free) | **D. Koyeb** (istanza free) |
|---|---|---|---|---|
| Modello | VM Linux ARM, sempre accesa; app, Postgres e reverse proxy in Docker Compose | Container serverless, scale-to-zero; DB su un altro provider | PaaS da immagine; DB del provider | PaaS da immagine, scale-to-zero |
| RAM per la JVM | Ampia: la quota Ampere A1 è stata per anni di 4 OCPU e 24 GB complessivi (da verificare) | Configurabile per servizio; la quota gratuita è in vCPU-secondi e GiB-secondi al mese (valori da verificare) | 512 MB sul piano free (da verificare): al limite per una JVM Spring Boot + Hibernate + Liquibase | Istanza free piccola (RAM da verificare, nell'ordine di 512 MB): stesso problema di C |
| Avvio a freddo | No (sempre accesa) | Sì: ogni scale-to-zero riparte la JVM + connessione al DB; tempo **da misurare** (JVM con Liquibase: secondi, non millisecondi). Il native ridurrebbe il problema | Sì: il servizio free si sospende dopo un periodo di inattività (circa 15 minuti, da verificare) | Sì, con scale-to-zero (soglie da verificare) |
| Database | Postgres nel compose (nessuna scadenza, backup a carico nostro). Oracle non offre un Postgres gestito gratuito (da verificare) | Neon free: storage piccolo (circa 0,5 GB per progetto, da verificare), compute che si sospende. Supabase free: circa 500 MB, progetti messi in pausa dopo inattività (da verificare) | Postgres free **a scadenza** (in passato 30 giorni, poi va ricreato o pagato: da verificare) | Postgres free con limiti di ore di compute (da verificare) |
| Carta di credito | **Sì**, per la verifica dell'identità | **Sì** (account di fatturazione Google Cloud); Neon/Supabase free di norma no (da verificare) | Di norma no per il free (da verificare) | Da verificare |
| Rischi specifici | Capacità A1 spesso esaurita nelle region più richieste; **recupero delle istanze Always Free inattive** (soglie di utilizzo da verificare); OS, patch, firewall e backup sono a nostro carico | Più istanze → la soglia del rate limit in memoria si moltiplica (§4.1, limite 1) e lo stato si perde a ogni scale-to-zero; proxy di Google non nelle reti fidate di Tomcat → serve configurare `internal-proxies`; due provider da gestire | DB che scade: inadatto a una base "in produzione"; OOM probabile con la JVM | RAM e DB limitati; condizioni del free tier meno stabili nel tempo (da verificare) |
| Coerenza con le decisioni | Alta: `piattaforma-base.md` §1 e §6 indicano "Oracle Always Free" e "Docker Compose — singola VM in prod"; singola istanza = rate limit in memoria corretto | Media: richiede quasi certamente GraalVM native per avvio e memoria | Bassa | Bassa |

**Esclusa a priori: Fly.io.** Dall'autunno 2024 non risulta più un piano gratuito per i nuovi account
(solo consumo a pagamento, con carta): non è costo-zero. Da riverificare solo se l'utente ha un
vecchio piano "hobby" ancora attivo.

### Raccomandazione: A — Oracle Cloud Always Free, VM Ampere A1 con Docker Compose

- È l'unica opzione senza avvio a freddo e con RAM sufficiente per la **JVM così com'è**: GraalVM
  native resta un'ottimizzazione, non un prerequisito.
- Singola istanza sempre accesa: il rate limit in memoria di B2b funziona come progettato (§4.1).
- Il database non scade; il compose è lo stesso modello già usato in sviluppo.
- Reverse proxy **Caddy** con certificati Let's Encrypt automatici: TLS e redirect HTTP→HTTPS senza
  cron di rinnovo.

Costi nascosti da accettare: carta di credito, gestione della VM (aggiornamenti, firewall, backup),
immagine **multi-architettura** (ARM64), rischio di recupero dell'istanza se resta inattiva.

**Alternativa di riserva:** B (Cloud Run + Neon), se l'utente non vuole gestire una VM o non trova
capacità A1. La configurazione di questa spec la rende possibile senza riscritture (datasource da
variabili d'ambiente, `internal-proxies` configurabile), ma richiederebbe una spec separata per
GraalVM native e la verifica del rate limit con più istanze.

## Requisiti

### (a) Senza account — coder, verificabile in CI

- R1 — **Immagine multi-architettura**: Jib produce l'immagine per `linux/amd64` e `linux/arm64`
  (la base `eclipse-temurin` è multi-arch; Jib non esegue comandi nel container, quindi non serve
  emulazione). Nome e tag dell'immagine passabili da riga di comando; il default locale resta
  `basewebapp:latest`. L'immagine si builda con `-Pprod` (frontend di produzione incluso, profilo
  Maven `docker-compose` e devtools esclusi).
- R2 — **Configurazione prod per il proxy**: `application-prod.yml` imposta
  `server.forward-headers-strategy: native`, così Tomcat (`RemoteIpValve`) legge `X-Forwarded-For` e
  `X-Forwarded-Proto` **solo** se la connessione arriva da un proxy fidato (default di Tomcat: reti
  private e loopback). Le reti fidate sono sovrascrivibili via variabile d'ambiente
  (`server.tomcat.remoteip.internal-proxies`) per i provider con proxy su IP pubblici.
- R3 — **Configurazione prod da ambiente, documentata**: mail (`spring.mail.*`,
  `jhipster.mail.base-url`, `jhipster.mail.from`) e datasource leggibili da variabili d'ambiente, con
  commenti in `application-prod.yml`; nessun valore reale nel repository.
- R4 — **Compose di produzione** in `src/main/docker/prod/`: servizi `caddy` (unico con porte
  pubbliche 80/443), `app` (immagine da registry con tag fissato, profilo solo `prod`, niente
  `secret-samples` né `api-docs`), `postgresql` (password obbligatoria, volume persistente, nessuna
  porta pubblicata). Healthcheck su `/management/health`. Limite di memoria del container e
  `JAVA_OPTS` coerenti (es. `-XX:MaxRAMPercentage`), valori motivati dalla misura di R7.
  `Caddyfile` con indirizzo del sito da variabile, redirect HTTP→HTTPS, `X-Forwarded-For`
  **sovrascritto** con l'IP del client reale (non accodato a quello inviato dal client).
- R5 — **Segreti**: `src/main/docker/prod/.env.example` con soli segnaposto e istruzioni per generarli
  (es. `openssl rand -base64 64` per il JWT); `.env` escluso da git. In prod i segreti stanno nel file
  `.env` sulla VM (permessi `600`) e nei secret di GitHub, mai nel repository.
- R6 — **Smoke test riusabile**: uno script (`src/main/docker/prod/smoke-test.sh <url-base>`) che
  controlla header (CSP uguale a quella di `application-prod.yml`, HSTS, redirect HTTP→HTTPS se
  richiesto), `/management/health`, endpoint di management protetti, rate limit (429 con
  `Retry-After` al 6° tentativo fallito), resistenza allo spoofing di `X-Forwarded-For`, e
  opzionalmente il rifiuto delle credenziali di default. Lo stesso script si usa in CI e sull'istanza
  reale.
- R7 — **Workflow di CI per l'immagine** (`.github/workflows/image.yml`):
  - su **pull request**: build dell'immagine senza push e senza segreti, avvio del compose di
    produzione sul runner con Caddy in TLS interno (`localhost`), esecuzione dello smoke test, prova
    di fail-fast senza segreto JWT, misura della memoria del container (`docker stats`) riportata nel
    riepilogo del job;
  - su **`main`**, solo dopo che `ci` è verde sullo stesso commit: build e push multi-arch su GHCR
    con `GITHUB_TOKEN` (`packages: write` **solo** in quel job), tag `sha-<7 caratteri>` e `main`;
    verifica del manifest (amd64 + arm64).
- R8 — **`docs/deploy.md`**: prerequisiti, scelta del provider (sintesi di questa analisi con la data
  di verifica dei limiti), preparazione della VM (Docker, firewall del provider **e** del sistema
  operativo), tabella delle variabili d'ambiente (obbligatoria/facoltativa, default, segreto sì/no),
  primo avvio con messa in sicurezza degli account di default, aggiornamento (pull di un tag
  `sha-…`), rollback (tag precedente), backup e ripristino del database, smoke test. Indicizzato in
  `.claude/skills/leggi-docs/indice.md`.

### (b) Azioni dell'utente — prerequisiti di (c)

- R9 — Elencate in `tasks.md` (sezione *Azioni dell'utente*) e descritte passo per passo in
  `docs/deploy.md`: account del provider, VM, firewall, dominio/DNS, visibilità del pacchetto GHCR,
  segreti, primo avvio.

### (c) Verifica su istanza reale

- R10 — Smoke test di R6 eseguito sull'URL pubblico, più i controlli che richiedono un browser o una
  seconda rete (vedi AC).
- R11 — Esiti scritti in `docs/sicurezza.md`: nota di verifica di §4 sostituita con data ed esito,
  limite 2 di §4.1 aggiornato, raccomandazioni di §6 su TLS, segreti e forward headers chiuse o
  riformulate; decisione di deploy aggiornata in `piattaforma-base.md` §1 e §4.

## Fuori ambito

- **GraalVM native**: con l'opzione A la RAM non è un vincolo. Se l'utente lo vuole comunque, diventa
  uno step separato (B4c): richiede il blueprint/AOT di JHipster, hint di riflessione per Hibernate,
  Liquibase ed Ehcache, una CI più lenta, e va valutato sul consumo misurato in R7.
- Rate limit distribuito / più istanze (`sicurezza.md` §6, prima voce): resta aperto, la ricetta è a
  singola istanza.
- Deploy dei servizi ML (FastAPI/PyTorch): fuori dal percorso always-on (`piattaforma-base.md` §6).
- Monitoraggio e alerting (Prometheus/Grafana in prod), log centralizzati.
- Allineamento `java.version` 21 → 25.
- Pubblicazione dello starter (B4b).
- Deploy automatico sulla VM, **salvo** decisione dell'utente (domanda aperta 4): in quel caso si
  aggiunge il task condizionale T11.

## Criteri di accettazione

### (a) Senza account — verificati in CI

- **AC1** — Dato un merge su `main` con il workflow `ci` verde sullo stesso commit, quando gira il
  job di pubblicazione di `image.yml`, allora in GHCR esiste `ghcr.io/<owner>/basewebapp:sha-<7>` (e
  `:main`) e l'ispezione del manifest nel job elenca sia `linux/amd64` sia `linux/arm64`. Se `ci` è
  rosso, il job di pubblicazione non parte.
- **AC2** — Data una pull request, quando gira `image.yml`, allora l'immagine viene costruita **senza**
  push e senza segreti, e l'elenco di `/app/libs` nell'immagine non contiene
  `spring-boot-devtools` né `spring-boot-docker-compose`.
- **AC3** — Dato il backend avviato con `server.forward-headers-strategy=native` (test di
  integrazione con server reale su porta casuale), quando arrivano tentativi di login falliti da un
  proxy fidato (loopback) con `X-Forwarded-For` diversi, allora il 429 scatta per IP inoltrato e non
  per l'indirizzo del proxy; e quando la stessa richiesta porta `X-Forwarded-Proto: https`, la
  risposta contiene `Strict-Transport-Security`. Con `internal-proxies` che non include il loopback,
  `X-Forwarded-For` viene ignorato.
- **AC4** — Dato il compose di produzione avviato sul runner CI con Caddy in TLS interno, quando gira
  lo smoke test, allora: `Content-Security-Policy` è identica a quella di `application-prod.yml`;
  `Strict-Transport-Security` vale `max-age=31536000 ; includeSubDomains`; `/management/health`
  risponde 200 con `"status":"UP"` e senza dettagli; `/management/prometheus` senza token risponde
  401; il 6° login fallito risponde 429 con `Retry-After` e corpo `application/problem+json`; inviando
  a ogni tentativo un `X-Forwarded-For` diverso e inventato, il 6° risponde comunque 429.
- **AC5** — Dato il compose di produzione **senza** `JHIPSTER_SECURITY_AUTHENTICATION_JWT_BASE64_SECRET`,
  quando si avvia `app`, allora il container termina con errore entro il timeout del job e il log
  nomina la proprietà mancante, senza stamparne alcun valore.
- **AC6** — Nel repository: `src/main/docker/prod/.env.example` contiene solo segnaposto; `.env` è
  in `.gitignore`; il compose di produzione non attiva i profili `secret-samples` né `api-docs`;
  nessun file sotto `src/main/docker/prod/` contiene password, token o segreti reali (verifica con
  grep riportata nel task).
- **AC7** — Nel compose di produzione solo `caddy` ha `ports` (80, 443); `app` e `postgresql` no.
  Verificato da `docker compose config` nel job di CI.
- **AC8** — `docs/deploy.md` esiste, è indicizzato in `.claude/skills/leggi-docs/indice.md` e
  contiene le sezioni di R8; ogni variabile d'ambiente letta da `application-prod.yml` e dal compose
  di produzione compare nella tabella delle variabili.
- **AC9** — Il riepilogo del job di smoke test riporta la memoria del container `app` misurata dopo
  l'avvio e dopo lo smoke test; il limite di memoria e `JAVA_OPTS` del compose di produzione sono
  motivati da quel numero in `docs/deploy.md`.

### (c) Su istanza reale — dopo le azioni dell'utente

- **AC10** — Data l'istanza pubblica, quando si esegue `curl -sI https://<dominio>/` **senza** `-k`,
  allora il certificato è valido, la risposta è 200 e contiene CSP e HSTS come in AC4; `http://<dominio>/`
  reindirizza a `https://`.
- **AC11** — Dato un browser sull'istanza pubblica, quando l'utente carica la SPA, fa login come
  amministratore e apre le pagine di amministrazione (utenti, metriche, health, configurazione,
  log), allora la console non mostra violazioni CSP e le pagine funzionano. *Verifica dell'utente*
  (richiede un browser), riportata nel task T9.
- **AC12** — Data l'istanza pubblica, quando un client fa 5 login falliti, allora il 6° riceve 429
  con `Retry-After`; nello stesso momento un login fallito da **un'altra rete** (es. il runner di CI
  con `workflow_dispatch`, o il telefono dell'utente) riceve 401 e non 429; l'invio di
  `X-Forwarded-For` inventati non aggira il limite.
- **AC13** — Data l'istanza pubblica, dall'esterno le porte 8080 e 5432 non rispondono;
  `/management/health` risponde 200 senza dettagli; `/management/prometheus` e `/management/env`
  senza token non restituiscono dati (401 o 404); `/v3/api-docs` non è servito.
- **AC14** — Data l'istanza pubblica, quando si tenta il login con `admin`/`admin` e con
  `user`/`user`, allora entrambi falliscono.
- **AC15** — Sulla VM la procedura di backup di `docs/deploy.md` è stata eseguita una volta e il dump
  è stato ripristinato con successo in un database di prova. *Verifica dell'utente*, riportata nel
  task T9.
- **AC16** — `docs/sicurezza.md` riporta la data e l'esito della verifica su istanza reale (§4),
  §4.1 limite 2 descrive la configurazione adottata, §6 non elenca più come aperte TLS, gestione dei
  segreti e forward headers (o spiega cosa resta aperto); `piattaforma-base.md` §1 e §4 riportano il
  provider scelto.

## Impatti

| Area | Impatto | Riferimento |
|------|---------|-------------|
| API (`/api/v1`, errori RFC 7807) | Nessun endpoint nuovo. Il 429 del rate limit resta quello di §2 (verificato dietro proxy) | `docs/convenzioni-api.md` §2 |
| Modello dati / JDL | Nessuno. Liquibase gira all'avvio in prod con `contexts: prod`; nessun changeset nuovo (vedi decisione sugli account di default) | `docs/guida-entita-jdl.md` |
| Sicurezza (accessi, log, dati sensibili) | **Alto.** Superficie pubblica reale; forward headers (fiducia solo nel proxy); HSTS dipende da `X-Forwarded-Proto`; segreti fuori dal repo; account di default con password nota; porte interne chiuse; registrazione pubblica senza SMTP; log senza segreti (AC5). Nessun dato sensibile di consumer: la base non ne tratta (§7 non si applica) | `docs/sicurezza.md` §4, §4.1, §6, §8 |
| Frontend | Nessuna modifica prevista. Se AC11 rivela violazioni CSP risolvibili in configurazione, si correggono in `application-prod.yml` in questo step; se servono modifiche al codice Angular, diventano un fix separato | `application-prod.yml` |
| Starter AI/ML | Nessuno: lo starter non è nell'immagine dell'app e i servizi ML non si deployano | README dello starter |
| CI | Nuovo workflow `image.yml` con permesso `packages: write` limitato al job di pubblicazione; nessun segreto aggiuntivo (solo `GITHUB_TOKEN`), salvo deploy automatico | `.github/workflows/` |
| Build | `pom.xml`: piattaforme Jib (amd64 + arm64), nome immagine parametrico | `pom.xml` |

## Testi e chiavi i18n

Nessuna chiave nuova: lo step non tocca testi dell'interfaccia. Il messaggio del 429
(`login.messages.error.ratelimited`) esiste già in tutte le lingue (`en`, `it`).

## Rischi e decisioni

- **Jib invece di un Dockerfile.** Jib è già configurato da JHipster, non richiede Docker per
  costruire, e produce immagini multi-arch senza emulazione perché non esegue comandi nel container.
  *Scartato:* Dockerfile + `docker buildx` con QEMU (più lento, una seconda ricetta da mantenere).
  Nota: con Jib il multi-arch è possibile solo con push su registry (`jib:build`); sulle PR si
  costruisce un'immagine singola amd64 con `jib:dockerBuild` sul runner (comportamento della
  versione 3.5 di Jib da verificare in implementazione).
- **Caddy come reverse proxy.** TLS Let's Encrypt e rinnovo automatici, redirect HTTP→HTTPS di
  default, configurazione di poche righe. *Scartato:* nginx + certbot (più parti mobili, cron di
  rinnovo). Comportamento di Caddy su `X-Forwarded-For` (sovrascrittura per client non fidati) da
  confermare sulla documentazione della versione usata, e comunque verificato da AC4/AC12.
- **TLS fino al proxy, HTTP sulla rete Docker interna.** Proxy e app stanno sulla stessa VM, in una
  rete Docker privata. *Scartato:* TLS anche verso l'app (profilo `tls`): keystore da gestire e
  ruotare senza beneficio reale su un singolo host. Va scritto esplicitamente in `sicurezza.md` §6.
- **`forward-headers-strategy: native` e non `framework`.** `native` delega a Tomcat, che si fida
  degli header solo se la connessione arriva da un proxy fidato. *Scartato:* `framework`
  (`ForwardedHeaderFilter`), che applica gli header di chiunque: con un proxy mal configurato un
  client potrebbe scegliersi l'IP e aggirare il rate limit.
- **Segreti in `.env` sulla VM.** Semplice e a costo zero; le variabili sono visibili a chi ha
  accesso a Docker sulla VM (`docker inspect`), cioè solo all'utente. *Scartato:* vault del provider
  o Vault di HashiCorp (costo o complessità sproporzionati per una singola VM); *rinviato:* estendere
  l'entrypoint ai file `*_FILE` per il segreto JWT, utile solo con Docker secrets/Swarm.
- **Postgres nel compose invece che gestito.** Nessuna scadenza, nessuna latenza fra provider, RAM
  sufficiente sulla VM. *Costo:* backup a carico nostro (procedura in `docs/deploy.md`, AC15).
  *Alternativa:* Neon/Supabase free, passando solo `SPRING_DATASOURCE_*`. Decisione dell'utente
  (domanda 1), perché `piattaforma-base.md` §1 parla di "Postgres gestito".
- **Pubblicazione solo dopo `ci` verde.** Il job di push si aggancia al completamento con successo di
  `ci` su `main` (`workflow_run`), così non serve rieseguire i test. *Scartato:* push a ogni
  commit su `main` con `-DskipTests` in parallelo a `ci` (pubblicherebbe immagini di commit rossi).
- **Account di default `admin`/`user`.** Sono caricati dal changelog iniziale di JHipster in ogni
  contesto, con password note. Proposta: primo avvio **non esposto** (firewall chiuso o accesso via
  tunnel SSH), cambio password di `admin` e disattivazione di `user`, poi apertura delle porte;
  AC14 lo verifica. *Scartato:* changeset Liquibase `context="prod"` che cambia gli hash, perché
  divergerebbe dal codice generato e richiederebbe comunque un segreto. Domanda 7.
- **Verifica da questo ambiente.** Le richieste della sessione cloud passano da un proxy in uscita
  che potrebbe aggiungere o togliere header: gli esiti dello spoofing di `X-Forwarded-For` (AC12)
  vanno confermati anche da una rete diversa (runner di CI o macchina dell'utente).
- **Recupero delle istanze inattive (Oracle).** Una base senza traffico può risultare "inattiva"
  secondo le soglie del provider. Mitigazione da valutare dopo aver letto la politica vigente; non si
  aggiunge carico artificiale senza decisione dell'utente.
- **Registrazione aperta senza SMTP.** `/api/register` è pubblico: senza mail gli account restano
  non attivati ma vengono creati. Da decidere con la domanda 6.

## Domande aperte

- [ ] **1. Provider.** Si conferma A (Oracle Always Free, VM Ampere A1, compose con Postgres
      locale)? In alternativa B (Cloud Run + Neon), che richiederebbe anche GraalVM native. E per il
      database: Postgres nel compose (raccomandato) o gestito (Neon/Supabase)?
- [ ] **2. Dominio.** Dominio proprio (quale, e chi gestisce il DNS) o un nome gratuito (es. un
      sottodominio di un servizio DNS dinamico)? Con un nome condiviso valgono i limiti di
      emissione di Let's Encrypt per dominio registrato (da verificare) e HSTS `includeSubDomains`
      riguarda solo il nostro sottodominio.
- [ ] **3. Registry.** GHCR (come da `piattaforma-base.md` §1, "da confermare al primo uso")? Il
      pacchetto può essere **pubblico** (l'immagine non contiene segreti; la VM fa pull senza
      credenziali) o deve restare **privato** (serve un token di sola lettura `read:packages` sulla
      VM)?
- [ ] **4. Deploy.** Manuale sulla VM (`docker compose pull && docker compose up -d` con il tag
      `sha-…` scelto: raccomandato per iniziare) o automatico da `main` (job SSH da GitHub Actions,
      con chiave privata nei secret del repository e utente dedicato sulla VM: task T11)?
- [ ] **5. GraalVM native.** Fuori da questo step (raccomandato con l'opzione A) o step B4c subito
      dopo?
- [ ] **6. Email in prod.** Serve un SMTP (attivazione account, reset password)? Se sì, quale
      provider e con quale mittente. Se no, si accetta che registrazione e reset password non
      funzionino, e va deciso se disattivare la registrazione pubblica in prod (sarebbe una spec a
      parte, perché tocca backend e frontend).
- [ ] **7. Account di default.** Va bene la procedura di primo avvio non esposto con cambio password
      di `admin` e disattivazione di `user` (raccomandata), o si preferisce eliminarli/ricrearli in
      altro modo?
