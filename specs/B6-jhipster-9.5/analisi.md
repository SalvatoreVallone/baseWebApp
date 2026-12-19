# B6 — Aggiornamento a JHipster 9.5

**Stato:** approvata (2026-12-19: D1 B, D2 B, D3–D7 come raccomandato) · **Ambito:** framework · **Autore:** analista · **Data:** 2026-12-19

## Contesto e obiettivo

Riga B6 di `docs/sviluppo-autonomo.md` §2 e §2.1 punto 9: portare la base a JHipster 9.5 con
Spring Boot 4.2, rigenerando e verificando tutto. Dependabot non propone queste minor (regole di
B2d1 in `.github/dependabot.yml`), quindi l'aggiornamento va pianificato a mano. Lo step chiude anche
lo scostamento di patch introdotto in B2d (parent Spring Boot 4.1.3 invece della 4.1.1 di JHipster 9.4).

**Obiettivo:** la base genera e compila come un progetto JHipster 9.5.0, con tutte le
personalizzazioni degli step B1–B4f intatte, nessuna versione di dipendenza più vecchia di oggi e
la stessa verifica verde di prima (backend, frontend, immagine, scenari di deploy, browser con CSP).

## Fatti verificati (2026-12-19)

### Versioni

| Cosa | Oggi nel repo | JHipster 9.5.0 | Fonte |
|------|---------------|----------------|-------|
| `generator-jhipster` | 9.4.0 (`package.json`, `.yo-rc.json` `jhipsterVersion`) | **9.5.0, pubblicata il 2026-12-04** (`latest` su npm; esiste anche `10.0.0-beta.0` come `beta`) | `npm view generator-jhipster versions/time/dist-tags` |
| `tech.jhipster:jhipster-framework` | 9.4.0 | 9.5.0, presente su Maven Central | `maven-metadata.xml` di Central |
| Parent Spring Boot (app) | 4.1.3 (B2d) | **4.2.0** (`spring-boot-dependencies-4.pom` del generatore e `jhipster-parent` 9.5.0) | tarball npm, pom di Central |
| Override di JHipster 9.5 | — | `tomcat.version` = **11.0.29** scritto nel pom (Spring Boot 4.2.0 porta Tomcat 11.0.27, con vulnerabilità) | `spring-boot-dependencies-4-overrides.yml` del tarball |
| Spring Boot disponibili | — | 4.1.4 e **4.2.1** pubblicate il 2026-12-17; la 4.2.1 porta **Tomcat 11.0.30**, Jackson 3.1.9, Hibernate 7.4.18, Liquibase 5.0.5 | pom di Central |
| Angular | runtime 22.3.2, CLI/build 22.3.0 (già portati da Dependabot, PR #19 in B2d1) | runtime 22.3.2, CLI/build 22.3.0: **nessun salto** | `angular/resources/package.json` del tarball |
| typescript-eslint, eslint, vitest | 8.74.0, 10.16.0, 4.1.12 | 8.74.0, 10.16.0, 4.1.12: già allineati | idem |
| axios, swagger-ui-dist | 1.22.0, 5.36.0 | 1.22.0, 5.36.0: già allineati | `client/resources/package.json` |
| Node / npm nel pom | `v24.21.0` / `12.0.2` | `24.23.0` / `12.2.3` | `init/resources/.node-version`, `common/resources/package.json` |
| Maven wrapper | 3.10.2 | 3.10.2 | template del wrapper |
| Plugin Maven (checkstyle, jacoco, sonar, spotless, properties, archunit) | già alle versioni 9.5 (Dependabot) | stesse | `server/resources/pom.xml` |
| springdoc | 3.2.1 | 3.2.1 (`jhipster-parent` 9.5.0) | pom di Central |
| Immagine Postgres (dev, Testcontainers) | `postgres:18.6` | `postgres:18.7` | `server/resources/Dockerfile` |
| Java | 21 (build), immagine `eclipse-temurin:25-jre-noble` | raccomandato 21, compatibili 21 e 25: invariato | `generator-constants.js` |

Il tarball è stato scaricato con `npm pack --ignore-scripts` e confrontato file per file con quello
di 9.4.0, **senza eseguirlo**. Le note di rilascio non sono raggiungibili da questa sessione
(github.com e jhipster.tech rifiutati dal proxy): l'elenco dei cambiamenti qui sotto viene dal diff
dei template, non dalle note ufficiali.

### Cambiamenti di 9.5 che toccano questa configurazione

Configurazione di `.yo-rc.json`: monolite, JWT, Maven, Angular, PostgreSQL, Ehcache, i18n `en`+`it`,
nessuna entità. Dei 136 file cambiati nel pacchetto, quelli che producono un output diverso per noi:

| Area | Cambiamento in 9.5 | File generati |
|------|--------------------|---------------|
| Spring Boot | 4.1.1 → 4.2.0 e `tomcat.version` 11.0.29 come proprietà del pom | `pom.xml` |
| Liquibase | nessun cambiamento: il plugin Maven resta `liquibase-hibernate6` anche nella generazione 9.5.0 (corretto dopo la revisione) | — |
| Errori RFC 7807 | `ExceptionTranslator`: ogni `AuthenticationException` → 401 (prima solo `BadCredentialsException`); `PropertyReferenceException` (sort su un campo inesistente) resta **500**, ma nel profilo `prod` il `detail` diventa "Invalid sort property" invece del messaggio tecnico (corretto dopo la revisione: la lettura iniziale del template diceva 400); filtro dei messaggi con nomi di classe qualificati via regex; per gli errori di binding si usa il codice invece del messaggio | `ExceptionTranslator.java`, `ExceptionTranslatorIT.java`, `ExceptionTranslatorTestController.java` |
| Password | `ManagedUserVM.PASSWORD_MAX_LENGTH` 100 → **72** (limite di BCrypt) e controllo in byte UTF-8 in `AccountResource` | `ManagedUserVM.java`, `AccountResource.java` |
| Immagine | `entrypoint.sh` di Jib aggiunge `-XX:-UseBASE64Intrinsics` dopo `JAVA_OPTS`, come mitigazione di "Java4Shell" (CVE-2026-114938, secondo il commento del template; non verificata qui) | `src/main/docker/jib/entrypoint.sh` |
| Frontend | `angular.json`: `"serviceWorker": "ngsw-config.json"` nella configurazione `production` (il service worker resta disattivato in `app.config.ts`, `enabled: false`) | `angular.json` |
| Lint | `@typescript-eslint/no-unsafe-class-instance-assignment: 'off'` aggiunta dal generatore: è **la stessa riga** che B2d1 ha aggiunto a mano | `eslint.config.ts` |
| Icone | `faTrash` in `font-awesome-icons.ts` | `src/main/webapp/app/config/font-awesome-icons.ts` |
| Admin (form e liste) | icona `trash` nei pulsanti e dialoghi di cancellazione; pulsante *Back* nei form e nelle liste di utenti e authority, con la chiave esistente `entity.action.back` (nessuna chiave nuova) | `admin/authority/**`, `admin/user-management/**` (HTML e `*.spec.ts`) |
| Docker (dev) | immagini `prom/prometheus` v3.16.0, `grafana/grafana` 13.3.2, `sonarqube` 26.11.0.134175-community; in `postgresql.yml` un commento su dove montare i volumi di Postgres 18 (`/var/lib/postgresql/`, vedi nota di T3 in `tasks.md`) | `src/main/docker/monitoring.yml`, `sonar.yml`, `postgresql.yml` |
| Maven wrapper | Maven 3.9.16 → 3.10.2 nel template: il repo è già a 3.10.2 (Dependabot), nessun cambiamento | `.mvn/wrapper/maven-wrapper.properties` |
| npm scripts | nuovi `pretry-it` / `try-it` (jar di prod avviato col profilo `secret-samples`, solo locale) | `package.json`, `README.md` |
| Versioni | Node, npm, Postgres 18.7, `generator-jhipster` 9.5.0, `jhipster-framework` 9.5.0 | `pom.xml`, `package.json`, `.yo-rc.json`, `src/main/docker/*.yml`, `DatabaseTestcontainer.java` |
| i18n | **nessun template di lingua cambiato** (cambia solo la logica di `languages/generator.js` per `jhipster entity`) | — |

Cambiamenti senza effetto per noi (OAuth2, WebSocket, Elasticsearch, Couchbase, Gradle, Kubernetes,
Heroku, React/Vue, entità): non portano file.

### Divergenza attuale dal codice generato

Il commit B0 (`8a5ed99`) è lo scaffold di JHipster 9.4.0. Da allora sono stati modificati **57 file
generati** (più i file nuovi, che la rigenerazione non tocca): `git diff --name-status 8a5ed99 HEAD`
escludendo i file aggiunti, `docs/`, `specs/`, `.claude/` e `starters/`.

## Personalizzazioni da preservare

Rischio: **alto** = il file cambia anche in 9.5 (conflitto probabile); **medio** = il file è
generato e cambia la sua formattazione o le versioni; **basso** = 9.5 non tocca il file.

| # | Personalizzazione | Step | File | Rischio | Regola di risoluzione |
|---|-------------------|------|------|---------|-----------------------|
| P1 | Parent Spring Boot fuori dalla versione di JHipster, con commento `B2d` | B2d | `pom.xml` | alto | Versione secondo **D2**; il commento `B2d` si sostituisce con quello di B6 |
| P2 | `commons-text` fissata in `dependencyManagement` (enforcer) | B2d | `pom.xml` | alto | Si tiene finché l'enforcer la richiede: verificarlo con `verify` senza la voce; se passa, si rimuove e lo si scrive nel registro |
| P3 | Profilo Maven `security` (dependency-check, soglia CVSS 7 letta da `security.yml`) | B2, B2d | `pom.xml` | alto | Si tiene identico |
| P4 | Jib multi-arch amd64+arm64, `jib-maven-plugin` 3.5.3, immagine `eclipse-temurin:25-jre-noble`, `to.image` locale | B4, B2d | `pom.xml` | alto | Si tiene; il generatore rimetterebbe `jib-maven-plugin.architecture` |
| P5 | Versioni di plugin e librerie più nuove di 9.4 (Dependabot) | B2d1 | `pom.xml`, `package.json` | alto | **Mai un downgrade**: in conflitto vince la versione più alta |
| P6 | `starters/*/target/` negli ignore di ESLint | B3 | `eslint.config.ts` | alto | Si tiene |
| P7 | Regola `no-unsafe-class-instance-assignment` disattivata con commento "da rivalutare in B6" | B2d1 | `eslint.config.ts` | alto | Si prende la riga del generatore (identica) e si **toglie il commento**: la regola ora è disattivata da JHipster, lo scostamento sparisce |
| P8 | `optimization` di produzione esplosa con `inlineCritical: false` (CSP senza script inline) | B2/B4 | `angular.json` | alto | Si tiene; la riga `serviceWorker` di 9.5 si aggiunge accanto secondo **D4** |
| P9 | `README.md` riscritto in italiano | B4 (PR #15) | `README.md` | alto | Si tiene il nostro testo; dal generatore si prendono solo i link di versione 9.4.0 → 9.5.0 e, se l'utente lo vuole, la sezione `try-it` (**D6**) |
| P10 | Fallback della versione su `package.json` (`__VERSION__`) | B4e | `build-plugins/define-esbuild.ts` | basso | Si tiene |
| P11 | `SKIP_ERROR_ALERT` nell'interceptor degli errori | B4d | `error-handler.interceptor.ts` | basso | Si tiene |
| P12 | Script di caricamento estratto da `index.html` in `content/js/loading-error.js` (CSP `script-src 'self'`) | B4 | `index.html` | basso | Si tiene |
| P13 | Script inline di Swagger UI spostato in `swagger-ui/swagger-init.js`; la cartella `swagger-ui/` resta negli ignore di ESLint (ignore già presente nel template) | B4d | `swagger-ui/index.html`, `swagger-init.js` | basso | Si tiene |
| P14 | Navbar con `<button>` al posto dei link `javascript:`, menu admin legato agli endpoint esposti | B4e, B4d | `navbar.html/.ts/.scss/.spec.ts` | basso | Si tiene |
| P15 | Rotte admin con guard sugli endpoint, Metrics senza `threaddump` se non esposto, *Show Stacktrace* come `<button>` | B4d | `admin.routes.ts`, `metrics.*`, `jvm-threads.html`, `metrics-modal-threads.*` | basso | Si tiene |
| P16 | Riferimenti `#email`/`#newPassword` (NG0951) | B4e | `password-reset-*` | basso | Si tiene |
| P17 | Messaggio di rate limit nella pagina di login | B2b | `login.html/.ts/.spec.ts`, `i18n/*/login.json` | basso | Si tiene |
| P18 | Regex enumerata del misuratore di forza password | B3b | `password-strength-bar.ts` | basso | Si tiene |
| P19 | Activation e reset key tolte dai log | B3b | `UserService.java` | basso (in 9.5 cambia solo il ramo Elasticsearch) | Si tiene |
| P20 | `LoginRateLimitFilter` nella catena, CSP e `forward-headers` di prod, HSTS | B2, B2b, B4 | `SecurityConfiguration.java`, `application-prod.yml` | basso (in 9.5 cambia solo il ramo OAuth2+WebSocket) | Si tiene; la stringa CSP di `application-prod.yml` resta identica |
| P21 | Esposizione dell'actuator in prod (`health,info,prometheus,metrics,jhimetrics`), `management.info.git/build.enabled: false` | B2, B4d, B4f | `application-prod.yml` | basso | Si tiene |
| P22 | Proprietà `application.security.login-rate-limit.*`, metrica `security.authentication.rate-limited`, costante del problem 429 | B2b | `ApplicationProperties.java`, `SecurityMetersService.java`, `ErrorConstants.java`, `application.yml` | basso | Si tiene |
| P23 | `SpaWebFilter` modificato | B1/B4 | `SpaWebFilter.java` | basso | Si tiene |
| P24 | Test di sicurezza adattati | B2b | `AuthenticationIntegrationTest.java`, `JwtAuthenticationTestUtils.java`, `SecurityMetersServiceTests.java` | basso | Si tiene |
| P25 | Testi italiani e inglesi corretti (B3e, B3e2) | B3e, B3e2 | `src/main/webapp/i18n/**`, `messages_it.properties` | basso (nessun template di lingua cambiato) | Si tiene; **nessun file i18n deve cambiare** |
| P26 | Ignore di `.gitignore` (target degli starter, `.env`, `*.dump`) | B3, B4 | `.gitignore` | basso | Si tiene |
| P27 | Regole Dependabot (solo patch per Spring Boot, `tech.jhipster`, `generator-jhipster`) | B2d1 | `.github/dependabot.yml` (non generato) | nessuno | Restano valide anche dopo 9.5; si aggiorna solo il commento che cita B6 |
| P28 | File di produzione propri: compose, Caddyfile, `smoke-test.sh`, `.env.example`; workflow `ci.yml`, `image.yml`, `security.yml` | B4, B2d | `src/main/docker/prod/**`, `.github/**` (non generati) | nessuno | Il generatore non li tocca; `postgres:18.6` lì va allineato a mano secondo **D7** |
| P29 | Sei file riformattati da prettier 3.10 e prettier-plugin-java 2.12 (il generatore 9.5 usa prettier 3.9.6 e plugin-java 2.10.3) | B2d1 | vari | medio | Dopo l'applicazione si rilancia la formattazione del progetto (`npm run prettier:format`): vince lo stile della versione di prettier del repo |

## Opzioni e raccomandazione dell'analista

### D1 — Strategia di aggiornamento

| Opzione | Come | Pro | Contro |
|---------|------|-----|--------|
| **A** `jhipster upgrade` | Il comando crea un ramo orfano `jhipster_upgrade`, genera con la versione attuale, lo unisce con `--strategy ours`, rigenera con la nuova e unisce di nuovo | Previsto da JHipster | Lascia nel branch della PR un ramo orfano e due merge commit; per funzionare la volta dopo serve che `jhipster_upgrade` resti e che la sua storia sia antenata di `main`, ma su `main` si fa "Squash and merge" (§3.3), quindi quella storia si perde; rigenera con `--force` nella cartella di lavoro |
| **B** Delta 9.4 → 9.5 in un ramo locale usa e getta, applicato con merge a 3 vie | Si genera la stessa `.yo-rc.json` con 9.4.0 e con 9.5.0 in due cartelle temporanee, si committano in un ramo orfano **solo locale** (9.4 poi 9.5) e si fa `git cherry-pick --no-commit` del commit 9.5 sul branch dello step | Stessa logica a 3 vie di A, con base esplicita e controllabile (la generazione 9.4 si confronta con B0); il delta da applicare è piccolo e leggibile; nessuna storia estranea nella PR; i file che 9.5 non cambia (i18n compresi) non vengono toccati | Va fatto a mano, con attenzione alle opzioni del generatore; il ramo usa e getta va cancellato |
| **C** Solo versioni a mano | Si alzano `generator-jhipster`, `jhipster-framework`, parent e poche altre versioni | Diff minimo | Perde i cambiamenti dei template (`ExceptionTranslator`, password a 72 byte, flag dell'entrypoint, `serviceWorker`, override di Tomcat): la base non sarebbe più "un progetto JHipster 9.5" e la prossima rigenerazione esploderebbe |

**Raccomandazione: B.** Scartata A per la storia estranea e per l'incompatibilità con lo squash
merge; scartata C perché lascia la base a metà fra 9.4 e 9.5.

### D2 — Versione di Spring Boot dell'app

| Opzione | Effetto |
|---------|---------|
| **A** 4.2.0 con l'override `tomcat.version` 11.0.29 del generatore | Esattamente JHipster 9.5: nessuno scostamento. Dependabot proporrà la 4.2.1 il lunedì successivo (patch ammessa da B2d1) |
| **B** 4.2.1, togliendo l'override `tomcat.version` | Patch più recente: Tomcat **11.0.30** (più nuova dell'override), senza proprietà forzate. Resta uno scostamento di **patch** da JHipster, dello stesso tipo di B2d, da documentare in `sicurezza.md` §5.1 |

**Raccomandazione: B.** Lasciare `tomcat.version` 11.0.29 con la 4.2.1 farebbe **scendere** Tomcat
(11.0.30 → 11.0.29): l'override va tolto in ogni caso se si sale alla 4.2.1. Alternativa scartata: A
porta in `main` una versione che Dependabot sostituirebbe subito, con una PR in più da verificare.

### D3 — Starter AI/ML e `consumer-check`

Il parent dello starter (`starters/ai-ml-integration-starter/pom.xml`) e del consumer di prova
(`starters/consumer-check/pom.xml`) è 4.1.3.

| Opzione | Effetto |
|---------|---------|
| **A** Allineare entrambi alla versione di D2 in questo step; versione dello starter ancora `-SNAPSHOT`, voce nella sezione `Unreleased` del CHANGELOG e tabella del README aggiornata. Nessuna release in B6 | Starter, app e consumer di prova sulla stessa Spring Boot; i consumer nuovi (B5) partono da JHipster 9.5 |
| **B** Lasciarli su 4.1.x (solo patch, 4.1.4) | Lo starter resta compilato contro la 4.1, compatibile con consumer su JHipster 9.4; lo scarto con l'app cresce |

**Raccomandazione: A.** Lo starter non finisce nell'immagine e non ha dipendenze JHipster, ma il
consumer di riferimento è la base stessa. Quando rilasciarlo e con quale numero (`0.1.1` o `0.2.0`,
README dello starter "Versioni") resta una decisione separata, fuori da B6.

### D4 — Service worker nella build di produzione

9.5 aggiunge `"serviceWorker": "ngsw-config.json"` alla configurazione `production`: la build
emette `ngsw-worker.js` e `ngsw.json`, ma `provideServiceWorker('ngsw-worker.js', { enabled: false })`
non lo registra.

| Opzione | Effetto |
|---------|---------|
| **A** Accettare la riga del generatore | Nessuno scostamento; due file statici in più nell'immagine, nessun worker registrato, CSP invariata |
| **B** Toglierla | Build identica a oggi, ma uno scostamento nuovo da JHipster da portarsi a ogni rigenerazione |

**Raccomandazione: A**, con la verifica nel browser che nessun service worker risulti registrato
(AC10). Attivare la PWA resta fuori ambito: cambierebbe cache e aggiornamenti dell'app.

### D5 — Cambiamenti di comportamento del backend di 9.5

Sort su un campo inesistente: resta 500, con `detail` "Invalid sort property" nel profilo `prod` (corretto dopo la revisione, decisione dell'utente 2026-12-19; la prima stesura diceva 400); ogni `AuthenticationException` → 401; password
oltre 72 byte rifiutate con 400 in registrazione, cambio e reset (le password già salvate restano
valide al login: BCrypt ne usava comunque solo i primi 72 byte, e `LoginVM` resta a 100).

| Opzione | Effetto |
|---------|---------|
| **A** Accettarli tutti come da generatore | Errori più corretti per RFC 7807 e per la paginazione di `convenzioni-api.md` §3; nessuno scostamento |
| **B** Rifiutarne qualcuno | Divergenza da JHipster nei file di errore e account |

**Raccomandazione: A.** Il rate limit del login (B2b) conta come fallimento qualunque risposta non
2xx, quindi non cambia. Il frontend limita già la password a 50 caratteri; restano possibili 400
generici solo con password di 50 caratteri multibyte (oltre 72 byte), caso marginale annotato nei
rischi.

### D6 — Sezione `try-it` del README e script `try-it`

Gli script `pretry-it`/`try-it` arrivano in `package.json` con il generatore; il README di 9.5 li
documenta. Il nostro README è riscritto.

**Raccomandazione:** tenere gli script (sono del generatore e solo locali) e **non** aggiungere la
sezione al README, che resta quello di B4; aggiornare solo i link alla documentazione 9.5.0.
Alternativa scartata: togliere gli script, scostamento da JHipster senza un beneficio.

### D7 — Postgres 18.7 nei file non generati

Il generatore porta `postgres:18.7` in `src/main/docker/postgresql.yml` e in `DatabaseTestcontainer`.
Il compose di produzione (`src/main/docker/prod/compose.yml`) e lo scenario cloud di `image.yml`
usano `postgres:18.6` scritto a mano.

**Raccomandazione:** allinearli a 18.7 nello stesso step, così test, CI e produzione usano la stessa
minor di Postgres. Alternativa scartata: lasciarli a 18.6, che fa provare in CI una versione diversa
da quella dei test.

## Requisiti

- R1 — Il progetto dichiara JHipster 9.5.0 ovunque: `.yo-rc.json`, `generator-jhipster` in
  `package.json`, `jhipster-framework` nel pom.
- R2 — Il parent Spring Boot dell'app segue **D2**; nessuna proprietà del pom forza una libreria a
  una versione più vecchia di quella che Spring Boot porterebbe.
- R3 — Tutti i cambiamenti dei template di 9.5 che toccano questa configurazione sono applicati (o
  esclusi per decisione esplicita D4–D7).
- R4 — Le personalizzazioni P1–P29 sono preservate secondo la loro regola.
- R5 — Nessuna dipendenza npm o Maven scende di versione rispetto a prima dello step.
- R6 — La verifica completa resta verde, con un numero di test non inferiore a prima.
- R7 — Nessuna storia git estranea nella PR (niente ramo `jhipster_upgrade`, niente commit orfani).
- R8 — Starter e consumer di prova secondo **D3**.
- R9 — Documentazione allineata: versioni, scostamenti, registro.

## Fuori ambito

- JHipster 10 (`10.0.0-beta.0` è solo beta).
- B2d2: la CVE-2026-136270 della glibc nell'immagine `eclipse-temurin:25-jre-noble` dipende da
  Temurin, non da JHipster (vedi rischio R-3).
- Attivare la PWA o il service worker.
- Release dello starter su Maven Central.
- Cambiare la versione di Java della build (resta 21).
- Le vulnerabilità accettate del generatore (`sicurezza.md` §6): `generator-jhipster` 9.5.0 tiene
  ancora `simple-git` 3.36.0; si rivalutano nel task di documentazione, senza override nuovi.

## Criteri di accettazione

- **AC1** — Dato il branch dello step, quando si leggono `.yo-rc.json`, `package.json` e `pom.xml`,
  allora `jhipsterVersion` e `generator-jhipster` sono `9.5.0`, `jhipster-framework.version` è
  `9.5.0` e il parent `spring-boot-starter-parent` è la versione scelta in D2; con D2-B non c'è la
  proprietà `tomcat.version` e `./mvnw help:evaluate -Dexpression=tomcat.version -q -DforceStdout`
  stampa una versione ≥ 11.0.30.
- **AC2** — Dato il confronto fra la rigenerazione 9.4.0 fatta nel task T2 e il commit B0
  (`8a5ed99`), quando si esegue `git diff --stat` fra i due alberi (esclusi `node_modules`, `docs/`,
  `specs/`, `.claude/`), allora non ci sono differenze, oppure ogni differenza è spiegata nella PR:
  la base del merge a 3 vie è valida.
- **AC3** — Data una rigenerazione 9.5.0 pulita (stessa `.yo-rc.json`) in una cartella temporanea,
  quando la si confronta coi file generati del branch, allora ogni differenza corrisponde a una
  personalizzazione P1–P29 o a una decisione D2–D7; l'elenco delle differenze è nella PR.
- **AC4** — Dato il branch, quando si cercano le personalizzazioni a rischio, allora sono tutte
  presenti: `SKIP_ERROR_ALERT` in `error-handler.interceptor.ts`, `LoginRateLimitFilter` in
  `SecurityConfiguration`, la stringa `content-security-policy` di `application-prod.yml` identica a
  prima, `management.info.git.enabled: false` e `management.info.build.enabled: false`, le due
  piattaforme Jib e il profilo `security` nel pom, `starters/*/target/` negli ignore di ESLint,
  `inlineCritical: false` in `angular.json`, `swagger-init.js` e `loading-error.js`; e
  `git diff main -- src/main/webapp/i18n src/main/resources/i18n` è vuoto.
- **AC5** — Dato il confronto delle versioni prima e dopo (script o tabella nella PR su
  `package.json`, `package-lock.json` per le dipendenze dirette e proprietà/parent del pom), quando
  lo si esegue, allora nessuna versione è scesa.
- **AC6** — Dato il branch, quando si esegue `./mvnw -ntp -Dskip.installnodenpm -Dskip.npm verify`
  con Docker attivo, allora termina con successo (unitari, IT con Testcontainers, modernizer,
  enforcer) e il numero di test eseguiti non è inferiore a quello di `main` misurato in T1.
- **AC7** — Dato il branch, quando si eseguono `npm run lint`, `npm run prettier:check`, `npm test` e
  `npm run webapp:build:prod`, allora sono tutti verdi, `npm test` esegue almeno tanti test quanti su
  `main` (T1), ed `eslint.config.ts` disattiva `no-unsafe-class-instance-assignment` con la riga del
  generatore, senza il commento "da rivalutare in B6".
- **AC8** — Dato il branch, quando si esegue
  `node .claude/skills/etichette-i18n/controlla-i18n.mjs --rigoroso`, allora l'exit code è 0.
- **AC9** — Dato un admin autenticato, quando chiama `GET /api/admin/users?sort=inesistente,asc`
  (lo stesso vale per `GET /api/users`), allora riceve **400** (controllo dei campi ammessi delle
  risorse generate, comportamento invariato rispetto a prima). Dato un endpoint che passa il
  `Pageable` direttamente a Spring Data, quando il sort è su un campo inesistente, allora la risposta
  resta **500** `application/problem+json` con `message` `error.http.500`; nel profilo `prod` il
  `detail` è `Invalid sort property`, senza nomi di classe (non coperto da test, dichiarato nella PR).
  Dato un client qualsiasi, quando chiama `POST /api/register` o `POST /api/account/change-password`
  con una password di 73 byte UTF-8 (37 caratteri), allora riceve 400; con 72 byte il cambio password
  riesce. Coperto da IT (`UserResourceIT`, `AccountResourceIT`).
  *Corretto dopo la revisione, decisione dell'utente 2026-12-19: la prima stesura prevedeva 400
  "Invalid sort property" per ogni sort non valido; nessuna mappatura di `PropertyReferenceException`
  a 400.*
- **AC10** — Data l'immagine di produzione avviata col compose di produzione (CSP di
  `application-prod.yml` e Caddy), quando si naviga nel browser login, home, account, password e le
  pagine admin esposte (metrics, health, configurazione se esposta, gestione utenti), allora la
  console non mostra violazioni CSP né errori diversi dai 401 di `/api/account` da anonimo già
  accettati in B4e, e `navigator.serviceWorker.getRegistrations()` restituisce un elenco vuoto.
- **AC11** — Dato il run della PR, quando termina il job dell'immagine, allora lo smoke test e gli
  scenari server e cloud sono verdi, e tempo di avvio e memoria dopo lo smoke test restano entro il
  +20% dei valori di riferimento dell'ultimo run su `main` (server: 8,2 s e 351 MiB; cloud: 7,5 s e
  316 MiB, 5 connessioni TLS su 5).
- **AC12** — Dato il run della PR, quando termina la scansione Trivy, allora non ci sono
  vulnerabilità CRITICAL/HIGH correggibili **oltre** a quelle già aperte in B2d2, ora "CVE
  dell'immagine base Temurin" (CVE-2026-136270 su `libc6`, `libc-bin`, `locales`; CVE-2026-150246
  su `login`/`passwd`, aggiunta dopo la revisione, decisione dell'utente 2026-12-19); `npm audit --omit=dev --audit-level=high` dà 0
  e il riepilogo di dependency-check non mostra High/Critical nuove.
- **AC13** — Dato il container dell'app avviato dall'immagine, quando si legge la riga di comando del
  processo Java (`docker exec … cat /proc/1/cmdline` o `ps`), allora contiene
  `-XX:-UseBASE64Intrinsics` dopo le opzioni di `JAVA_OPTS`.
- **AC14** — Con D3-A: quando si eseguono `./mvnw -ntp -f starters/ai-ml-integration-starter/pom.xml verify`
  e la prova di release (`release-dry-run.sh` + `consumer-check.sh`), allora sono verdi con il
  parent della versione di D2, e il CHANGELOG dello starter ha la voce nella sezione `Unreleased`.
- **AC15** — Data la PR, quando si legge la sua storia, allora non contiene il ramo
  `jhipster_upgrade` né commit di generazione orfani, e nel repository remoto non esiste un ramo
  `jhipster_upgrade`.
- **AC16** — Dato il branch, quando si leggono `sicurezza.md` §5.1, `sviluppo-autonomo.md` (riga B6,
  §2.1 punto 9, registro), il README e il README dello starter, allora riportano JHipster 9.5.0, la
  versione di Spring Boot scelta, lo scostamento di patch se D2-B, e §6 di `sicurezza.md` dice se
  le vulnerabilità accettate del generatore sono cambiate con 9.5.0.

## Impatti

| Area | Impatto | Riferimento |
|------|---------|-------------|
| API (`/api/v1`, errori RFC 7807) | `ExceptionTranslator` di 9.5: tutte le `AuthenticationException` 401, filtro dei messaggi tecnici più preciso (sort non valido con `Pageable` grezzo: resta 500, `detail` "Invalid sort property" in `prod`; le risorse utenti danno già 400). Nessun endpoint nuovo né cambio di percorso. In `convenzioni-api.md` §3 si descrive il comportamento reale del sort non valido (corretto dopo la revisione, decisione dell'utente 2026-12-19) | `docs/convenzioni-api.md` §2, §3 |
| Modello dati / JDL | Nessuna entità; Liquibase 5.0.x e Hibernate 7.4 da Spring Boot 4.2: nessun changelog nuovo atteso. Il plugin Maven resta `liquibase-hibernate6` (solo `liquibase:diff`), come nella generazione 9.5.0 | `docs/guida-entita-jdl.md` |
| Sicurezza (accessi, log, dati sensibili) | Password massima 72 byte (allineata a BCrypt); Tomcat ≥ 11.0.29/30; flag JVM di mitigazione nell'entrypoint; CSP e catena di sicurezza invariate. Nessun dato sensibile nuovo nei log. Dipendenze del generatore: `simple-git` 3.36.0 ancora fissato | `docs/sicurezza.md` §5.1, §6, §8 |
| Frontend | Nessun salto di Angular (già 22.3); `serviceWorker` nella build di produzione (D4), `faTrash`, regola di lint ora nel generatore | |
| Starter AI/ML | Parent allineato secondo D3, nessun cambio di API dello starter | README dello starter |
| CI e immagine | Postgres 18.7 in `image.yml` (D7); stesso flusso di job; Trivy dipende ancora da B2d2 | `docs/deploy.md`, `docs/sicurezza.md` §5 |

## Testi e chiavi i18n

Nessuna chiave nuova: 9.5 non cambia i template di lingua per questa configurazione (diff del
pacchetto: cambia solo `languages/generator.js`). Se la rigenerazione mostrasse differenze nei file
`i18n/**`, il coder non le applica e le passa all'agente `etichette` (task T11, condizionale), con
la proposta da scrivere qui prima di procedere.

| Chiave | en | it | Dove |
|--------|----|----|------|
| — | — | — | — |

## Rischi e decisioni

- **R-1 Conflitti in `pom.xml` e `package.json`.** Sono i file più personalizzati e quelli che 9.5
  cambia di più. Regola P5: nessun downgrade; AC5 lo controlla.
- **R-2 Override di Tomcat.** Con Spring Boot 4.2.1 la proprietà `tomcat.version` 11.0.29 del
  generatore abbasserebbe Tomcat: va tolta (D2-B). Alla prossima rigenerazione 9.5.x il generatore
  la rimetterà: il registro deve dirlo.
- **R-3 Trivy rosso per B2d2.** Se l'immagine Temurin non ha ancora la glibc 8.13, il job
  dell'immagine resta rosso indipendentemente da B6. AC12 chiede "nessuna vulnerabilità in più", non
  il job verde; l'eventuale merge con Trivy rosso resta una scelta dell'utente, come per PR #33.
- **R-4 Formattazione.** Il generatore formatta con prettier 3.9.6, il repo usa 3.10 (B2d1): dopo
  l'applicazione si riformatta col prettier del repo (P29), altrimenti `prettier:check` e
  `npm run lint` falliscono.
- **R-5 Esecuzione del generatore.** Richiede di installare ed eseguire `generator-jhipster` 9.4.0 e
  9.5.0 (dipendenze con advisory accettate, `sicurezza.md` §6): si esegue solo in cartelle temporanee
  fuori dal repo, sulla nostra `.yo-rc.json`, senza blueprint. Le opzioni (`--skip-install`,
  `--skip-git`, `--force`, `--no-insight`, `--skip-checks`) vanno controllate con
  `jhipster app --help` della versione usata, non assunte.
- **R-6 Determinismo della generazione.** `creationTimestamp` e `jwtSecretKey` sono in
  `.yo-rc.json`, quindi timestamp di Liquibase e segreto di esempio restano uguali; AC2 lo verifica
  sul lato 9.4.
- **R-7 Password multibyte.** Il frontend accetta 50 caratteri, il backend ora 72 byte: una
  password di 50 caratteri multibyte può ricevere un 400 generico. Caso marginale, non si corregge
  in B6 (sarebbe uno scostamento dal generatore); da rivedere se emerge.
- **R-8 Note di rilascio non lette.** Non raggiungibili da questa sessione: un cambiamento non
  visibile nei template (per esempio in `jhipster-framework` 9.5.0 o in Spring Boot 4.2) può
  emergere solo dai test. Mitigazione: verifica completa (AC6–AC13); se la sessione del coder
  raggiunge github.com, legge le note di 9.5.0 e di Spring Boot 4.2 e le riassume nella PR.
- **R-9 Dependabot nel frattempo.** Il lunedì Dependabot può aprire PR di patch (per esempio Spring
  Boot 4.1.4 o la stessa 4.2.1 dopo il merge): quelle sulla 4.1.x vanno chiuse senza merge quando B6
  entra.

## Domande aperte

- [ ] **D1** — Strategia: B (delta 9.4 → 9.5 con merge a 3 vie in un ramo locale usa e getta)?
- [ ] **D2** — Spring Boot dell'app: B (4.2.1, senza override di Tomcat) o A (4.2.0 come JHipster)?
- [ ] **D3** — Starter e consumer di prova allineati alla stessa Spring Boot dell'app (A)?
- [ ] **D4** — Accettare la riga `serviceWorker` del generatore (A)?
- [ ] **D5** — Accettare i cambiamenti di comportamento del backend di 9.5 (A)?
- [ ] **D6** — Tenere gli script `try-it` senza aggiungere la sezione al README?
- [ ] **D7** — Allineare a `postgres:18.7` anche il compose di produzione e `image.yml`?
