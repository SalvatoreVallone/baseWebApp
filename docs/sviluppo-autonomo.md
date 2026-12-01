# Sviluppo autonomo — regole operative e stato della roadmap

> Documento di **governo dello sviluppo assistito**. Definisce come Claude porta avanti la
> roadmap **uno step alla volta**, ogni step su un branch dedicato, chiudendo con una Pull request
> che l'utente **revisiona e mergia manualmente** su `main`.
>
> **Modello a due repository (deciso):** la base è una **piattaforma generata con JHipster** (repo
> separato) più i pochi artefatti custom condivisi (starter AI/ML); `skin-lesion-webapp` ne diventa
> **consumer** (ri-scaffoldato come app JHipster). La roadmap revisionata, divisa in traccia **BASE**
> (`B*`) e traccia **skin-lesion** (`S*`), con la valutazione build-vs-buy e dello stack, è in
> [`piattaforma-base.md`](piattaforma-base.md). La roadmap di dominio originale
> ([`analisi-tecnica.md`](analisi-tecnica.md) §14) resta come **visione**.
>
> Ogni repository ha la **sua** copia di questo documento come fonte di verità sullo stato: la
> tabella §2 qui sotto tiene lo stato **combinato** finché il repo base non esiste; dopo, ciascun
> repo aggiorna la propria. Le regole tecniche di dettaglio restano in `analisi-tecnica.md`; qui c'è
> solo il *processo*.

---

## 1. Principi

1. **Uno step alla volta.** Si lavora su un solo step fino al merge. Non si apre il branch dello
   step successivo finché la PR corrente non è mergiata (o esplicitamente accantonata dall'utente).
2. **Un branch per step.** Ogni step vive su un branch dedicato che parte da `main` aggiornato.
   `main` non viene mai committato direttamente.
3. **Merge manuale dell'utente.** Claude **non** mergia mai su `main` e **non** abilita mai
   l'auto-merge. Alla fine di uno step apre/prepara la PR; l'utente controlla e mergia.
4. **Uno step = uno step della roadmap.** L'unità di lavoro è uno step della roadmap revisionata
   (`piattaforma-base.md`): traccia BASE (`B0`, `B1`, …) sul repo base, traccia skin-lesion (`S0`,
   `S1`, …) su questo repo. Step ampi possono essere spezzati in più commit sullo stesso branch, ma
   restano **una sola PR** (decisione presa: "una PR per step/fase").
5. **Ogni step è rilasciabile e verificato.** Niente PR con codice non compilato o non provato: vedi
   la Definition of Done (§4).
6. **Vincoli tecnici del progetto sempre validi** (§7): append-only su Flyway, override solo via
   `/* KEEP */`, posizionamento non-diagnostico, isolamento pazienti prima dell'AI sui dati.

---

## 2. Stato della roadmap

Legenda stato: ✅ completata · 🔜 prossimo step · ⬜ da fare · 🔒 bloccata da dipendenza

Stato di dettaglio e deliverable per ogni step: [`piattaforma-base.md`](piattaforma-base.md) §4–5.
Qui la vista combinata di avanzamento.

**Traccia BASE** — repo piattaforma base (da creare, scaffold **JHipster**):

| Step | Obiettivo | Stato | Branch | PR |
|------|-----------|-------|--------|----|
| B0 — Bootstrap base con JHipster | app JHipster generata (JWT/Angular/PostgreSQL/OpenAPI) | ✅ | `B0-bootstrap-jhipster` | #1 (mergiata) |
| B1 — Convenzioni & API mobile-ready | `/api/v1`, CORS, OpenAPI scaricabile, guida JDL | ✅ | `B1-convenzioni-api-mobile-ready` | #2 (mergiata) |
| B2 — Security review & hardening | review sistematica (OWASP) + hardening base/API; `docs/sicurezza.md` | ✅ | `B2-security-hardening` | #3 (mergiata) |
| B2b — Rate limit login | rate limit dei tentativi di autenticazione (429 + `Retry-After`) | ✅ | `B2b-rate-limit-login` | #4 (mergiata) |
| B2c — CI dei test & dipendenze | workflow che esegue davvero i test; advisory High/Critical chiuse | ✅ | `B2c-ci-test-e-sicurezza` | #5 (mergiata) |
| B2c1 — CI verde | fix dei tre rossi emersi al primo run della CI | ✅ | `B2c1-ci-verde` | #6 (mergiata) |
| B3 — Starter AI/ML | contratto provider pluggable + adapter REST + mock (Maven, `.m2` locale) | ✅ | `B3-starter-ai-ml` | #7 (mergiata) |
| B3b — Triage alert CodeQL | fix dei due alert reali + motivazioni per i dismiss | ✅ | `B3b-triage-codeql` | #8 (mergiata) |
| B3c — Setup SDD | agenti e skill in `.claude/` per lavorare per spec e in parallelo | 🔜 in review | `B3c-setup-sdd` | — |
| B4 — Blueprint deploy costo-zero | GraalVM native (opz.), free-tier, ML isolato | ⬜ | — | — |
| B5 — Archetype/create-app | ricetta nuovo consumer (JDL + starter) | ⬜ | — | — |

**Traccia skin-lesion** — questo repo (→ app JHipster):

| Step | Obiettivo | Stato | Branch | PR |
|------|-----------|-------|--------|----|
| Fase 0 — Fondamenta DB | core-datagen + pipeline | ✅ → legacy (sostituito da JHipster) | — | — |
| Fase 0b — Catalogo i18n | label/app_message, seeder | ✅ → legacy (i18n statico JHipster) | — | — |
| S0 — Ri-scaffold come app JHipster | rigenera + importa starter AI/ML, dominio in JDL | 🔒 B0–B3 | — | — |
| S1 — ml-service provider | modello CV dietro lo starter AI/ML | 🔒 B3 | — | — |
| S2 — Diario clinico (ex Fase 1) | entità dominio (JDL), timeline, grafici, referti | ⬜ | — | — |
| S3 — AI multimodale (ex Fase 2) | orchestratore sui dati paziente | 🔒 isolamento utenti | — | — |
| S4 — PWA / client mobile (ex Fase 3) | PWA + client sull'API mobile-ready | 🔒 B1 | — | — |
| S5 — Interoperabilità (ex Fase 4) | export FHIR, LOINC/ATC | ⬜ | — | — |

> **Regole di dipendenza:** S0 richiede B0–B3 (base, sicurezza di base e starter AI/ML consumabile); l'AI sui dati (S3)
> non parte prima che l'isolamento utenti sia configurato/solido.
> **Prossimo passo concreto:** merge di **B3**; poi **B4** (deploy costo-zero) o **B5** (archetype)
> sulla base, oppure si passa alla traccia skin-lesion con **S0**, che ora ha lo starter AI/ML
> consumabile dal `.m2` locale.

---

## 3. Convenzioni

### 3.1 Branch

- Nome: `fase-<id>-<slug-descrittivo>` in kebab-case. Es.: `fase-0c-persona-sicurezza`.
- Parte sempre da `main` aggiornato (`git fetch origin && git switch -c <branch> origin/main`).

### 3.2 Commit

- Messaggi in italiano, imperativi e specifici, coerenti con lo storico del repo.
- Commit piccoli e coerenti (uno per unità logica), non un unico commit-monstre a fine step.

### 3.3 Pull request

- **Creazione (meccanismo scelto):** su questa macchina **non** ci sono `gh` né un token GitHub,
  quindi Claude **non crea la PR via API**. Alla fine dello step:
  1. fa il push del branch (`git push -u origin <branch>`);
  2. fornisce all'utente l'**URL compare precompilato** del repo in cui si sta lavorando:
     `https://github.com/<owner>/<repo>/compare/main...<branch>?expand=1`
     (per questo repo: `.../salvatorevallone07/skin-lesion-webapp/compare/...`; per il repo base,
     l'URL corrispondente una volta noto owner/nome)
  3. fornisce **titolo e descrizione PR** già pronti da incollare (vedi template §5).
  L'utente apre la PR con un click, la revisiona e la mergia.

- Se in futuro l'utente installa `gh` o fornisce un token, si passa alla creazione automatica della
  PR (aggiornare questa sezione in tal caso).

---

## 4. Definition of Done di uno step

Uno step è "done" e pronto per la PR solo quando **tutte** queste condizioni valgono:

- [ ] Il deliverable della fase (colonna "Obiettivo" in §2) è realizzato.
- [ ] Il backend **compila** (`mvn -f backend/pom.xml -q -DskipTests package` o build Docker) senza
      errori. In questo repo il comando di verifica è **`./mvnw -Dskip.installnodenpm -Dskip.npm
      verify`**, non `test`: `modernizer`, l'enforcer e il repackage girano solo in `verify`, ed è
      lì che la CI fallisce (lezione di B2c1: `Optional.get()` bocciato da modernizer era passato
      inosservato perché in locale era stato eseguito solo `test`).
- [ ] Il frontend **builda** (`npm run build` in `frontend/`) senza errori, se toccato.
- [ ] I test rilevanti passano *oppure* è documentato esplicitamente perché non sono eseguibili in
      locale (com'è già il caso di Testcontainers su questa macchina — vedi log Fase 0/0b).
      Dallo step B2c i test (unitari **e** di integrazione) girano in CI su ogni PR
      (`.github/workflows/ci.yml`): quello che non è verificabile in locale deve almeno essere
      verde lì prima del merge.
- [ ] La verifica end-to-end sensata per lo step è stata fatta (pipeline Docker, chiamate API, ecc.)
      **oppure** i limiti di verifica sono dichiarati onestamente nella descrizione PR.
- [ ] Nessuna regressione evidente sulle funzionalità esistenti.
- [ ] La migrazione Flyway/Liquibase (se presente) è **append-only** e non riscrive migrazioni già applicate.
- [ ] **Gate di sicurezza** (dettaglio e postura: `docs/sicurezza.md` dallo step B2):
      - nessuna query nativa/concatenata non parametrizzata introdotta (solo Spring Data / binding);
      - ogni nuovo endpoint ha un access control esplicito (matcher o `@PreAuthorize`); default = autenticato;
      - nessun `innerHTML` / `bypassSecurityTrust` alimentato da input utente; output API in JSON;
      - nessun segreto committato (chiavi, password, token) — usare env/`application-secret`;
      - `./npmw audit` e la scansione dipendenze backend senza vulnerabilità **High/Critical** nuove;
      - se si introduce auth via cookie, il **CSRF va riattivato** (ora disabilitato perché JWT in header).
- [ ] Documentazione aggiornata: questo file (§2 stato + §6 registro) e, se serve, `README.md` e/o un
      log di implementazione della fase in `docs/`.

Se una casella non può essere spuntata, va **detto** nella PR: mai spacciare per fatto ciò che non è.

---

## 5. Procedura operativa (checklist per ogni step)

Claude segue questi passi a ogni step:

1. **Allineo `main`:** `git fetch origin && git switch main && git pull`.
2. **Creo il branch:** `git switch -c fase-<id>-<slug> origin/main`.
3. **Aggiorno lo stato:** in §2 porto la fase corrente a 🔜/in corso e annoto il branch.
4. **Implemento** in commit piccoli e coerenti (§3.2), rispettando i vincoli §7.
5. **Verifico** secondo la Definition of Done (§4).
6. **Aggiorno la documentazione:** §2 (stato → in review), §6 (registro), eventuale log di fase.
7. **Push:** `git push -u origin fase-<id>-<slug>`.
8. **Preparo la PR:** fornisco URL compare + titolo + descrizione (template sotto).
9. **Mi fermo e attendo** la revisione/merge dell'utente. Non apro il branch successivo prima.
10. **Dopo il merge** (l'utente conferma): in §2 porto la fase a ✅ e segno la PR; il prossimo step
    diventa 🔜.

### Template descrizione PR

```markdown
## Fase <id> — <titolo>

### Cosa fa
<sintesi dei deliverable realizzati, riferiti a analisi-tecnica.md §n>

### Modifiche principali
- <file/area> — <cosa>
- ...

### Come verificare
<comandi / passi per provarla>

### Verifica già eseguita
<cosa è stato provato e con quale esito>

### Limiti noti
<cosa NON è coperto / non verificabile in locale, onestamente>
```

---

## 6. Registro degli step

Cronologia degli step gestiti con questo workflow (il più recente in alto). Ogni voce: data, fase,
branch, esito.

| Data | Fase | Branch | Stato | Note |
|------|------|--------|-------|------|
| 2026-12-01 | B3c | `B3c-setup-sdd` | in review | Setup per lo sviluppo guidato da spec in `.claude/`: 4 agenti (`analista`, `coder`, `revisore`, `etichette` — quest'ultimo su Sonnet) e 5 skill (`leggi-docs`, `stile-codice`, `verifica`, `spec-sdd`, `etichette-i18n`), più `specs/` con template. `docs/` resta l'unica fonte: la `.claude` la indicizza (`indice.md`) e la legge per sezioni (`sezione.sh`: la §4.1 di `sicurezza.md` sono 48 righe su 256). Controllo i18n deterministico (`controlla-i18n.mjs`), provato su un progetto sintetico (verde quando è tutto tradotto, trova le chiavi mancanti con exit 1). Primo run della CI rosso: `eslint .` (il `pretest` del job frontend) applica Prettier anche allo script in `.claude/`, che `prettier:check` non copre; formattato dall'agente `coder` (primo uso reale) e skill `verifica` corretta per indicare `npm run lint`. Aggiunta al `coder` una **modalità fix piccolo** senza spec, con criteri d'ingresso e uscita verso l'`analista` se il fix richiede una scelta. Validati: frontmatter YAML di skill e agenti (trovato e corretto un `: ` non quotato che avrebbe impedito il caricamento di una skill), 45 riferimenti a sezioni dell'indice, percorsi e classi citati. **Trovato al primo uso**, non corretto in questo step: in `it/user-management.json` mancano 3 chiavi (fra cui `userManagement.home.notFound`, usata nella lista utenti), 17 testi italiani sono rimasti in inglese, e il messaggio di rate limit di B2b usa l'imperativo invece della forma impersonale. |
| 2026-11-24 | B3b | `B3b-triage-codeql` | ✅ mergiata (PR #8) | Triage CodeQL mergiato su `main`. |
| 2026-11-24 | B3b | `B3b-triage-codeql` | in review | Triage dei **17 alert** CodeQL su `main` (i primi prodotti davvero, dopo il fix di B2c1). Corretti i due reali: `UserService` stampava **activation e reset key** nei log (`LOG.debug`), e la regex del misuratore di forza password usava range ASCII permissivi (sostituiti con l'insieme enumerato, identico — verificato su tutto l'ASCII stampabile). Gli altri 15 sono 12 Log Injection **mitigati** da `CRLFLogConverter` + `%crlf(%m)` in `logback-spring.xml`, 1 CSRF disabilitato **corretto by design** (JWT stateless in header) e 2 `password:` vuote in file di esempio/monitoraggio locale: documentati in `sicurezza.md` §5.2 con le motivazioni pronte per il dismiss (che richiede l'interfaccia: l'API di code scanning vuole autenticazione). Nuova raccomandazione aperta: PII (email/login) nei log a livello DEBUG. |
| 2026-11-03 | B3 | `B3-starter-ai-ml` | ✅ mergiata (PR #7) | Starter AI/ML mergiato su `main` (commit `de19fe2`), con la copertura CI dello starter. |
| 2026-11-03 | B3 | `B3-starter-ai-ml` | in review | Starter AI/ML `com.basewebapp.platform:ai-ml-integration-starter:0.1.0-SNAPSHOT` in `starters/ai-ml-integration-starter/` (progetto Maven indipendente, non modulo del pom JHipster): contratto `InferenceProvider`/`InferenceRequest`/`InferenceResponse`, `InferenceProviderRegistry` (selezione per nome o per task, provider di default), `RestInferenceProvider` (adapter HTTP con contratto `predictions[]`, api-key opzionale, errori → `InferenceException`), `MockInferenceProvider`, auto-configuration + `platform.ai.*`. 26 test unitari verdi (incluso `MockRestServiceServer`) + smoke test di un'app consumatrice esterna che risolve lo starter dal `.m2` locale. Publishing GitHub Packages predisposto ma non attivo. Dopo il merge di B2c/B2c1 il branch ha integrato `main` e aggiunto la copertura CI dello starter: job `Starter AI/ML` (`verify`) in `ci.yml`, build dello starter nel job CodeQL e dependency-check dedicato in `security.yml` (progetto Maven indipendente, va invocato col suo pom). Verificati in locale i comandi esatti dei nuovi step: 26 test dello starter, 66 unitari e 9 IT dell'app. |
| 2026-11-03 | B2c1 | `B2c1-ci-verde` | ✅ mergiata (PR #6) | Primo run della CI introdotta da B2c: frontend verde, backend **rosso** su `modernizer` (gira in `verify`, non in `test`) che bocciava `Optional.get()` in `LoginRateLimitFilter` (codice di B2b, mai passato per `verify`). Sostituito con `orElse(null)` + controllo esplicito; `modernizer` pulito e `verify` locale ora arriva agli IT, che cadono solo per assenza di Docker. Aggiornata la DoD col comando di verifica corretto. Corretto anche `CodeQL (javascript-typescript)`, rosso in *tutti* i run di `security` da B2: l'input era `language` invece di `languages`, quindi ignorato, e il job autorilevava Java/Kotlin fallendo senza build (exit 32); aggiunto `build-mode` per linguaggio e `codeql-action` a v4. Causa individuata dalle annotation via API pubblica, senza accesso ai log. **Terzo rosso:** `TokenAuthenticationIT` e `TokenAuthenticationSecurityMetersIT` usano un contesto Spring *a fette* (`@AuthenticationIntegrationTest`, lista esplicita di classi senza component scan) e il rate limit di B2b aveva aggiunto a `SecurityConfiguration` una dipendenza obbligatoria da `LoginRateLimiter`: 9 errori di caricamento contesto. Aggiunti `ApplicationProperties` e `LoginRateLimiter` alla lista; i due IT girano **anche in locale** (non usano Testcontainers) e sono verdi. |
| 2026-11-03 | B2c | `B2c-ci-test-e-sicurezza` | ✅ mergiata (PR #5) | **CI dei test** (`ci.yml`): backend `verify` (unitari + IT con Testcontainers sul runner) con nohttp e javadoc, frontend prettier/eslint/test/build di produzione; prima nessun workflow eseguiva i test. `security.yml`: Node allineato a 24 (era 22, sotto `engines`) e nuovo job `npm audit` completo informativo sulle dipendenze di sviluppo. **Sicurezza:** Angular runtime 22.1.6→22.2.4 (chiude le 2 advisory High su `@angular/router`), tooling 22.1.8→22.2.5 (porta `zod` 4.4.3→4.6.6, advisory High), `concurrently` 10.0.5→10.0.6 (Critical via `shell-quote`) → `npm audit` di produzione a 0. Lockfile rigenerato (npm rifiutava l'aggiornamento incrementale): 194 versioni transitive cambiate. Verificato in locale: prettier, eslint, 298 test frontend, build di produzione, test backend. |
| 2026-10-20 | B2b | `B2b-rate-limit-login` | ✅ mergiata (PR #4) | Rate limit del login mergiato su `main` (commit `f6a8aa3`). |
| 2026-10-20 | B2b | `B2b-rate-limit-login` | in review | Rate limit dei tentativi di autenticazione falliti per client: `LoginRateLimiter` (finestra fissa in-memory, nessuna nuova dipendenza) + `LoginRateLimitFilter` nella security chain → `429` con `Retry-After` e problem+json; reset su login riuscito; metrica `security.authentication.rate-limited`; configurabile via `application.security.login-rate-limit.*` (env in prod); messaggio dedicato nella UI di login (it/en). Verificato con 18 test (17 unitari eseguiti + 1 IT per la CI) e smoke test su istanza reale (H2). Chiude la raccomandazione aperta di B2 (`sicurezza.md` §6). |
| 2026-10-20 | B2 | `B2-security-hardening` | ✅ mergiata (PR #3) | Security review & hardening mergiati su `main` (commit `54d413d`). |
| 2026-10-04 | B2 | `B2-security-hardening` | in review | Hardening: HSTS esplicito, CSP prod più stretta (no `unsafe-eval`/googleapis; +object-src/base-uri/form-action/frame-ancestors), esposizione actuator minima in prod, `/management/prometheus` non più pubblico. Scansione dipendenze: profilo Maven `security` (OWASP dependency-check) + `npm audit` + workflow CI (+CodeQL). Documento `docs/sicurezza.md` (review OWASP, injection/XSS/CSRF, checklist, dati sanitari). |
| 2026-10-04 | B1 | `B1-convenzioni-api-mobile-ready` | ✅ mergiata (PR #2) | Convenzioni API & mobile-ready mergiate su `main` (commit `9f3fc17`). |
| 2026-10-04 | — | — | roadmap | Inserito **B2 — Security review & hardening** come prossimo step (prima dello Starter AI/ML); ex B2/B3/B4 → B3/B4/B5. Aggiunto un **gate di sicurezza ricorrente** alla Definition of Done (§4). Origine: verifica su richiesta della base generata (SQLi: nessun rischio; CSRF: ok by design con JWT in header; XSS: baseline buona, CSP prod da irrigidire). |
| 2026-10-04 | B1 | `B1-convenzioni-api-mobile-ready` | in review | Convenzioni API & mobile-ready: versioning `/api/v1` per l'API di dominio (marker `@ApiV1` + `ApiVersioningConfiguration`, additivo), endpoint di esempio `/api/v1/version` + slice test, CORS prod env-driven, blocco OpenAPI scaricabile, `docs/convenzioni-api.md` e `docs/guida-entita-jdl.md`. |
| 2026-10-04 | B0 | `B0-bootstrap-jhipster` | ✅ mergiata (PR #1) | Scaffold JHipster della base mergiato su `main` (commit `b5ac744`). |
| 2026-09-30 | — | — | revisione 2 | Pivot su **JHipster** per la base (build-vs-buy: JHipster 9.3 supporta Spring Boot 4.1/Java 25/Angular 22). Custom ridotto allo starter AI/ML; i18n statico (abbandonato catalogo runtime). Roadmap BASE accorciata a B0–B4. Vedi `piattaforma-base.md`. |
| 2026-09-30 | — | — | revisione 1 | Roadmap revisionata: fondamenta estratte in una piattaforma base a librerie; skin-lesion consumer. (Superata dalla revisione 2.) |
| 2026-09-30 | — | — | setup | Creato questo documento di governo dello sviluppo autonomo. |

> Fasi 0 e 0b sono state completate **prima** dell'adozione di questo workflow; il loro dettaglio è
> in [`docs/fase-0-0b-implementation-log.md`](fase-0-0b-implementation-log.md).

---

## 7. Vincoli tecnici sempre validi

Riassunto operativo; il dettaglio è in `analisi-tecnica.md` (§ indicati).

- **Flyway append-only** (§5.4): mai modificare una migrazione già applicata; solo nuove `V<n>__`.
- **Codice generato non si edita a mano** (§5.7): override puntuali solo con marker `/* KEEP */`,
  con la responsabilità di tenerli allineati allo schema.
- **Single source of truth = descriptor YAML** (§5): nuove entità si aggiungono con un descriptor +
  build, non scrivendo a mano entità/DAO/REST.
- **Isolamento pazienti prima dell'AI** (§14): la Fase 2 non parte finché la 0c non è solida.
- **Posizionamento non-diagnostico** (§12): niente claim clinici/auto-diagnosi; screening informativo.
- **Privacy dati sanitari** (§12): minimizzazione, cifratura dove previsto, audit degli accessi.
- **Onestà nella verifica**: dichiarare sempre cosa è stato provato davvero e cosa no.

---

## 8. Cosa fa e cosa non fa Claude in questo workflow

> Dallo step B3c il lavoro si può dividere fra agenti specializzati (analista, coder, revisore,
> etichette) che seguono le spec in `specs/`: flusso, skill e proprietà dei file in
> [`.claude/README.md`](../.claude/README.md). Le regole di questa sezione valgono anche per loro.

**Fa:** crea branch, implementa, verifica, aggiorna la doc, fa push, prepara la PR, si ferma.

**Non fa senza conferma esplicita dell'utente:** merge su `main`, push forzati che riscrivono la
storia condivisa, auto-merge, eliminazione di branch remoti, modifiche a segreti/credenziali,
apertura di più step in parallelo.
