# B4 — Deploy costo-zero

**Stato:** in review · **Ambito:** framework · **Autore:** analista · **Data:** 2026-12-05 (rev. con le
risposte dell'utente)

## Contesto e obiettivo

Passo 3 di `docs/sviluppo-autonomo.md` §2.1 e riga B4 di `docs/piattaforma-base.md` §4. La base **non
è mai stata in produzione**: gli hardening di B2/B2b (CSP prod, HSTS, actuator ristretto, rate limit
del login) compilano e sono testati a fette, ma la nota di verifica di `docs/sicurezza.md` §4 dice
che header e SPA con la CSP stretta vanno confermati **su istanza avviata**. Tre raccomandazioni di
`sicurezza.md` §6 dipendono dal deploy: TLS fino al reverse proxy, gestione dei segreti,
`server.forward-headers-strategy` per il rate limit dietro proxy (anche §4.1, limite noto 2).

**Obiettivo:** la base deve essere pronta e documentata per **due target di deploy**, che l'utente
vuole poter provare entrambi quando farà un'app consumer:

- **Target server**: VM con Docker Compose (Caddy + app + Postgres). Riferimento: Oracle Cloud Always
  Free, VM Ampere A1.
- **Target cloud**: container su PaaS free tier con database gestito. Scelta: **Google Cloud Run +
  Neon** (motivi nella sezione *Scelta del target cloud*).

I due target usano la **stessa immagine** (GHCR, multi-arch), configurata solo da variabili
d'ambiente. `docs/deploy.md` ha una parte comune e due percorsi. Tutto si prova prima in CI senza
account, poi su istanze reali, e gli esiti vanno scritti in `sicurezza.md`.

Il lavoro è diviso in blocchi, perché hanno prerequisiti diversi:

- **(a) Senza account**: tutto ciò che il coder fa e verifica da solo, in questo repository e in CI,
  per entrambi i target.
- **(b) Azioni dell'utente**: account, carta, segreti, dominio. Nessun agente può farle.
- **(c1) Verifica reale del target server** e **(c2) verifica reale del target cloud**, dopo (a) e
  (b). Per D8, (c2) passa allo step B4a.

Vincolo d'ambiente (§2.3 di `sviluppo-autonomo.md`): Docker non c'è nella sessione cloud né sulla
macchina locale, quindi **immagine e compose si verificano solo in CI** (il runner GitHub ha Docker).

## Decisioni dell'utente (2026-12-05)

| # | Tema | Decisione |
|---|------|-----------|
| D1 | Target | Entrambi: server (compose su VM, riferimento Oracle A1) e cloud gestito (PaaS + DB gestito; la scelta del PaaS spetta all'analista: Cloud Run + Neon). Stessa immagine, configurazione da variabili d'ambiente, `docs/deploy.md` con due percorsi |
| D2 | Dominio | Per le prove un **sottodominio gratuito** (servizio DNS dinamico) sul target server; per le applicazioni vere un dominio proprio. Sul target cloud il dominio del provider (`*.run.app`). Conseguenze in *Dominio e HSTS* |
| D3 | Registry | **GHCR, pacchetto pubblico**, come default (l'utente non si è espresso in modo esplicito). L'immagine non contiene segreti. Decisione **modificabile**: se servirà un pacchetto privato, sulla VM serve un token `read:packages`, e su Cloud Run va rivisto il percorso di pull (vedi *Rischi*) |
| D4 | Rilascio | **Manuale**: sulla VM `docker compose pull && docker compose up -d` con un tag `sha-…`; su Cloud Run un nuovo deploy della revisione con il tag `sha-…`. Il deploy automatico (ex T11) è fuori ambito |
| D5 | Email | **Nessun SMTP in prod.** Attivazione account e reset password non funzionano. La registrazione pubblica senza SMTP è un tema per una **spec separata** (vedi *Fuori ambito*) |
| D6 | Account di default | Approvata la procedura: primo avvio non esposto, cambio password di `admin`, disattivazione di `user`. Va documentata e verificata (AC14, AC22) |
| D7 | GraalVM native | Fuori ambito (eventuale B4c) |
| D8 | Verifica reale | In B4 solo il **target server** (c1). La verifica reale del **target cloud** (c2: AC19–AC22, T14–T15) passa allo step **B4a**. B4 prepara e documenta entrambi i target; il percorso cloud di `docs/deploy.md` resta marcato "verificato solo in CI" fino a B4a |
| D9 | Verifica reale del server rinviata | Decisione dell'utente (2026-12-05): niente carta di credito per ora, quindi niente account Oracle Cloud. La verifica su istanza reale del **target server** (AC10–AC15, T9, U2–U4, U6–U7) passa allo step **B4a**, che diventa *Verifica reale dei deploy* (server e cloud), bloccato dalla scelta dell'utente sull'account. B4 si chiude con entrambi i target **verificati solo in CI**; T10 documenta cosa è verificato e cosa no. La prova nel browser fatta dall'utente in locale con il compose di produzione (CSS non applicato per la CSP, corretto) copre in parte AC11 |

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
| Ruolo in B4 | **Target server** (D1): coerente con `piattaforma-base.md` §1 e §6 ("Oracle Always Free", "Docker Compose — singola VM in prod"); singola istanza = rate limit in memoria corretto | **Target cloud** (D1): memoria sufficiente per la JVM senza native; `max-instances=1` per il rate limit; avvio a freddo da misurare | Scartata come target cloud: RAM e DB a scadenza | Scartata come target cloud: limiti incerti |

**Esclusa a priori: Fly.io.** Dall'autunno 2024 non risulta più un piano gratuito per i nuovi account
(solo consumo a pagamento, con carta): non è costo-zero. Da riverificare solo se l'utente ha un
vecchio piano "hobby" ancora attivo.


### Target server: Oracle Cloud Always Free, VM Ampere A1 con Docker Compose (opzione A)

- È l'unica opzione senza avvio a freddo e con RAM sufficiente per la **JVM così com'è**.
- Singola istanza sempre accesa: il rate limit in memoria di B2b funziona come progettato (§4.1).
- Il database non scade, e il compose è lo stesso modello già usato in sviluppo.
- Il reverse proxy **Caddy** gestisce in automatico i certificati Let's Encrypt e il redirect
  HTTP→HTTPS, senza cron di rinnovo.

Costi nascosti da accettare:

- carta di credito;
- gestione della VM: aggiornamenti, firewall, backup;
- immagine **multi-architettura** (ARM64);
- rischio che il provider recuperi l'istanza se resta inattiva.

Postgres gira nel compose, con backup tramite `pg_dump`. Un database gestito resta possibile anche
qui, passando solo `SPRING_DATASOURCE_*`.

### Target cloud: Google Cloud Run + Neon (opzione B)

**Perché questa opzione:**

- La memoria del servizio è configurabile (es. 1 GiB, entro la quota gratuita in GiB-secondi, da
  verificare), quindi **la JVM ci sta senza GraalVM native**. Render e Koyeb offrono circa 512 MB
  (da verificare): troppo pochi per Spring Boot con Hibernate e Liquibase, rischio di OOM.
- `--max-instances=1` è un'impostazione nativa: tiene coerenti rate limit in memoria, cache Ehcache
  locale e lock di Liquibase, e limita anche la spesa massima.
- Neon free non ha scadenza, a differenza del Postgres free di Render, e richiede connessioni TLS.
- Google gestisce TLS e certificato sul dominio `*.run.app`.

**Alternative scartate:**

- **Render + Neon**: non richiede la carta (da verificare) e ha una sola istanza per costruzione, ma
  la RAM è insufficiente per la JVM e il servizio si sospende dopo l'inattività. Torna in gioco solo
  con GraalVM native (B4c).
- **Koyeb**: RAM e limiti del DB incerti, condizioni del free tier meno stabili.

**Costi da accettare:**

- carta di credito sull'account di fatturazione Google;
- rischio di addebiti se si superano le quote. Si mitiga con `max-instances=1`, `min-instances=0` e
  un avviso di budget;
- due provider da gestire (Google e Neon).

**Vincoli del target cloud, da trattare in `docs/deploy.md` e verificare in (c2):**

1. **Avvio a freddo.** Con `min-instances=0` ogni risveglio riavvia la JVM, esegue Liquibase e apre
   le connessioni. Anche il compute di Neon si sospende, quindi i tempi di risveglio si sommano.
   - Il tempo fino a "healthy" si misura in CI (AC9) e poi sull'istanza reale (AC21).
   - Startup probe con margine adeguato, sull'endpoint HTTP di liveness (sintassi da verificare).
   - Il "boost della CPU all'avvio" è un'opzione da valutare (disponibilità nel free tier da
     verificare).
2. **Più istanze.** Con `--max-instances=1` il rate limit resta corretto, ma ha due limiti
   documentati:
   - lo stato si perde a ogni scale-to-zero e a ogni nuova revisione;
   - durante il rilascio di una revisione, vecchia e nuova istanza possono coesistere per poco
     tempo.

   Senza il limite a una istanza, la soglia effettiva si moltiplica per il numero di istanze
   (`sicurezza.md` §4.1, limite 1): va scritto come limite, non come configurazione supportata.
3. **Forward headers del load balancer.** Il front end di Google termina TLS e imposta
   `X-Forwarded-For` e `X-Forwarded-Proto`. Due cose vanno **misurate sull'istanza** (AC20), non
   dedotte:
   - con quale indirizzo la connessione arriva al container;
   - in che forma arriva `X-Forwarded-For` (valore del client in testa, IP reale, eventuali IP di
     Google in coda).

   Tomcat considera fidati di default loopback, reti private e link-local. Se l'indirizzo del peer
   o gli IP in coda non rientrano in questi intervalli:
   - si imposta `SERVER_TOMCAT_REMOTEIP_INTERNAL_PROXIES` (o il corrispettivo `trusted-proxies`);
   - altrimenti, o tutti i client condividono una sola chiave (autogol da DoS), o non arriva HTTPS e
     quindi non arriva HSTS.
4. **DB gestito con TLS.**
   - URL JDBC con `sslmode=verify-full`, validato con il truststore Java. La factory SSL di pgjdbc
     da usare è da verificare in implementazione; ripiego documentato: `sslmode=require`.
   - Si usa l'endpoint **diretto** di Neon, non quello con pooler: Liquibase e i lock di sessione
     non sono compatibili con il pooling a transazioni (da verificare sulla documentazione di Neon).
   - Pool Hikari piccolo, via `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE`.
5. **CPU fuori dalle richieste.** Con la CPU allocata solo durante le richieste, i job `@Scheduled`
   generati da JHipster (es. la pulizia degli utenti non attivati) non girano in modo affidabile:
   va documentato come limite.
6. **Segreti.**
   - JWT e password del DB stanno in Secret Manager ed entrano nel servizio come variabili
     d'ambiente (quota gratuita da verificare).
   - *Scartato:* variabili in chiaro nella configurazione del servizio, perché visibili a chiunque
     possa leggere il servizio.
7. **Origine dell'immagine.** Cloud Run fa pull da Artifact Registry e da Docker Hub; il pull
   diretto da GHCR risulta non supportato (da verificare). Percorso proposto, da verificare in
   (c2): repository *remoto* di Artifact Registry che fa da proxy a `ghcr.io` (supporto di upstream
   personalizzati e costo nel free tier da verificare).
   - *Scartato:* push aggiuntivo da GitHub Actions ad Artifact Registry, perché richiederebbe
     credenziali GCP in GitHub (Workload Identity Federation) per un rilascio che resta manuale (D4).
8. **Primo avvio non esposto (D6).**
   - Primo deploy con `--no-allow-unauthenticated`: il servizio è raggiungibile solo con IAM, per
     esempio tramite il proxy locale di `gcloud` (comando da verificare).
   - Poi si cambia la password di `admin` e si disattiva `user`.
   - Solo dopo il servizio diventa pubblico.

### Dominio e HSTS (D2)

- **Sottodominio gratuito, solo per le prove** (target server).
  - Let's Encrypt limita i certificati emessi per *dominio registrato*. Se il dominio del servizio
    DNS dinamico non è nella Public Suffix List, il limite è condiviso con tutti gli altri utenti di
    quel servizio e l'emissione può fallire. Prima di sceglierlo va verificato:
    - che il dominio del servizio sia nella PSL;
    - i limiti vigenti di Let's Encrypt.
  - Durante le prove Caddy usa la CA di **staging** di Let's Encrypt, così le prove ripetute non
    consumano i limiti. Si passa alla CA di produzione solo per la verifica finale.
- **HSTS su un sottodominio condiviso.** L'header attuale (`max-age=31536000; includeSubDomains`,
  senza `preload`) vale solo per l'host che lo invia e per i suoi sottodomini: sul nostro
  sottodominio è innocuo e resta com'è.
  - `preload` **non** va mai aggiunto né richiesto. La lista di preload accetta solo domini
    registrati, e sul dominio di un servizio condiviso imporrebbe HTTPS a tutti gli altri utenti.
- **Dominio proprio, per le applicazioni vere.** Se l'app sta sull'apex, `includeSubDomains`
  impone HTTPS per un anno a *tutti* i sottodomini: decisione da prendere consapevolmente.
  - `preload` resta una scelta esplicita del consumer, difficile da revocare.
  - Questo step non rende configurabile l'header: diventerà un tema solo se un consumer lo chiede.
- **Target cloud.** Si usa il dominio `*.run.app` di Google: TLS e certificato sono del provider.
  - L'intero TLD `.app` risulta già nella lista di preload HSTS dei browser (da verificare): HTTPS è
    comunque obbligatorio.
  - Un dominio proprio su Cloud Run è fuori ambito.

## Requisiti

### (a) Senza account — coder, verificabile in CI

- R1 — **Immagine multi-architettura**.
  - Jib produce l'immagine per `linux/amd64` (Cloud Run) e `linux/arm64` (Oracle A1). La base
    `eclipse-temurin` è multi-arch e Jib non esegue comandi nel container, quindi non serve
    emulazione.
  - Nome e tag dell'immagine sono passabili da riga di comando; il default locale resta
    `basewebapp:latest`.
  - L'immagine si builda con `-Pprod`: frontend di produzione incluso, profilo Maven
    `docker-compose` e devtools esclusi.
- R2 — **Configurazione prod per i proxy**.
  - `application-prod.yml` imposta `server.forward-headers-strategy: native`.
  - Tomcat (`RemoteIpValve`) legge `X-Forwarded-For` e `X-Forwarded-Proto` **solo** dai proxy fidati.
  - Le reti fidate si sovrascrivono via variabile d'ambiente
    (`SERVER_TOMCAT_REMOTEIP_INTERNAL_PROXIES`, eventualmente anche `trusted-proxies`) per i load
    balancer su IP non privati.
  - Default: quello di Tomcat.
- R3 — **Stessa immagine, solo variabili d'ambiente**.
  - Datasource (URL con parametri TLS), dimensione del pool Hikari, segreto JWT, CORS, rate limit e
    proxy fidati si impostano tutti da ambiente, con commenti in `application-prod.yml`.
  - Nessun valore reale nel repository.
  - Mail: nessuna configurazione SMTP (D5).
  - Non serve un profilo Spring diverso per target: il profilo è solo `prod`.
- R4 — **Compose di produzione** (target server) in `src/main/docker/prod/`.
  - Servizi:
    - `caddy`: unico servizio con porte pubbliche (80/443);
    - `app`: immagine da GHCR con tag `sha-…` fissato; profilo solo `prod`, niente `secret-samples`
      né `api-docs`;
    - `postgresql`: password obbligatoria, volume persistente, nessuna porta pubblicata.
  - Healthcheck su `/management/health`.
  - Limite di memoria del container e `JAVA_OPTS` (es. `-XX:MaxRAMPercentage`) motivati dalla misura
    di R7.
  - `Caddyfile`:
    - indirizzo del sito e CA ACME (staging o produzione) da variabile;
    - redirect HTTP→HTTPS;
    - `X-Forwarded-For` **sovrascritto** con l'IP del client reale.
- R5 — **Segreti**.
  - `src/main/docker/prod/.env.example` contiene solo segnaposto e le istruzioni per generarli (es.
    `openssl rand -base64 64` per il JWT).
  - `.env` è escluso da git.
  - Sul server i segreti stanno in `.env` (permessi `600`); su Cloud Run in Secret Manager. Mai nel
    repository.
- R6 — **Smoke test riusabile per entrambi i target**: `src/main/docker/prod/smoke-test.sh <url-base>`.
  - Controlla:
    - gli header: CSP uguale a quella di `application-prod.yml`, e HSTS;
    - `/management/health`;
    - che gli endpoint di management siano protetti;
    - il rate limit: 429 con `Retry-After` al 6° tentativo fallito;
    - che lo spoofing di `X-Forwarded-For` non aggiri il limite.
  - Controlli opzionali: redirect HTTP→HTTPS (non applicabile a `run.app`) e rifiuto delle
    credenziali di default.
- R7 — **Workflow di CI per l'immagine** (`.github/workflows/image.yml`).
  - Su **pull request**:
    - build dell'immagine senza push e senza segreti;
    - **scenario server**: compose di produzione con Caddy in TLS interno su `localhost`, smoke test
      e prova di fail-fast senza segreto JWT;
    - **scenario cloud**: container `app` da solo, collegato a un Postgres con TLS attivo tramite
      `sslmode=require`, con verifica che la connessione sia cifrata;
    - nel riepilogo del job: memoria del container (`docker stats`) e **tempo dall'avvio a
      "healthy"**.
  - Su **`main`**, solo dopo che `ci` è verde sullo stesso commit:
    - push multi-arch su GHCR con `GITHUB_TOKEN` (`packages: write` **solo** in quel job);
    - tag `sha-<7 caratteri>` e `main`;
    - verifica del manifest (amd64 + arm64).
  - Il pacchetto è pubblico (D3): la visibilità la imposta l'utente una volta (U5).
- R8 — **`docs/deploy.md`**, indicizzato in `.claude/skills/leggi-docs/indice.md`.
  - **Parte comune**:
    - immagine e tag;
    - tabella unica delle variabili d'ambiente, con una colonna per target: obbligatoria o
      facoltativa, default, segreto sì/no;
    - rilascio manuale e rollback a un tag `sha-…` precedente;
    - *Dominio e HSTS*;
    - account di default;
    - smoke test;
    - assenza di SMTP e conseguenze.
  - **Percorso server**:
    - VM, Docker, firewall del provider **e** del sistema operativo;
    - `.env`;
    - CA di staging, poi di produzione;
    - primo avvio non esposto;
    - backup e ripristino con `pg_dump`/`pg_restore`.
  - **Percorso cloud**:
    - progetto e avviso di budget;
    - Neon: endpoint diretto e TLS;
    - Secret Manager;
    - origine dell'immagine;
    - deploy di Cloud Run con `--max-instances=1`, `--min-instances=0`, memoria, porta 8080 e
      startup probe;
    - primo avvio con `--no-allow-unauthenticated`;
    - limiti del target (avvio a freddo, stato del rate limit, revisioni sovrapposte, CPU fuori
      dalle richieste).
  - Per ogni provider: i limiti del free tier con la **data in cui sono stati verificati**.

### (b) Azioni dell'utente — prerequisiti di (c1) e (c2)

- R9 — Le azioni sono elencate in `tasks.md` (*Azioni dell'utente*, U2–U7 per il server, U9–U13
  per il cloud) e descritte passo per passo in `docs/deploy.md`.

### (c1) Verifica su istanza reale, target server

- R10 — Smoke test di R6 sull'URL pubblico, più i controlli che richiedono un browser o una seconda
  rete.

### (c2) Verifica su istanza reale, target cloud — spostata in B4a (D8)

- R11 — Smoke test di R6 sull'URL `run.app`. Va misurato e documentato come il load balancer
  presenta l'IP del client, con l'eventuale configurazione dei proxy fidati. Vanno verificati anche
  il limite a una istanza, i segreti da Secret Manager, il TLS verso Neon e il tempo di avvio a
  freddo.

### Esiti

- R12 — Gli esiti di ciascun target verificato vanno scritti in tre documenti:
  - `docs/sicurezza.md`: nota di §4 sostituita con data ed esito, limite 2 di §4.1, raccomandazioni
    di §6 su TLS, segreti e forward headers chiuse o riformulate;
  - `piattaforma-base.md` §1 e §4: i due target e il registry;
  - `sviluppo-autonomo.md` (§2.1 e registro).

## Fuori ambito

- **GraalVM native** (D7): eventuale B4c. Diventerebbe rilevante per Render/Koyeb o per ridurre
  l'avvio a freddo su Cloud Run, alla luce delle misure di AC9 e AC21.
- **Deploy automatico** (D4, ex T11).
- **SMTP e registrazione pubblica** (D5). Senza SMTP, `/api/register` (pubblico) crea account che non
  si possono attivare, e il reset password non funziona. Disattivare la registrazione in prod, o
  configurare un SMTP, è un tema per una **spec separata**: tocca backend e frontend.
- Rate limit distribuito / più istanze (`sicurezza.md` §6, prima voce): resta aperto. Entrambi i
  target sono a singola istanza.
- Dominio proprio su Cloud Run; HSTS configurabile per consumer.
- Deploy dei servizi ML (FastAPI/PyTorch): fuori dal percorso always-on (`piattaforma-base.md` §6).
- Monitoraggio e alerting in prod, log centralizzati.
- Allineamento `java.version` 21 → 25.
- Pubblicazione dello starter (B4b).

## Criteri di accettazione

### (a) Senza account — verificati in CI

- **AC1** — Dato un merge su `main` con il workflow `ci` verde sullo stesso commit, quando gira il
  job di pubblicazione di `image.yml`, allora:
  - in GHCR esiste `ghcr.io/<owner>/basewebapp:sha-<7>` (e `:main`);
  - l'ispezione del manifest nel job elenca sia `linux/amd64` sia `linux/arm64`.

  Se `ci` è rosso, il job di pubblicazione non parte.
- **AC2** — Data una pull request, quando gira `image.yml`, allora l'immagine viene costruita
  **senza** push e senza segreti, e l'elenco di `/app/libs` nell'immagine non contiene
  `spring-boot-devtools` né `spring-boot-docker-compose`.
- **AC3** — Dato il backend avviato con `server.forward-headers-strategy=native` (test di
  integrazione con server reale su porta casuale):
  - quando arrivano login falliti da un proxy fidato (loopback) con `X-Forwarded-For` diversi,
    allora il 429 scatta per IP inoltrato e non per l'indirizzo del proxy;
  - quando la stessa richiesta porta `X-Forwarded-Proto: https`, allora la risposta contiene
    `Strict-Transport-Security`;
  - con proxy fidati che non includono il loopback, `X-Forwarded-For` viene ignorato.
- **AC4** — Dato lo scenario server avviato sul runner CI (Caddy in TLS interno), quando gira lo
  smoke test, allora:
  - `Content-Security-Policy` è identica a quella di `application-prod.yml`;
  - `Strict-Transport-Security` vale `max-age=31536000 ; includeSubDomains`, senza `preload`;
  - `/management/health` risponde 200 con `"status":"UP"` e senza dettagli;
  - `/management/prometheus` senza token risponde 401;
  - il 6° login fallito risponde 429 con `Retry-After` e corpo `application/problem+json`;
  - inviando a ogni tentativo un `X-Forwarded-For` diverso e inventato, il 6° risponde comunque 429.
- **AC5** — Dato lo scenario server **senza** `JHIPSTER_SECURITY_AUTHENTICATION_JWT_BASE64_SECRET`,
  quando si avvia `app`, allora:
  - il container termina con errore entro il timeout del job;
  - il log nomina la proprietà mancante, senza stampare alcun valore segreto.
- **AC6** — Nel repository:
  - `src/main/docker/prod/.env.example` contiene solo segnaposto;
  - `.env` è in `.gitignore`;
  - il compose di produzione non attiva i profili `secret-samples` né `api-docs`;
  - nessun file sotto `src/main/docker/prod/` contiene password, token o segreti reali (il grep di
    verifica va riportato nel task).
- **AC7** — Nel compose di produzione solo `caddy` ha `ports` (80, 443); `app` e `postgresql` no.
  Lo verifica `docker compose config` nel job di CI.
- **AC8** — `docs/deploy.md` esiste, è indicizzato in `.claude/skills/leggi-docs/indice.md` e
  contiene la parte comune e il percorso server di R8, inclusa *Dominio e HSTS*. Ogni variabile
  d'ambiente letta da `application-prod.yml` e dal compose di produzione compare nella tabella
  delle variabili.
- **AC9** — Il riepilogo del job riporta tre misure:
  - la memoria del container `app` dopo l'avvio e dopo lo smoke test;
  - il tempo dall'avvio del container a `/management/health` UP.

  Il limite di memoria e `JAVA_OPTS` del compose, e la memoria indicata per Cloud Run, sono motivati
  da questi numeri in `docs/deploy.md`.
- **AC17** — Dato lo scenario cloud in CI (container `app` da solo e Postgres con TLS attivo), quando
  l'app si avvia con un URL JDBC con `sslmode=require` e le sole variabili d'ambiente documentate
  per il target cloud, allora:
  - `/management/health` risponde UP;
  - nel database `pg_stat_ssl` riporta `ssl = true` per le connessioni dell'applicazione.
- **AC18** — `docs/deploy.md` contiene il percorso cloud di R8. Le variabili del target cloud sono
  un sottoinsieme della stessa tabella, e non esiste un secondo profilo Spring né una seconda
  immagine.

### (c1) Target server, su istanza reale

- **AC10** — Data l'istanza pubblica con la CA di produzione di Let's Encrypt, quando si esegue
  `curl -sI https://<sottodominio>/` **senza** `-k`, allora:
  - il certificato è valido e la risposta è 200;
  - la risposta contiene CSP e HSTS come in AC4;
  - `http://<sottodominio>/` reindirizza a `https://`.
- **AC11** — Dato un browser sull'istanza pubblica, quando l'utente carica la SPA, fa login come
  amministratore e apre le pagine di amministrazione (utenti, metriche, health, configurazione,
  log), allora la console non mostra violazioni CSP e le pagine funzionano.
  - *Verifica dell'utente*, riportata in T9.
- **AC12** — Data l'istanza pubblica:
  - quando un client fa 5 login falliti, il 6° riceve 429 con `Retry-After`;
  - nello stesso momento un login fallito da **un'altra rete** (runner di CI con
    `workflow_dispatch`, o il telefono dell'utente) riceve 401 e non 429;
  - gli `X-Forwarded-For` inventati non aggirano il limite.
- **AC13** — Data l'istanza pubblica:
  - dall'esterno le porte 8080 e 5432 non rispondono;
  - `/management/health` risponde 200 senza dettagli;
  - `/management/prometheus` e `/management/env` senza token non restituiscono dati (401 o 404);
  - `/v3/api-docs` non è servito.
- **AC14** — Data l'istanza pubblica, quando si tenta il login con `admin`/`admin` e con
  `user`/`user`, allora entrambi falliscono; l'account `user` risulta disattivato.
- **AC15** — Sulla VM la procedura di backup di `docs/deploy.md` è stata eseguita una volta e il dump
  è stato ripristinato con successo in un database di prova.
  - *Verifica dell'utente*, riportata in T9.

### (c2) Target cloud, su istanza reale — spostati in B4a (D8)

I criteri restano qui come riferimento per B4a, ma **non** fanno parte dell'accettazione di B4.

- **AC19** *(spostato in B4a, D8)* — Dato il servizio Cloud Run pubblico, quando si esegue lo smoke test su
  `https://<servizio>.run.app` (senza controllo del redirect), allora valgono gli stessi controlli
  di AC4 su header, health, management e 429. Una navigazione nel browser come in AC11 non mostra
  violazioni CSP (*verifica dell'utente*).
- **AC20** *(spostato in B4a, D8)* — Dato il servizio pubblico:
  - 5 login falliti da un client portano il 6° a 429;
  - nello stesso momento un login fallito da un'altra rete riceve 401;
  - gli `X-Forwarded-For` inventati non aggirano il limite.

  In `docs/deploy.md` sono scritti l'indirizzo del peer e la forma di `X-Forwarded-For` osservati,
  e la configurazione dei proxy fidati adottata (anche se è il default).
- **AC21** *(spostato in B4a, D8)* — Dato il servizio, allora:
  - la sua configurazione mostra `max-instances=1` e `min-instances=0`;
  - JWT e password del DB arrivano da Secret Manager, senza valori in chiaro nella configurazione;
  - la connessione a Neon è cifrata (`pg_stat_ssl` o console di Neon);
  - in `docs/deploy.md` sono scritti il tempo di risposta della prima richiesta dopo uno
    scale-to-zero e l'avviso di budget attivo.
- **AC22** *(spostato in B4a, D8)* — Dato il servizio pubblico, il login con `admin`/`admin` e con `user`/`user` fallisce.
  Il primo avvio è avvenuto con `--no-allow-unauthenticated` (dichiarato dall'utente).

### Esiti

- **AC16** — Per ciascun target verificato:
  - `docs/sicurezza.md` riporta data ed esito della verifica (§4);
  - §4.1 limite 2 descrive la configurazione adottata (Caddy; load balancer di Google);
  - §6 non elenca più come aperte TLS, gestione dei segreti e forward headers, o spiega cosa resta
    aperto;
  - `piattaforma-base.md` §1 e §4 riportano i due target e GHCR pubblico come default modificabile.

  In B4 il target cloud è dichiarato come non ancora verificato su istanza reale (D8).

## Impatti

| Area | Impatto | Riferimento |
|------|---------|-------------|
| API (`/api/v1`, errori RFC 7807) | Nessun endpoint nuovo. Il 429 del rate limit resta quello di §2, verificato dietro due proxy diversi | `docs/convenzioni-api.md` §2 |
| Modello dati / JDL | Nessuno. Liquibase gira all'avvio con `contexts: prod`; nessun changeset nuovo (account di default gestiti con procedura, D6) | `docs/guida-entita-jdl.md` |
| Sicurezza (accessi, log, dati sensibili) | **Alto.** Due superfici pubbliche reali. Forward headers con fiducia solo nei proxy configurati, e HSTS che dipende da `X-Forwarded-Proto`. Segreti fuori dal repo (`.env`, Secret Manager). Account di default con password nota (D6), porte interne chiuse, TLS verso il DB gestito. Registrazione pubblica senza SMTP (spec separata) e log senza segreti (AC5). Nessun dato sensibile di consumer: §7 non si applica | `docs/sicurezza.md` §4, §4.1, §6, §8 |
| Frontend | Nessuna modifica prevista. Le violazioni CSP risolvibili in configurazione si correggono in `application-prod.yml` in questo step; quelle che richiedono codice Angular diventano un fix separato | `application-prod.yml` |
| Starter AI/ML | Nessuno: lo starter non è nell'immagine dell'app e i servizi ML non si deployano | README dello starter |
| CI | Nuovo workflow `image.yml` con `packages: write` limitato al job di pubblicazione. Nessun segreto aggiuntivo oltre a `GITHUB_TOKEN` | `.github/workflows/` |
| Build | `pom.xml`: piattaforme Jib (amd64 + arm64), nome immagine parametrico | `pom.xml` |

## Testi e chiavi i18n

Nessuna chiave nuova: lo step non tocca testi dell'interfaccia. Il messaggio del 429
(`login.messages.error.ratelimited`) esiste già in tutte le lingue (`en`, `it`).

## Rischi e decisioni

- **Jib invece di un Dockerfile.**
  - Jib è già configurato da JHipster e non richiede Docker per costruire.
  - Produce immagini multi-arch senza emulazione.
  - *Scartato:* Dockerfile + `docker buildx` con QEMU.
  - Con Jib il multi-arch è possibile solo con push su registry. Sulle PR si costruisce
    un'immagine amd64 con `jib:dockerBuild` sul runner (comportamento di Jib 3.5 da verificare).
- **Caddy come reverse proxy del target server.**
  - Gestisce in automatico TLS Let's Encrypt, il rinnovo e il redirect HTTP→HTTPS.
  - *Scartato:* nginx + certbot.
  - Il comportamento di Caddy su `X-Forwarded-For` va confermato sulla documentazione della versione
    usata; lo verificano comunque AC4 e AC12.
- **TLS fino al proxy, HTTP sulla rete interna.**
  - Server: Caddy e app stanno sulla stessa VM, in una rete Docker privata.
  - Cloud: TLS termina al front end di Google; il tratto verso il container è gestito dal provider.
  - *Scartato:* TLS anche verso l'app (profilo `tls`): un keystore da gestire senza beneficio
    reale. Va scritto esplicitamente in `sicurezza.md` §6.
- **`forward-headers-strategy: native`, non `framework`.**
  - Tomcat si fida degli header solo dai proxy configurati.
  - *Scartato:* `framework`, che applica gli header di chiunque.
  - Sul target cloud i proxy fidati potrebbero richiedere configurazione: si decide sui dati
    misurati (AC20), non a priori.
- **Una sola configurazione per due target.** Nessun profilo `cloud`: tutte le differenze passano da
  variabili d'ambiente.
  - *Scartato:* un profilo Spring per target, che duplica la configurazione e la fa divergere.
- **Postgres nel compose sul server, Neon sul cloud.**
  - Sul server: nessuna scadenza, backup a carico nostro (AC15).
  - Sul cloud un DB nella stessa piattaforma non sarebbe gratuito (Cloud SQL non ha un free tier
    permanente, da verificare).
- **Pubblicazione solo dopo `ci` verde** (`workflow_run`).
  - *Scartato:* push a ogni commit su `main` in parallelo a `ci`.
- **GHCR pubblico (D3).**
  - Pull senza credenziali sia dalla VM sia dal repository remoto di Artifact Registry.
  - Se l'utente passa al privato: token `read:packages` sulla VM, e per Cloud Run credenziali
    dell'upstream nel repository remoto (da verificare) o push diretto ad Artifact Registry.
- **Origine dell'immagine per Cloud Run**: vedi il vincolo 7 del target cloud. Se il repository
  remoto verso GHCR non è disponibile o non è gratuito, il ripiego va deciso in (c2) con l'utente.
- **Costi del target cloud.** Un errore di configurazione può generare addebiti.
  - Mitigazioni: `max-instances=1`, `min-instances=0`, avviso di budget (U9).
  - L'avviso di budget notifica e basta, non blocca la spesa: va detto in `docs/deploy.md`.
- **Verifica da questo ambiente.** Le richieste della sessione cloud passano da un proxy in uscita,
  che può alterare gli header. Gli esiti dello spoofing (AC12, AC20) vanno confermati da una rete
  diversa.
- **Recupero delle istanze inattive (Oracle).** Una mitigazione si valuta dopo aver letto la politica
  vigente; non si aggiunge carico artificiale senza una decisione dell'utente.

## Domande aperte

Nessuna. L'ultima domanda (organizzazione della verifica reale) è chiusa con D8: l'utente ha scelto
l'opzione 2.
