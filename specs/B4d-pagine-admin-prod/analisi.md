# B4d — Pagine admin in produzione

**Stato:** approvata · **Ambito:** framework · **Autore:** analista · **Data:** 2026-12-13

## Contesto e obiettivo

Passo 6 di `docs/sviluppo-autonomo.md` §2.1 (decisione dell'utente in B4: step a parte). Con
l'esposizione minima dell'actuator di B2 (`health,info,prometheus,metrics`, `docs/sicurezza.md` §4)
e OpenAPI spento in prod, alcune pagine dell'amministrazione Angular restano vuote o in errore in
produzione. Da B4e passano qui due residui legati alla CSP di produzione (`script-src 'self'`): il
link *Show Stacktrace* con `href="javascript:…"` e gli script inline di `swagger-ui/index.html`.

**Obiettivo:** in produzione, navigando come `ROLE_ADMIN` con la CSP attiva, ogni voce del menu
*Amministrazione* porta a una pagina che funziona o non compare; nessuna violazione CSP. In dev resta
tutto visibile e funzionante come oggi. L'esposizione dell'actuator resta una scelta di
configurazione, documentata con i rischi.

## Stato attuale (verificato nel codice il 2026-12-13)

### Configurazione

| Tema | Stato | Dove |
|------|-------|------|
| Esposizione actuator, comune (dev) | `configprops, env, health, info, jhimetrics, jhiopenapigroups, logfile, loggers, prometheus, threaddump, caches, liquibase`; `jhimetrics` con `access: read-only` | `application.yml` righe ~27-58 |
| Esposizione actuator, prod | Solo `health,info,prometheus,metrics` (sovrascrive la lista comune) | `application-prod.yml` riga ~51 |
| Valori di `env`/`configprops` | Nessun `show-values` configurato: con Spring Boot 4.1 (parent `4.1.3`) il default è `never`, quindi **anche in dev** la pagina Configuration mostra le chiavi con i valori mascherati | `application.yml`, `pom.xml` |
| OpenAPI | `springdoc.api-docs.enabled: false` se manca il profilo `api-docs`; il gruppo `dev` include `api-docs`; in prod `SPRING_PROFILES_ACTIVE=prod` e `deploy.md` §1.2 vieta `api-docs` | `application.yml` righe ~17-25 e ~106-111 |
| Accessi | `/management/health`, `/health/**`, `/info` pubblici; `/management/**` e `/v3/api-docs/**` solo `ROLE_ADMIN`; `/swagger-ui/**` `permitAll` (file statici) | `SecurityConfiguration.java` righe ~75-95 |
| CSP | Prod: `script-src 'self'` (niente inline né `javascript:`). Comune, usata in dev: `script-src 'self' 'unsafe-inline' 'unsafe-eval' https://storage.googleapis.com`, quindi in dev script inline e URL `javascript:` **funzionano** | `application-prod.yml` riga ~145, `application.yml` riga ~216 |
| `/management/info` | Pubblico; il frontend ne legge `activeProfiles` (`ProfileService`: `inProduction`, `openAPIEnabled`, nastro del profilo) | `layouts/profiles/profile.service.ts` |
| Swagger UI | `src/main/webapp/swagger-ui` è un asset di **tutte** le build, prod compresa (`angular.json`, `assets`); `index.html` ha uno script inline (righe ~19-115) che legge il token da `localStorage`/`sessionStorage` e chiama `/management/jhiopenapigroups` | `angular.json` riga ~40, `swagger-ui/index.html` |

### Pagine del menu *Amministrazione* (navbar.html righe ~60-120, `admin.routes.ts`)

| Pagina | Chiama | Oggi in prod | Rischio di riesporre (anche solo a `ROLE_ADMIN` dietro JWT) | Valore per chi gestisce l'app |
|--------|--------|--------------|-------------------------------------------------------------|-------------------------------|
| Gestione utenti, Authority | `/api/admin/users`, `/api/authorities` | Funzionano | — | Alto |
| **Health** | `/management/health` (dettagli a ADMIN) | Funziona | — (già esposto) | Alto |
| **Metrics** | `/management/jhimetrics` **e** `/management/threaddump` in `combineLatest` (`metrics.ts`) | Due 404: avviso rosso "Not found" (`alert-error.ts`, caso 404) e pagina ferma su *Updating…*, perché `combineLatest` non emette mai | `jhimetrics`: **basso**. Sola lettura, aggrega JVM, HTTP, cache, datasource: gli stessi dati di `prometheus` e `metrics`, già esposti ad ADMIN in prod. `threaddump`: **medio-basso**. Nomi dei thread e stack trace con classi e librerie interne (ricognizione per chi ruba un token admin); ogni chiamata porta la JVM a un safepoint. B2 lo ha escluso apposta | Medio-alto: è l'unico cruscotto della base, che a costo zero non ha Grafana. Il thread dump serve di rado (deadlock) |
| **Configuration** | `/management/configprops`, `/management/env` | Due 404, avviso rosso, pagina vuota | **Alto per poco valore.** Con `show-values: never` i valori sono mascherati, ma restano visibili i nomi di tutte le proprietà e di **tutte le variabili d'ambiente** del processo (sorgente `systemEnvironment`), cioè la mappa dell'infrastruttura. Con `show-values` attivo, Spring Boot 3+ **non** maschera più per parola chiave: JWT secret e password del DB comparirebbero in chiaro | Basso: senza valori mostra solo chiavi. La configurazione si legge da `deploy.md` e dalle variabili del target |
| **Logs** | `GET /management/loggers`, `POST /management/loggers/{name}` | 404, avviso rosso, tabella vuota | **Medio.** Permette di cambiare il livello a runtime: `DEBUG`/`TRACE` su `org.hibernate.orm.jdbc.bind`, `org.springframework.security` o sul codice applicativo può scrivere nei log parametri SQL, dati personali, header; molto volume di log (disco o costo). Le modifiche non sono persistenti (si perdono al riavvio) e non lasciano traccia di audit | Alto per la diagnosi senza riavvio; con dati sensibili (consumer, `sicurezza.md` §7) il rischio cresce |
| **API** | iframe `swagger-ui/index.html`, poi `/management/jhiopenapigroups` e `/v3/api-docs` | **La voce del menu già non compare**: `@if (openAPIEnabled())`, vero solo col profilo `api-docs`. La rotta `/admin/docs` resta raggiungibile digitando l'URL: iframe bianco, script inline bloccato dalla CSP | Medio: l'intero contratto API, inclusi gli endpoint di management (`springdoc.show-actuator: true`). Già escluso da `deploy.md` | Basso in prod (serve in sviluppo) |
| Gateway, Tracker | — | **Non presenti** nell'app generata | — | — |

Endpoint esposti in dev ma **non usati** dalle pagine: `logfile`, `caches`, `liquibase`. In prod è
esposto `metrics` (standard di Spring), che le pagine non usano.

### Residui CSP da B4e

- `metrics-modal-threads.html` riga 52: `<a (click)="…" href="javascript:void(0);">`. In dev non dà
  errori (`'unsafe-inline'` ammette gli URL `javascript:`); in prod la CSP lo segnala in console
  appena la modale è raggiungibile. È l'**unico** `javascript:` rimasto nei template
  (`grep -rn "javascript:" src/main/webapp --include=*.html`).
- `swagger-ui/index.html`: in dev funziona (CSP comune con `'unsafe-inline'`). In prod la pagina è
  servita (`permitAll`, asset di build) ma resta bianca: lo script è bloccato e comunque troverebbe
  `jhiopenapigroups` e `/v3/api-docs` non esposti.

## Opzioni e raccomandazione dell'analista

### D1 — Strategia per le pagine

| Opzione | Cosa | Pro | Contro |
|---------|------|-----|--------|
| (a) Lasciare così | Nessuna modifica | Zero lavoro | Tre voci del menu portano ad avvisi rossi e pagine vuote: è il difetto da chiudere |
| (b) Nascondere per **profilo** | `inProduction` (già in `ProfileService`, da `/management/info`) nasconde Metrics, Configuration e Logs, come oggi `openAPIEnabled` nasconde API | Riusa lo schema di JHipster, nessuna chiamata nuova | Lega il menu al nome del profilo, non a ciò che è esposto: se un deploy riespone `loggers` da variabile d'ambiente, la voce resta nascosta; se un profilo diverso da `prod` restringe l'esposizione, le voci tornano rotte |
| (b') Nascondere in base agli **endpoint esposti** | Il frontend legge una volta la pagina di discovery dell'actuator, `GET /management` (solo ADMIN, `_links` con gli endpoint esposti), e mostra ogni voce solo se i suoi endpoint ci sono. Rotte protette dallo stesso controllo | Il menu segue la configurazione reale; dev mostra tutto senza casi speciali; un deploy può riesporre un endpoint con `MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE` senza ricompilare. Nessun codice backend: discovery è attiva di default e `/management/**` è già sotto ADMIN | Una chiamata HTTP in più (solo per gli admin, una volta); un servizio Angular nuovo |
| (c) Riesporre a ADMIN | Aggiungere endpoint alla lista di prod | Le pagine tornano utili | Ogni endpoint è superficie in più per un token admin rubato (tabella sopra) |
| (d) Combinazione | (b') + (c) solo per ciò che ha rischio basso | | |

**Raccomandazione: (d) = (b') + riesporre solo `jhimetrics`.** Motivo: `jhimetrics` non aggiunge
informazioni rispetto a `prometheus`/`metrics` già esposti e restituisce l'unico cruscotto; tutto il
resto resta chiuso di default e la decisione di aprirlo passa alla configurazione del deploy,
documentata con i rischi. Alternativa scartata (b): più semplice, ma lega il menu al nome del profilo
e rompe di nuovo se un consumer cambia l'esposizione. Alternativa scartata, cioè un flag sulle
funzioni admin in `/management/info`: richiede codice backend e renderebbe pubblico l'elenco di ciò
che è esposto (`/info` è anonimo), mentre la discovery è già solo per ADMIN.

### D2 — Endpoint da esporre in prod di default

| Endpoint | Raccomandazione | Perché |
|----------|-----------------|--------|
| `jhimetrics` | **Sì** (resta `read-only`) | Rischio basso, valore medio-alto (sopra) |
| `threaddump` | No | Escluso da B2; poco valore in esercizio. La pagina Metrics deve funzionare senza (D3) |
| `loggers` | No di default; **attivabile dal deploy** con `MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE`, documentato in `deploy.md` §1.2 e `sicurezza.md` §4 e §7 | Valore alto ma scrittura a runtime senza audit; per un consumer con dati sensibili il default chiuso è quello giusto |
| `env`, `configprops` | **Mai** in prod (scritto in `sicurezza.md` §4) | Mappa delle variabili d'ambiente; con `show-values` sarebbero segreti in chiaro |
| `jhiopenapigroups` + profilo `api-docs` | No (come oggi, `deploy.md` §1.2) | Contratto API completo, serve in sviluppo |

### D3 — Pagina Metrics senza `threaddump`

**Raccomandazione:** la pagina chiama `threaddump` solo se è esposto; altrimenti mostra le metriche
e, al posto del blocco *Threads*, un messaggio breve ("non disponibile in questo ambiente"). Una
chiave i18n nuova. Alternative scartate: riesporre `threaddump` (contraddice B2 per un dato di uso
raro); nascondere il blocco senza dire nulla (pagina incompleta e non spiegata).

### D4 — Rotte digitate a mano per pagine non disponibili

**Raccomandazione:** guard sulle rotte `admin/metrics`, `admin/configuration`, `admin/logs`,
`admin/docs` che, se gli endpoint richiesti non sono esposti (per `docs`: profilo `api-docs` **e**
`jhiopenapigroups`), reindirizza alla pagina `/404` già esistente ("The page does not exist."): niente
chiamate a endpoint inesistenti, niente chiavi nuove. Alternativa scartata: pagina dedicata "non
disponibile in questo ambiente", più chiara ma con una rotta e una chiave in più per un caso che dal
menu non si raggiunge.

### D5 — Show Stacktrace

Si corregge comunque (serve in dev e in ogni deploy che riespone `threaddump`): `<a href="javascript:…">`
diventa `<button type="button" class="btn btn-link p-0 align-baseline">` con lo stesso `(click)` e
gli stessi `<span>`, come fatto in B4e per il menu. Aspetto invariato (link in linea nel titolo),
accessibile da tastiera. Nessuna chiave nuova. Eliminarlo sarebbe sbagliato: in dev la pagina resta.

### D6 — Script inline di Swagger UI

**Raccomandazione:** spostare lo script inline in un file esterno nella stessa cartella (es.
`swagger-ui/swagger-init.js`, caricato con `<script src>`), senza cambiarne il comportamento. In dev
non è necessario (la CSP comune ammette l'inline), ma il file è servito anche dall'immagine di
produzione ed è l'ultimo script inline del bundle: così la pagina è pronta per una CSP stretta se un
giorno OpenAPI venisse riesposto, e lo smoke test può controllarlo come fa per `index.html`.
Alternativa scartata: togliere `swagger-ui` dagli asset della build di produzione (`angular.json`).
Riduce la superficie, ma serve una configurazione di build diversa da dev e si tocca un file
generato da JHipster. Resta un'opzione per l'utente. Rischio da verificare nel task: se
`swagger-ui-bundle.js` richiedesse `'unsafe-eval'` sotto una CSP stretta. Non riguarda la prod
finché OpenAPI resta spento; si annota l'esito senza correggerlo qui.

## Requisiti

- R1 — In prod l'actuator espone `health,info,prometheus,metrics,jhimetrics` (D2); `jhimetrics`
  resta `read-only` e sotto `ROLE_ADMIN`. Il commento di `application-prod.yml` spiega la scelta e
  cita la variabile per riesporre altro.
- R2 — Servizio Angular che legge una sola volta, e solo per un utente `ROLE_ADMIN`, gli endpoint
  esposti da `GET /management` (`_links`). Il risultato si azzera quando cambia l'account (logout,
  login con altro utente). Se la chiamata fallisce, nessun endpoint risulta disponibile e non
  compaiono avvisi d'errore.
- R3 — Menu *Amministrazione*: Metrics visibile se è esposto `jhimetrics`; Configuration se sono
  esposti `configprops` **e** `env`; Logs se è esposto `loggers`; API se è attivo `api-docs`
  (condizione esistente) **e** se è esposto `jhiopenapigroups`. Health, Gestione utenti e Authority
  invariati.
- R4 — Le rotte `admin/metrics|configuration|logs|docs` applicano la stessa regola con un guard; se
  non è soddisfatta reindirizzano a `/404` (D4).
- R5 — Pagina Metrics: `threaddump` si chiama solo se è esposto; senza, le metriche si mostrano lo
  stesso e il blocco *Threads* mostra il messaggio di D3. Con `threaddump` esposto (dev) è invariata.
- R6 — *Show Stacktrace* senza URL `javascript:` (D5); nessun `javascript:` nei template di
  `src/main/webapp`.
- R7 — `swagger-ui/index.html` senza script inline (D6); in dev la pagina API funziona come prima.
- R8 — Test backend: con l'esposizione **letta da `application-prod.yml`** (non duplicata, come la
  CSP nello smoke test), un ADMIN ottiene 200 su `/management/jhimetrics` e 404 su `env`,
  `configprops`, `loggers`, `threaddump`, `liquibase`; un anonimo riceve 401 su `/management` e
  `/management/jhimetrics`.
- R9 — `smoke-test.sh`: senza token, `/management`, `/management/jhimetrics` e `/management/loggers`
  rispondono 401 o 404; `swagger-ui/index.html` senza script inline (stesso controllo di `index.html`).
- R10 — Documentazione: `sicurezza.md` §4 (riga *Actuator* aggiornata, endpoint mai da esporre,
  rischi di `loggers` e `threaddump` se riesposti, menu guidato dagli endpoint esposti), §7 (per un
  consumer con dati sensibili, `loggers` resta chiuso o si accetta il rischio per iscritto);
  `deploy.md` §1.2 (riga `MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE`, facoltativa, con l'avvertenza
  che **sostituisce** la lista e va ripetuta per intero) e §1.6 (controlli nuovi dello smoke test);
  `sviluppo-autonomo.md` §2.1 punto 6 e registro, a fine step.

## Fuori ambito

- Rendere la pagina Configuration utile in dev (`show-values`): oggi mostra valori mascherati anche
  in dev; non si cambia.
- Riscrivere la pagina Metrics su `/management/metrics` standard al posto di `jhimetrics`.
- Audit delle modifiche ai livelli di log.
- Testi non tradotti già presenti nelle pagine admin (es. `metrics.jvm.threads.dump.show` = "Show" in
  `it`, "Expand" e "Total:" scritti nel template di `jvm-threads.html`): sono di **B3e2**.
- **Osservazione per l'utente, non risolta qui:** `/management/info` è pubblico e, con
  `management.info.git.mode: full` ed `env` attivo, a un anonimo dice commit, branch e profili attivi.
  Il frontend ha bisogno solo di `activeProfiles` e `display-ribbon-on-profiles`. Se interessa, è
  una voce per `sicurezza.md` §6 o uno step a parte.

## Criteri di accettazione

- **AC1** — Dato l'immagine di produzione con la configurazione di default, quando un ADMIN apre il
  menu *Amministrazione*, allora vede Gestione utenti, Authority, Metrics e Health, e **non** vede
  Configuration, Logs e API.
- **AC2** — Dato lo stesso deploy, quando l'ADMIN apre *Metrics*, allora la pagina mostra le
  metriche JVM, HTTP e datasource senza restare su *Updating…*, il blocco *Threads* mostra il
  messaggio di non disponibilità, non compare alcun avviso d'errore e nella scheda Rete non c'è
  nessuna richiesta a `/management/threaddump`.
- **AC3** — Dato lo stesso deploy, quando l'ADMIN digita `/admin/configuration`, `/admin/logs` o
  `/admin/docs`, allora vede la pagina 404 dell'app e non parte alcuna richiesta a `env`,
  `configprops`, `loggers`, `jhiopenapigroups` o `/v3/api-docs`.
- **AC4** — Dato il profilo dev, quando un ADMIN usa il menu, allora vede tutte le voci, API
  compresa, e Metrics (con *Threads* ed *Expand*), Configuration, Logs e API funzionano come prima di
  questo step.
- **AC5** — Dato un deploy che aggiunge `loggers` a `MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE`,
  quando l'ADMIN ricarica l'app, allora compare la voce Logs e la pagina elenca e cambia i livelli,
  senza ricompilare. Verifica: test unitari di servizio e navbar con una risposta di discovery che
  include `loggers`.
- **AC6** — Dato un utente non ADMIN, o anonimo, quando naviga l'app, allora il frontend non chiama
  `/management` (nessun 401/403 in console né logout provocato).
- **AC7** — Dato il test backend di R8, quando gira con l'esposizione di `application-prod.yml`,
  allora ADMIN ottiene 200 su `/management/jhimetrics` e 404 su `env`, `configprops`, `loggers`,
  `threaddump` e `liquibase`, e un anonimo 401 su `/management` e `/management/jhimetrics`.
- **AC8** — Dato il job `image` della PR, quando gira `smoke-test.sh`, allora passano anche i
  controlli di R9.
- **AC9** — Dato il codice dello step, quando si cerca `javascript:` nei template HTML di
  `src/main/webapp`, allora non ci sono occorrenze; in dev *Show Stacktrace* / *Hide Stacktrace*
  apre e chiude lo stack del thread, con l'aspetto di un link come prima.
- **AC10** — Dato `swagger-ui/index.html`, quando lo si ispeziona, allora non contiene `<script>`
  senza `src`; in dev la pagina API carica Swagger UI con le API del gruppo predefinito e le chiamate
  "Try it out" autenticate funzionano.
- **AC11** — Dato il compose di produzione in locale con la CSP attiva, quando un ADMIN apre una a
  una tutte le voci del menu *Amministrazione* (e la modale dei thread, se raggiungibile), allora
  nessuna pagina mostra avvisi d'errore o resta vuota senza spiegazione e la console del browser non
  riporta violazioni CSP. Prova nel browser (azione U1).
- **AC12** — Dato lo step completato, quando si leggono `sicurezza.md` §4 e §7 e `deploy.md` §1.2 e
  §1.6, allora riportano l'esposizione di default, gli endpoint da non esporre mai, come riesporne
  uno con i rischi, e i controlli nuovi dello smoke test.
- **AC13** — Dato lo step completato, quando si esegue `controlla-i18n.mjs`, allora non ci sono
  chiavi mancanti e la chiave nuova esiste in `en` e `it`.

## Impatti

| Area | Impatto | Riferimento |
|------|---------|-------------|
| API (`/api/v1`, errori RFC 7807) | Nessuno: nessun endpoint applicativo nuovo. Actuator: `jhimetrics` in più in prod, sotto ADMIN | `docs/convenzioni-api.md` |
| Modello dati / JDL | Nessuno | — |
| Sicurezza (accessi, log, dati sensibili) | Esposizione prod +`jhimetrics` (rischio basso, stessi dati di `prometheus`); `env`/`configprops` dichiarati da non esporre mai; `loggers` attivabile dal deploy con rischio documentato (log di dati personali per un consumer, `sicurezza.md` §7); nessun inline/`javascript:` residuo nel bundle | `docs/sicurezza.md` §4, §7, §8 |
| Frontend | Servizio nuovo (discovery dell'actuator) e guard; `navbar.html/.ts`; `admin.routes.ts`; `metrics.ts/.html` e `jvm-threads`; `metrics-modal-threads.html`; `swagger-ui/index.html` + file JS nuovo. File in parte **generati da JHipster**: la rigenerazione di B6 li toccherà, va segnalato nei commenti dei punti modificati | `src/main/webapp/app/` |
| Test | Nuovi: spec del servizio e del guard; `navbar.spec.ts` (voci visibili/nascoste); `metrics.spec.ts` (senza `threaddump`); `metrics-modal-threads.spec.ts` (pulsante); IT o test a fette backend (R8); `smoke-test.sh` (R9). Non ci sono e2e Cypress. Restano validi `configuration.spec`, `logs.spec`, `health.spec` | `src/test`, `src/main/webapp/app/**/*.spec.ts`, `src/main/docker/prod/smoke-test.sh` |
| Configurazione | `application-prod.yml` (lista di esposizione e commento) | |
| Documentazione | `sicurezza.md` §4, §7; `deploy.md` §1.2, §1.6; `sviluppo-autonomo.md` §2.1 e registro | |
| Starter AI/ML | Nessuno | — |

## Testi e chiavi i18n

Una chiave nuova, nel file della feature (`metrics.json`), accanto alle chiavi esistenti di
`metrics.jvm.threads`. Nessuna chiave per il 404 (si riusa `error.http.404`) né per il pulsante
*Show Stacktrace* (si riusano `metrics.jvm.threads.dump.show`/`hide`).

| Chiave | en | it | Dove |
|--------|----|----|------|
| `metrics.jvm.threads.unavailable` | Thread dump is not available in this environment. | Il dump dei thread non è disponibile in questo ambiente. | `jvm-threads.html` (o `metrics.html`), al posto delle barre e del pulsante *Expand* quando `threaddump` non è esposto |

Se l'utente sceglie in D3 un'alternativa senza messaggio, la chiave non serve e T7 si chiude senza
modifiche.

## Rischi e decisioni

- **Discovery dell'actuator** (`GET /management`): attiva di default
  (`management.endpoints.web.discovery.enabled`), elenca solo gli endpoint esposti. Va verificato nel
  test che `/management` (senza barra finale) ricada sotto la regola `/management/**` di ADMIN e che
  il proxy di sviluppo (`proxy.config.mjs`, `^/(api|management|v3/api-docs)`) lo inoltri.
- **401 su `/management` da non admin**: l'interceptor `auth-expired` potrebbe trattarlo come
  sessione scaduta. Per questo la chiamata parte solo per ADMIN (AC6).
- **File generati da JHipster**: le modifiche a navbar, rotte admin e pagina Metrics si scontreranno
  con la rigenerazione di B6. Le modifiche vanno tenute piccole e commentate con lo step (`B4d`).
- **`MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE` sostituisce la lista**: chi riespone `loggers` deve
  ripetere `health,info,prometheus,metrics,jhimetrics`, altrimenti health e prometheus spariscono (il
  compose usa `/management/health` come healthcheck). Va scritto in `deploy.md` §1.2.
- **Verifica nel browser**: nessun test automatico naviga la SPA con la CSP di produzione (niente
  Cypress, lo smoke test usa `curl`). AC11 resta una prova manuale (U1), come in B4.

## Azioni dell'utente

- **U1** — A fine implementazione, prova nel browser con il compose di produzione in locale (come in
  B4): login come admin, tutte le voci di *Amministrazione*, console senza violazioni CSP né avvisi
  rossi (AC11). Facoltativo: con `loggers` aggiunto alla variabile di esposizione, la voce Logs
  compare (AC5).

## Decisioni dell'utente (2026-12-13)

Tutte le raccomandazioni dell'analista: D1 nascondere in base agli endpoint esposti + riesporre solo `jhimetrics`; D2 `loggers` chiuso di default (attivabile dal deploy), `threaddump` chiuso, `env`/`configprops` mai; D3 messaggio `metrics.jvm.threads.unavailable` al posto del blocco Threads; D4 redirect al `/404`; D6 script di Swagger UI in un file esterno. `/management/info` pubblico: step a parte in backlog (B4f).

## Domande aperte (chiuse con le decisioni sopra)

- [ ] **D1** — Strategia: (a) lasciare, (b) nascondere per profilo, (b') nascondere in base agli
  endpoint esposti, (c) riesporre, (d) combinazione. *Raccomandata: (d) = (b') + `jhimetrics`.*
- [ ] **D2** — Endpoint esposti in prod di default. *Raccomandato: solo `jhimetrics` in più;
  `loggers` attivabile dal deploy con rischio documentato; `threaddump` no; `env`/`configprops` mai.*
  In particolare: `loggers` va aperto di default o resta opt-in?
- [ ] **D3** — Metrics senza `threaddump`: messaggio al posto del blocco *Threads* (raccomandato),
  riesporre `threaddump`, o blocco nascosto senza messaggio.
- [ ] **D4** — Rotta digitata a mano per una pagina non disponibile: 404 esistente (raccomandato) o
  pagina dedicata con messaggio.
- [ ] **D6** — Swagger UI: script esterno (raccomandato) o cartella esclusa dalla build di
  produzione.
- [ ] Osservazione su `/management/info` pubblico con informazioni git complete (*Fuori ambito*):
  aprire una voce in `sicurezza.md` §6 o uno step a parte?
