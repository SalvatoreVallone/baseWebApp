# Piattaforma base riutilizzabile — architettura e roadmap (pivot su JHipster)

> **Base riutilizzabile** da cui nascono le webapp consumer, ciascuna nel proprio repository e con
> la propria roadmap. Dopo valutazione build-vs-buy, la base **non si costruisce a mano**: si adotta
> **JHipster** come scaffold, e il codice custom si riduce ai pochi pezzi realmente differenzianti,
> estratti come **artefatti condivisi**. La base non contiene né traccia il dominio di alcun consumer.

---

## 1. Decisioni prese con l'utente

| Tema | Scelta |
|------|--------|
| Come costruire la base | **Pivot su JHipster** + starter condivisi (non a mano). JHipster 9.3+ supporta lo stack (Spring Boot 4.1, Java 25, Angular 22). |
| Codice custom condiviso | Solo i pezzi non generati: **starter AI/ML** (Maven), eventuale **Angular library** per widget custom. Estratti come artefatti versionati, SemVer: lo starter su **Maven Central** (B4b). |
| i18n | **Statico di JHipster** (file JSON gestiti dagli sviluppatori). **Abbandonato** il catalogo i18n editabile a runtime (ex Fase 0b). |
| Portata mobile | Solo **contratto API mobile-ready** (OpenAPI, `/api/v1`, JWT, CORS); niente client nativi nella base. JHipster fornisce OpenAPI/JWT nativamente. |
| Publishing artefatti | **Maven Central** (Maven) + **GHCR** (Docker), SemVer; GitHub Packages resta per un'eventuale libreria npm. Lo starter va su Central dal B4b (decisione D1 di `specs/B4b-publishing-starter/`, che sostituisce GitHub Packages per gli artefatti Maven): il consumer lo risolve senza `<repository>`, `settings.xml` né token, mentre GitHub Packages chiederebbe un token anche per un pacchetto pubblico. groupId `io.github.salvatorevallone.basewebapp` (namespace verificato col login GitHub), release solo da GitHub Actions su tag `starter-vX.Y.Z`, con firma GPG e approvazione dell'environment `maven-central`. Immagine dell'app su GHCR dal B4: pacchetto **pubblico** come default, **modificabile** (se privato: token `read:packages` sulla VM, origine da rivedere su Cloud Run; `deploy.md` §1). |
| Deploy costo-zero | Una sola immagine JVM multi-arch, solo variabili d'ambiente, per **due target** (B4, `deploy.md`): **server** = VM Oracle Always Free Ampere A1 con Docker Compose (Caddy + app + Postgres); **cloud** = Google Cloud Run + Neon. Entrambi **verificati solo in CI**: la verifica reale è lo step B4a, bloccato finché l'utente non decide sugli account (chiedono la carta). GraalVM native fuori ambito (eventuale B4c); ML **fuori dal percorso always-on**. |

---

## 2. Cosa dà JHipster (base "comprata") vs cosa resta custom

| Necessità | Fonte | Note |
|-----------|-------|------|
| Entità/DAO/REST/DTO/test da definizione | **JHipster (JDL)** | Sostituisce completamente `core-datagen` |
| Auth JWT, gestione utenti, ruoli, audit | **JHipster** | Cuore di JHipster (era la Fase 0c) |
| OpenAPI/Swagger, `/api`, error handling, paginazione | **JHipster** (springdoc) | Base mobile-ready; resta da fissare versioning `/api/v1` e CORS |
| Shell Angular: routing, admin, auth guard/interceptor, i18n statico | **JHipster** | Frontend generato |
| Migrazioni schema | **JHipster (Liquibase)** | Si adotta Liquibase invece di Flyway |
| Docker Compose, CI, config di produzione | **JHipster** | Generati |
| **Layer di integrazione AI/ML (provider pluggable)** | **Custom → starter** | *Il vero valore aggiunto.* Interfaccia + adapter REST + provider mock |
| Widget Angular custom (es. chat/inferenza AI) | **Custom → Angular lib** *(opzionale)* | Solo se emergono componenti condivisi tra app |

Tutto il resto delle vecchie fasi 0/0b/0c **non si scrive più a mano**.

---

## 3. Artefatti condivisi pubblicati dalla base

| Artefatto | Tipo | Contenuto |
|-----------|------|-----------|
| `ai-ml-integration-starter` | Spring Boot starter, Maven | **Realizzato in B3**: contratto provider AI/ML pluggable, adapter REST verso servizi di inferenza, provider mock, auto-configuration. Coordinate `io.github.salvatorevallone.basewebapp:ai-ml-integration-starter` (package Java `com.basewebapp.platform.ai`), sorgenti in `starters/ai-ml-integration-starter/` (pom indipendente), licenza Apache-2.0. Publishing su **Maven Central** da GitHub Actions (B4b), prima release `0.1.0`; procedura nel README dello starter, §*Build, release e publishing* |
| `platform-ui` *(opzionale/dopo)* | Pacchetto npm (GitHub Packages) | Componenti Angular condivisi (es. widget AI) che le app JHipster importano |
| immagini base *(se servono)* | Docker (GHCR) | Solo se emergono immagini comuni oltre a quelle generate da JHipster |

> Rispetto alla bozza precedente, `core-datagen`/`backend-core`/`platform-ui` come *fondamenta*
> spariscono: JHipster le fornisce. Resta la logica **applicativa** condivisa (AI/ML).

---

## 4. Roadmap — Traccia BASE (nuovo repo)

Legenda: ✅ fatta · 🔜 prossimo · ⬜ da fare. Ogni step = un branch + una PR
([`sviluppo-autonomo.md`](sviluppo-autonomo.md)).

| Step | Obiettivo | Stato | Deliverable |
|------|-----------|-------|-------------|
| **B0 — Bootstrap base con JHipster** | Scheletro generato | ✅ | Repo base creato; app JHipster generata (monolite, Angular, JWT, PostgreSQL, OpenAPI); scelte JDL/opzioni documentate; build/run verificati. PR #1 mergiata. |
| **B1 — Convenzioni & API mobile-ready** | Contratto stabile | ✅ | Versioning `/api/v1` (marker `@ApiV1`, additivo), CORS prod env-driven per client nativi, convenzioni error (RFC7807)/paginazione documentate, spec OpenAPI scaricabile per codegen; guida JDL. Vedi `docs/convenzioni-api.md` e `docs/guida-entita-jdl.md`. |
| **B2 — Security review & hardening** | Base sicura e verificabile | ✅ | Review sistematica (OWASP Top-10/ASVS) di base e API: injection, XSS, CSRF, auth/JWT, access control, security headers, secrets, dipendenze, rate-limit, audit, privacy dei dati sensibili. Hardening concreti (CSP prod, HSTS, actuator minimo, rate-limit login) + `docs/sicurezza.md` con postura e checklist; scansione dipendenze in CI. PR #3 mergiata. Vedi §4.1 |
| **B2b — Rate limit login** | Brute-force mitigato | ✅ | Rate limit dei tentativi di autenticazione falliti per client (in-memory, nessuna nuova dipendenza): `429` + `Retry-After` + problem+json, reset su login riuscito, metrica Micrometer, messaggio dedicato nella UI; configurabile via `application.security.login-rate-limit.*`. Chiude la raccomandazione aperta di B2. PR #4 mergiata. Vedi `sicurezza.md` §4.1 |
| **B2c — CI dei test & aggiornamento dipendenze** | Verifica automatica e dipendenze sane | ✅ | Workflow `ci.yml`: test backend unitari **e di integrazione** (Testcontainers sul runner), prettier/lint/test/build frontend. Prima nessuna automazione eseguiva i test. Chiuse le advisory High/Critical: Angular 22.2.x (`@angular/router`, `zod`), `concurrently` 10.0.6 → `npm audit` di produzione pulito. PR #5, completata da #6 (tre rossi reali emersi al primo run). Vedi `sicurezza.md` §5.1 |
| **B3 — Starter AI/ML** | Il pezzo custom | ✅ | `ai-ml-integration-starter` in `starters/ai-ml-integration-starter/` (progetto Maven indipendente): contratto `InferenceProvider` + `InferenceProviderRegistry`, adapter REST (`RestInferenceProvider`), provider mock, auto-configuration e proprietà `platform.ai.*`. SemVer; publishing su `.m2` locale, sostituito in B4b dalla pubblicazione su Maven Central. Coperto dalla CI: job `Starter AI/ML` in `ci.yml`, più CodeQL e dependency-check in `security.yml`. PR #7 mergiata. Vedi `starters/ai-ml-integration-starter/README.md` |
| **B3b — Triage alert CodeQL** | Alert di sicurezza chiusi con criterio | ✅ | Primi 17 alert prodotti da CodeQL dopo il fix di B2c1: corrette le due cose reali (activation/reset key nei log, range regex permissivi), le altre 15 documentate come mitigate o corrette by design con le motivazioni per il dismiss. PR #8 mergiata. Vedi `sicurezza.md` §5.2 |
| **B3c — Setup SDD** | Lavoro per spec, diviso fra agenti | ✅ | `.claude/` con 4 agenti (analista, coder, revisore, etichette) e 5 skill (lettura dei docs per sezioni, stile Java/Angular, verifica, formato delle spec, controllo i18n); `specs/` con template. Pensato per il framework e per le webapp consumer, che copiano la cartella. PR #9 mergiata. Vedi `.claude/README.md` |
| **B3d — Framework neutrale** | Base agnostica rispetto al dominio | ✅ | Base slegata da skin-lesion: niente traccia `S*` né riferimenti al suo dominio; esempi e test neutri (`Customer`/`Invoice`, `image-classification`); `sicurezza.md` §7 su dati sensibili in generale. PR #10 mergiata. Vedi §5 |
| **B3d1 — Prossimi passi** | Ripresa in una nuova sessione | 🔜 in review | Backlog ordinato, decisioni aperte e procedura di ripresa in `sviluppo-autonomo.md` §2 |
| **B3e — Etichette i18n** | Traduzioni complete | ⬜ | 3 chiavi mancanti in `it`, 17 testi non tradotti, tono del messaggio di rate limit; primo ciclo completo degli agenti (analista → etichette → revisore) |
| **B3f — Action CI aggiornate** | CI senza avvisi di deprecazione | ⬜ | `checkout`, `setup-java`, `setup-node`, `upload-artifact` alle major correnti; fix piccolo del coder |
| **B4 — Blueprint deploy costo-zero** | Produzione a costo zero, preparata e verificata in CI | 🔜 in review | Una sola immagine (Jib, multi-arch amd64+arm64) pubblicata su GHCR dopo `ci` verde su `main`; due target documentati in `docs/deploy.md`: **server** (VM Oracle Always Free Ampere A1, compose con Caddy + app + Postgres) e **cloud** (Cloud Run + Neon). `forward-headers-strategy: native` in prod per HSTS e rate limit dietro proxy, segreti solo da variabili d'ambiente, smoke test riusabile, job `image` sulle PR con gli scenari server e cloud. CSP di produzione corretta per il CSS di Angular dopo la prova dell'utente nel browser in locale. **Entrambi i target verificati solo in CI**: niente deploy su istanza reale (decisione dell'utente, niente account per ora), che passa a B4a. Vedi `sicurezza.md` §4, §4.1 e §6 |
| **B4a — Verifica reale dei deploy** | I due target provati su istanza pubblica | 🔒 account | Deploy reale del target server e del target cloud, smoke test da due reti, prova nel browser, certificato reale di Let's Encrypt, IPv6, proxy fidati di Cloud Run; poi `deploy.md` e `sicurezza.md` aggiornati con l'esito. Bloccato dalla decisione dell'utente sugli account (Oracle Cloud e Google Cloud chiedono una carta di credito) |
| **B4b — Publishing dello starter** | Starter usabile fuori da questa macchina | ✅ `0.1.0` (2026-12-08) e `0.1.1` (2026-12-29) su Maven Central | Pubblicazione su **Maven Central** da GitHub Actions e release `0.1.0` (spec `specs/B4b-publishing-starter/`): groupId `io.github.salvatorevallone.basewebapp`, licenza Apache-2.0 (`LICENSE` in radice), metadati del pom propri e non ereditati da Spring Boot, jar di sorgenti e javadoc, firma GPG. Workflow `starter-release.yml` sul tag `starter-vX.Y.Z` con controlli, approvazione dell'environment `maven-central` e verifica di un consumer con `.m2` vuoto; prova a secco a ogni PR (job `Starter AI/ML (prova della release)` in `ci.yml`). La release reale richiede le azioni dell'utente (account Central, chiave GPG, environment, ruleset, tag): si chiude dopo, con il ritorno a `0.1.1-SNAPSHOT` |
| **B6 — Aggiornamento a JHipster 9.5** | Generatore e Spring Boot aggiornati | ✅ | JHipster 9.5.0 applicato come delta 9.4 → 9.5 a 3 vie, Spring Boot 4.2.1 in app e starter (spec `specs/B6-jhipster-9.5/`). PR #40 mergiata. |
| **B7 — Autorizzazioni dei CRUD generati** | Default sicuro per le entità generate | ✅ PR #42 | Spec `specs/B7-autorizzazioni-crud/`, nata dal consumer ristoWebApp ma generica. I CRUD generati da JHipster (`/api/<entità>`) e ogni altro `/api/**` non di framework richiedono `ROLE_ADMIN` per tutti i metodi; `/api/v1/**` resta autenticato, `GET /api/users` diventa admin. Il consumer apre quello che serve con bean `ApiAuthorizationCustomizer`, valutati dopo le regole di framework, senza toccare il generato né `SecurityConfiguration`. `AbstractApiAuthorizationMatrixIT` verifica anonimo/utente/admin su ogni endpoint registrato e il consumer dichiara solo le eccezioni. Nel frontend, rotte e menu delle entità generate riservati agli admin. Ogni entità del JDL porta `@EntityAuthority(ROLE_ADMIN)`, così i test generati girano come admin (`JdlEntityAuthorityTest`). Dopo B6 (mergiata prima, #40) e prima di B5 (deciso dall'utente il 2026-12-19). Vedi `convenzioni-api.md` §7 e `sicurezza.md` §2 |
| **B5 — Archetype/create-app** | Avvio nuovo progetto | ✅ PR #43 | Spec `specs/B5-create-app/`. `tools/create-app/create-app.mjs` crea un consumer da un ref della base (rinomina con le forme del nome di JHipster, esclusioni delle parti della sola base, segreto JWT nuovo, manifest `.basewebapp.json`, `entities.jdl` con l'obbligo di `@EntityAuthority(ROLE_ADMIN)`); `update-from-base.mjs` lo aggiorna con un merge a 3 vie. La base dichiara lo starter AI/ML `0.1.0` (mock spento in `prod`); i job dello starter sono in `starter-ci.yml`. Angular lib non necessaria (nessun componente condiviso). Guida: [`create-app.md`](https://github.com/SalvatoreVallone/baseWebApp/blob/main/docs/create-app.md) |
| **B13 — Login con Google (poi Apple)** | Accesso senza una password in più | 🔜 B13a da mergiare | Spec `specs/B13-login-google/`. Flusso dal server senza script di Google né modifiche alla CSP, spento senza credenziali; utente trovato solo dall'identificatore di Google; collegamento da *Impostazioni*; amministratori solo con la password. Ogni app sceglie se Google può creare utenti (`EXTERNAL_LOGIN_SIGN_UP`). **B13b** aggiunge Apple, con spec propria. Vedi `sicurezza.md` §4.5 e `deploy.md` §1.9 |

> Molto più corta della bozza precedente: gli ex B1/B2/B4/B5 (generatore, backend-core, identità,
> shell) sono assorbiti da JHipster in **B0**.

### 4.1 B2 — Security review & hardening (dettaglio)

Step dedicato alla sicurezza, **più** un gate ricorrente nella Definition of Done
([`sviluppo-autonomo.md`](sviluppo-autonomo.md) §4) applicato a ogni step successivo. Motivato dalla
possibilità che i consumer trattino **dati sensibili**.

**Ambito della review (OWASP Top-10 / ASVS come riferimento):**

- Injection (SQL/NoSQL/command), XSS, CSRF, SSRF.
- Autenticazione e sessione: JWT, scadenze, rotazione, brute-force su login.
- Broken access control: matcher e `@PreAuthorize`, isolamento per utente.
- Security headers: CSP, HSTS, `X-Content-Type-Options`, referrer/permissions policy.
- Gestione segreti e configurazione (niente segreti in repo; `application-secret`).
- Vulnerabilità delle dipendenze: OWASP Dependency-Check (Maven) + `npm audit`, in CI.
- Rate limiting / abuse, audit logging degli accessi, logging senza dati sensibili.
- Privacy dei dati sensibili: minimizzazione, cifratura at-rest dove previsto, data retention.

**Baseline già verificata (2026-10-04, su B0+B1):**

- **SQL injection:** nessun rischio nella base — solo Spring Data JPA parametrizzato, nessuna query
  nativa/concatenata.
- **CSRF:** corretto by-design — sessione stateless, JWT in `localStorage` inviato come header
  `Authorization: Bearer` (non cookie); `csrf.disable()` appropriato. *Caveat:* riattivare il CSRF se
  si passa ad auth via cookie.
- **XSS:** baseline buona (API JSON, auto-escaping Angular, CSP presente). Da irrigidire in prod:
  CSP con `script-src 'unsafe-inline' 'unsafe-eval'` e assenza di HSTS.

**Hardening previsti:** CSP prod più stretta, HSTS, esposizione actuator minima, eventuale
rate-limit su `/api/authenticate`, documento `docs/sicurezza.md` con postura e checklist.

**Esito:** tutti applicati in B2 tranne il rate-limit del login, portato nello step dedicato **B2b**
(era l'unica raccomandazione aperta della review). Vedi `sicurezza.md` §4.1.

## 5. Consumer della base

La base è **agnostica rispetto al dominio**: non contiene entità, roadmap o documenti di alcun
consumer. Ogni webapp che la usa vive nel **proprio repository**, con la propria roadmap, i propri
documenti di dominio e i propri step; della base eredita lo scaffold JHipster, lo starter AI/ML, le
convenzioni (`convenzioni-api.md`, `sicurezza.md`) e il setup degli agenti (`.claude/README.md`).

Se lo sviluppo di un consumer richiede di cambiare la base, quella parte diventa uno step `B*` di
questo repo, generico e riusabile; il resto resta nel consumer.

Un consumer nasce con `tools/create-app/create-app.mjs` e riceve le modifiche della base con
`update-from-base.mjs` (B5): il manifest `.basewebapp.json` del consumer registra il commit della base
da cui deriva, e ogni aggiornamento è un merge a 3 vie fra il consumer e due consumer "vuoti" generati
dai due commit della base, senza la storia né le parti della sola base (`starters/`, `specs/`, la
roadmap). Un consumer copiato a mano prima di B5 (ristoWebApp) si aggancia scrivendo il manifest a
mano. Procedura completa: [`create-app.md`](https://github.com/SalvatoreVallone/baseWebApp/blob/main/docs/create-app.md).

> **Ordine:** B3e → B3f → B4 → B4b → B6 → B7 → B5 (B7 dopo B6, mergiata prima con la PR #40, e prima di B5, deciso dall'utente il 2026-12-19); B5 subito prima di avviare il primo consumer, quando
> l'utente dà il via. B4a (verifica reale dei deploy) si inserisce quando l'utente decide sugli
> account del cloud: fino ad allora i due target restano verificati solo in CI. Dettaglio e motivi: `sviluppo-autonomo.md` §2.1.
>
> **Decisioni prese per B3** (2026-10-20, attuate in B3): lo starter vive in una **sottocartella di
> questo repo** (`starters/ai-ml-integration-starter/`, pom indipendente, nessun impatto sul pom
> generato da JHipster); publishing per ora **solo su `.m2` locale** (`mvn install`), con la
> configurazione GitHub Packages scritta e documentata ma non eseguita — su questa macchina non c'è
> un token GitHub, quindi un deploy reale non sarebbe verificabile. *Superata da B4b*: lo starter si
> pubblica su Maven Central da GitHub Actions (§1, riga *Publishing artefatti*).

---

## 6. Valutazione dello stack (sintesi)

| Componente | Verdetto |
|------------|----------|
| PostgreSQL | ✅ Tieni — free managed (Neon/Supabase), ottimo su tutti gli assi |
| Spring Boot 4.1 / Java 25 | ✅ Tieni — ora sicuro (tooling allineato); per costo-zero valutare GraalVM native (~105MB vs ~420MB RAM, avvio <100ms) |
| Angular | ✅ Tieni — generato da JHipster |
| FastAPI | ✅ Tieni — giusto per il serving ML |
| PyTorch (modello) | ⚠️ Isola — pesante per i free-tier; tienilo fuori dal percorso always-on (scale-to-zero, ONNX/quantizzato) |
| Docker Compose | ✅ Tieni — dev + singola VM in prod |
| `core-datagen` custom | ❌ Sostituito da JHipster |
| Flyway | 🔁 → Liquibase (default JHipster) |

**Rischio costo-zero dominante:** non il framework, ma ospitare JVM + Postgres + inferenza PyTorch
gratis insieme. Mitigazione: backend GraalVM-native, Postgres gestito free, ML isolato.

---

## 7. Impatti sul workflow di sviluppo autonomo

- Workflow "uno step, un branch, una PR" ([`sviluppo-autonomo.md`](sviluppo-autonomo.md)): step `B*`
  su questo repo; ogni consumer gestisce i propri step nel proprio repository con lo stesso workflow.
