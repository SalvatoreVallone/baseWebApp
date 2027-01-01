# Sviluppo autonomo — regole operative e stato della roadmap

> Documento di **governo dello sviluppo assistito**. Definisce come Claude porta avanti la
> roadmap **uno step alla volta**, ogni step su un branch dedicato, chiudendo con una Pull request
> che l'utente **revisiona e mergia manualmente** su `main`.
>
> **Modello:** baseWebApp è una **piattaforma generata con JHipster** più i pochi artefatti custom
> condivisi (starter AI/ML), da cui nascono le webapp **consumer**, ciascuna nel proprio repository
> con la propria roadmap. Architettura e roadmap della base: [`piattaforma-base.md`](piattaforma-base.md).
> Qui c'è solo il *processo*; le regole tecniche stanno nei documenti tematici
> (`convenzioni-api.md`, `guida-entita-jdl.md`, `sicurezza.md`) e nella skill `stile-codice`.

---

## 1. Principi

1. **Uno step alla volta.** Si lavora su un solo step fino al merge. Non si apre il branch dello
   step successivo finché la PR corrente non è mergiata (o esplicitamente accantonata dall'utente).
2. **Un branch per step.** Ogni step vive su un branch dedicato che parte da `main` aggiornato.
   `main` non viene mai committato direttamente.
3. **Merge manuale dell'utente.** Claude **non** mergia mai su `main` e **non** abilita mai
   l'auto-merge. Alla fine di uno step apre/prepara la PR; l'utente controlla e mergia.
4. **Uno step = uno step della roadmap.** L'unità di lavoro è uno step della roadmap revisionata
   (`piattaforma-base.md`): step `B0`, `B1`, … su questo repo; i consumer hanno i propri step nei
   propri repository. Step ampi possono essere spezzati in più commit sullo stesso branch, ma
   restano **una sola PR** (decisione presa: "una PR per step/fase").
5. **Ogni step è rilasciabile e verificato.** Niente PR con codice non compilato o non provato: vedi
   la Definition of Done (§4).
6. **Vincoli tecnici del progetto sempre validi** (§7): migrazioni append-only, codice generato
   toccato il meno possibile, isolamento per utente prima dell'AI sui dati degli utenti.

---

## 2. Stato della roadmap

Legenda stato: ✅ completata · 🔜 prossimo step · ⬜ da fare · 🔒 bloccata da dipendenza o da una decisione dell'utente

Deliverable di dettaglio di ogni step: [`piattaforma-base.md`](piattaforma-base.md) §4–5.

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
| B3c — Setup SDD | agenti e skill in `.claude/` per lavorare per spec e in parallelo | ✅ | `B3c-setup-sdd` | #9 (mergiata) |
| B3d — Framework neutrale | base slegata da skin-lesion: documenti, esempi e test senza dominio | ✅ | `B3d-framework-neutrale` | #10 (mergiata) |
| B3d1 — Prossimi passi | backlog ordinato e procedura di ripresa (questa sezione) | ✅ | `B3d1-prossimi-passi` | #11 (mergiata) |
| B3e — Etichette i18n | chiavi e testi italiani mancanti; collaudo del flusso SDD | ✅ | `claude/dreamy-hamilton-a5adm7` | #12 (mergiata) |
| B3f — Action CI aggiornate | action deprecate (Node 20, `setup-java` v4) | ✅ | `claude/dreamy-hamilton-a5adm7` | #13 (mergiata) |
| B4 — Deploy costo-zero | primo deploy reale su free tier, hardening di produzione verificato | ✅ (verificato solo in CI) | `claude/dreamy-hamilton-a5adm7` | #14, #15, #16 (mergiate) |
| B2d — Verifica delle vulnerabilità | dependency-check backend funzionante, npm audit high/critical, scansione dell'immagine, alert CodeQL e Dependabot | ✅ | `claude/dreamy-hamilton-a5adm7` | #17 (mergiata) |
| B2d1 — Dependabot e JHipster | Spring Boot, JHipster e generatore solo in patch da Dependabot; minor e major con un aggiornamento di JHipster | ✅ | `claude/dreamy-hamilton-a5adm7` | #24 (mergiata) |
| B6 — Aggiornamento a JHipster 9.5 | JHipster 9.5 con Spring Boot 4.2: rigenerazione, conflitti, verifica; chiude lo scostamento di patch di B2d | ✅ | `claude/dreamy-hamilton-a5adm7` | #40 (mergiata) |
| B7 — Autorizzazioni dei CRUD generati | CRUD generati e loro pagine riservati a `ROLE_ADMIN` di default, punto di estensione `ApiAuthorizationCustomizer`, test della matrice degli accessi; `@EntityAuthority(ROLE_ADMIN)` su ogni entità del JDL; spec scritta dal consumer ristoWebApp; dopo B6, prima di B5 | ✅ | `claude/B7-autorizzazioni-crud` | #42 (mergiata) |
| B4a — Verifica reale dei deploy | verifica su istanza reale dei due target preparati in B4 (server Oracle A1, cloud Cloud Run + Neon) | 🔒 account | — | — |
| B4b — Publishing dello starter | starter risolvibile fuori da questa macchina; release `0.1.0` su Maven Central | ✅ | `claude/dreamy-hamilton-a5adm7` | #29, #30 (mergiate), tag `starter-v0.1.0` |
| B3e2 — Testi brevi non tradotti | ~70 valori brevi `it` identici a `en` da tradurre o motivare | ✅ | `claude/dreamy-hamilton-a5adm7` | #34 (mergiata) |
| B4d — Pagine admin in produzione | decidere cosa mostrare di Metrics, Configuration, Logs e API docs con l'actuator ridotto di B2 | ✅ | `claude/dreamy-hamilton-a5adm7` | #33 (mergiata con Trivy rosso, vedi B2d2) |
| B2d2 — CVE dell'immagine base Temurin | CVE dell'immagine base `eclipse-temurin:25-jre-noble`. CVE-2026-136270 (HIGH) della glibc (`libc6`, `libc-bin`, `locales` 2.39-0ubuntu8.12, corretta in 8.13): non più rilevata da Trivy locale (da confermare nel run della PR di B6). Nuova CVE-2026-150246 (HIGH) in `login`/`passwd` 1:4.13+dfsg1-4ubuntu3.2 (pacchetto `shadow`), corretta in 3.4: in attesa dell'immagine Temurin aggiornata. Confermato il 2026-12-28 con Trivy sull'immagine del 2026-12-16: è l'unica rimasta, la glibc è corretta e le librerie Java sono senza CRITICAL/HIGH. `25-jre`, `25-jre-resolute` e `25-jre-alpine` ne hanno di più, quindi si aspetta Temurin | ⬜ | — | — |
| B4f — `/management/info` pubblico | oggi mostra a chiunque commit, branch e profili attivi: ridurre i dati o limitarlo agli admin, valutando la versione mostrata nella navbar | ✅ | `claude/dreamy-hamilton-a5adm7` | #34 (mergiata) |
| B4e — Difetti minori del frontend generato | errori in console e versione "vunknown" trovati nella prova di B4 | ✅ | `claude/dreamy-hamilton-a5adm7` | #32 (mergiata) |
| B5 — Archetype/create-app | `create-app` crea un consumer rinominato da un ref della base, `update-from-base` lo aggiorna con un merge a 3 vie; starter AI/ML `0.1.0` dipendenza della base; job dello starter in `starter-ci.yml` | ✅ | `claude/B7-autorizzazioni-crud` | #43 (mergiata) |
| B8 — Modifiche allo schema delle entità | `incrementalChangelog` nella base e nei consumer, procedura per i cambi di schema (`guida-entita-jdl.md` §3), controllo append-only dei changelog nel job *Backend*, IT di coerenza schema/entità e `hbm2ddl validate` nei test | ✅ | `claude/B8-modifiche-schema-entita` | #46 (mergiata) |
| B9 — Ruoli e permessi configurabili | spec scritta e approvata nel consumer ristoWebApp; tre PR: **B9a** ruoli e stato dell'account letti a ogni richiesta, protezione dell'ultimo admin; **B9b** catalogo dei permessi e albero dei ruoli gestito dall'admin; **B9c** gestione utenti delegata | ✅ | `claude/B9a-ruoli-effetto-immediato`, `claude/B9b-permessi-configurabili`, `claude/B9c-utenti-delegati` | #48 (B9a, mergiata), #52 (B9b), #53 (B9c) |
| B11 — Correzioni dall'audit della base | spec `specs/B11-correzioni-audit/`: lingua, ruoli e input degli utenti, limite di richieste su registrazione, reset e cambio password, password fino a 72 byte, segreti nei log, errori 500 evitabili, cache degli utenti, controllo append-only, starter `0.1.1` da pubblicare (§2.1 punto 13) | ✅ | `claude/B11-correzioni-audit` | #52 |
| B10 — Utenti predefiniti in produzione | in `prod` l'app non accetta richieste finché `admin` o `user` hanno la password predefinita: prima password da `INITIAL_ADMIN_PASSWORD`, `user` disattivato; sviluppo e test invariati | ✅ | `claude/B10-utenti-predefiniti` | #52 |
| B12 — Regole del codice e verifica di sicurezza | Javadoc completi, niente nomi di classe qualificati nel codice, controllo SQL injection, XSS e CSRF di ogni metodo; regole nell'agente `coder` e nella skill `stile-codice` (chiesto dall'utente il 2026-12-23); due PR: **B12a** strumenti, nomi qualificati, sicurezza, agenti; **B12b** i soli Javadoc e il loro controllo (§2.1 punto 15) | ✅ | `claude/B12-regole-codice-sicurezza`, `claude/B12b-javadoc` | #52 |
| B13 — Login con Google (poi Apple) | spec `specs/B13-login-google/`: accesso con Google dal server, spento senza credenziali; **B13a** Google in due PR (server, pagine), **B13b** Apple con spec propria | 🔜 B13a implementata (server e pagine), PR da aprire | `claude/B13-login-google`, `claude/B13-login-google-pagine` | — |

### 2.1 Prossimi passi, in ordine

1. ~~**B3e — Etichette i18n**~~: ✅ PR #12 (spec `specs/B3e-etichette/`). Primo ciclo completo
   degli agenti: analista → etichette e coder in parallelo → revisore.
2. ~~**B3f — Action CI aggiornate**~~: ✅ PR #13.
   Testo originale: (fix piccolo del `coder`). Le annotation dei run segnalano action su
   Node 20 deprecato e `actions/setup-java@v4` non più aggiornato. Portare `checkout`, `setup-java`,
   `setup-node`, `upload-artifact` alle major correnti in `ci.yml` e `security.yml` (verificare le
   versioni dalle release ufficiali, non a memoria). **Fatto quando:** run verde senza avvisi di
   deprecazione.
3. ~~**B4 — Deploy costo-zero**~~: ✅ PR #14–#16. Due target con la stessa immagine (server: compose con
   Caddy e Postgres; cloud: Cloud Run + Neon), immagine multi-arch pubblicata su GHCR, entrambi
   **verificati solo in CI** (D9: niente account con carta per ora). La verifica su istanza reale è
   B4a, bloccata dalla decisione dell'utente sull'account (§2.2).
4. ~~**B4b — Publishing dello starter**~~: ✅ `0.1.0` su Maven Central il 2026-12-08 (spec `specs/B4b-publishing-starter/`, decisioni
   D1–D7 del 2026-12-06). Lo starter si pubblica su **Maven Central** da GitHub Actions
   (`starter-release.yml`, tag `starter-vX.Y.Z`, environment `maven-central` con approvazione) con le
   coordinate `io.github.salvatorevallone.basewebapp:ai-ml-integration-starter`; nella PR la release
   si prova a secco senza segreti. Dopo il merge servono le azioni dell'utente U2–U6 (account del
   Central Portal, chiave GPG, environment e segreti, ruleset sui tag, tag e approvazione: procedura
   nel README dello starter), poi la PR di chiusura (T9) a `0.1.1-SNAPSHOT` con l'esito nel registro.
   **Prerequisito** di B5 e dell'app di esperimento.
5. **B3e2 — Testi brevi non tradotti** (✅ PR #34, spec `specs/B3e2-testi-brevi/`) (bassa priorità, dopo B4; decisione dell'utente in B3e).
   Circa 70 valori `it` sotto le 3 parole identici a `en`, che il controllo non segnala per scelta:
   alcuni legittimi ("ID", "p95"), altri no ("Refresh list", "Bad request.", "Invalid ID").
   Tradurli o elencarli in `eccezioni-i18n.json` con il motivo. Includere l'ordine di
   `form.button`/`form.language` in `it/settings.json` (invertito rispetto a `en`) e i punti minori
   lasciati dalla revisione di B3e sullo script (eccezioni dichiarate ma mai applicate, file di
   eccezioni cercato accanto allo script e non nel progetto analizzato).
6. **B4d — Pagine admin in produzione** (✅ PR #33, spec `specs/B4d-pagine-admin-prod/`: menu e rotte admin guidati dagli endpoint esposti, `jhimetrics` riesposto in prod, `loggers` attivabile dal deploy, niente `javascript:` né script inline in Swagger UI) (decisione dell'utente in B4, step a parte). Con
   l'esposizione minima dell'actuator di B2 (`health,info,prometheus,metrics`) e OpenAPI disattivato in
   prod, le pagine *Metrics*, *Configuration*, *Logs* e *API* dell'amministrazione restano vuote (404 su
   `jhimetrics`, `threaddump`, `env`, `configprops`, `loggers`, `/v3/api-docs`). Deciso dall'utente
   il 2026-12-13 (`specs/B4d-pagine-admin-prod/analisi.md`, "Decisioni dell'utente"): pagine e voci
   di menu mostrate solo se l'endpoint è esposto, `jhimetrics` riesposto ai soli `ROLE_ADMIN`,
   `loggers` attivabile dal deploy valutando il rischio con `sicurezza.md` §4. Da B4e: il
   pulsante *Show Stacktrace* di `metrics-modal-threads.html` usa ancora `href="javascript:…"` (bloccato
   dalla CSP) e `swagger-ui/index.html` ha script inline.
7. **B4e — Difetti minori del frontend generato** (✅ PR #32: corretti NG0951 e link `javascript:`, versione di riserva da `package.json`; i 401 di `/api/account` da anonimo restano, accettati dall'utente; `metrics-modal-threads` e `swagger-ui` passano a B4d) (fix piccoli del `coder`, emersi dalla prova nel
   browser di B4 con la CSP di produzione):
   - `NG0951` in console sulla pagina di richiesta reset password (`viewChild.required` di `email` in
     `password-reset-init.ts`, codice JHipster);
   - link del menu con `href="javascript:…"` segnalati dalla CSP (nessun effetto, solo rumore in console);
   - versione mostrata come "vunknown" nella barra di navigazione dell'immagine di produzione;
   - `swagger-ui/index.html` con script inline (irrilevante finché OpenAPI resta spento in prod: da
     rivedere insieme a B4d).
   **Fatto quando:** nessun errore in console navigando l'app con la CSP di produzione e versione corretta.
8. **B6 — Aggiornamento a JHipster 9.5** (✅ PR #40 mergiata, `specs/B6-jhipster-9.5/`): Spring Boot
   4.2 e generatore 9.5 insieme, con rigenerazione e verifica completa. Dependabot non propone queste
   minor (B2d1), quindi va pianificato a mano. Fatto con il delta 9.4 → 9.5 applicato a 3 vie; il
   parent è **4.2.1** invece della 4.2.0 di JHipster (scostamento di patch, `sicurezza.md` §5.1).
9. **B7 — Autorizzazioni dei CRUD generati** (✅ PR #42, `specs/B7-autorizzazioni-crud/`, spec
   scritta dal consumer ristoWebApp, D1–D4 approvate il 2026-12-19): i controller CRUD generati da
   JHipster non hanno controlli di ruolo, quindi bastava registrarsi per scrivere su qualunque entità.
   Ora `/api/**` non di framework richiede `ROLE_ADMIN` (letture comprese), `GET /api/users` è admin,
   il consumer apre con bean `ApiAuthorizationCustomizer` e il test della matrice degli accessi
   verifica ogni endpoint; rotte e menu delle entità nel frontend sono admin-only. Ogni entità del JDL
   porta `@EntityAuthority(ROLE_ADMIN)`, così i test generati girano come admin
   (`JdlEntityAuthorityTest`). **Dopo B6** (mergiata prima, #40) **e prima di B5** (deciso dall'utente
   il 2026-12-19), così l'archetype nasce col default sicuro.
10. **B5 — Archetype/create-app** (✅ PR #43, `specs/B5-create-app/`, D1–D10 approvate il
   2026-12-19): `node tools/create-app/create-app.mjs` crea un consumer da un ref della base (rinomina
   con le forme del nome di JHipster, esclusioni delle parti della sola base, segreto JWT nuovo,
   manifest `.basewebapp.json`, `entities.jdl` con l'obbligo di `@EntityAuthority(ROLE_ADMIN)`, copia
   della `.claude` con la sezione *Consumer* dell'indice pronta), `update-from-base.mjs` lo aggiorna
   con un merge a 3 vie. La base dichiara lo starter `0.1.1` con il mock spento in `prod`. Guida:
   [`create-app.md`](create-app.md). Dopo il merge: valutare il job *Create-app (consumer di prova)*
   fra i check richiesti di `main` e agganciare ristoWebApp con la procedura di `create-app.md` §6
   (azioni dell'utente).
11. **B8 — Modifiche allo schema delle entità** (spec `specs/B8-modifiche-schema-entita/`, D1–D6
   approvate il 2026-12-20): cambiare un campo di un'entità in produzione (lunghezza, tipo, nome,
   obbligatorietà) e rigenerare riscriveva il changelog originale, e in `prod` l'app non partiva.
   Ora il `.yo-rc.json` ha `incrementalChangelog: true`, `guida-entita-jdl.md` §3 dà la procedura
   per ogni caso (provata su PostgreSQL con dati), `tools/liquibase/controlla-append-only.mjs` ferma
   la CI se un changelog già in `main` cambia, e `SchemaEntitaCoerenzaIT` con `hbm2ddl validate`
   fallisce se manca un changelog. Arrivano ai consumer con `create-app` e `update-from-base`; la
   prima rigenerazione dopo l'aggiornamento cambia solo i `.jhipster/*.json` (`create-app.md` §5).
   ristoWebApp non è in produzione: nessun recupero. Fix successivo (D5 b, fatto il 2026-12-20):
   `jhi_user.email` a `varchar(254)` con `20261220231023_updated_entity_User_email.xml`, come
   `length` e `@Size` di `User`; prima un'email valida di 192–254 caratteri passava la validazione e
   la registrazione rispondeva 500. `SchemaEntitaCoerenzaIT` non ha più scostamenti dichiarati.
12. **B9 — Ruoli e permessi configurabili** (spec approvata dall'utente il 2026-12-22 nel consumer
   ristoWebApp, `docs/proposte-base/B9-ruoli-configurabili/`, D1–D5): prima **B9a**, che chiude un
   problema di sicurezza già presente (un account disattivato o declassato restava valido fino alla
   scadenza del token: 24 ore, 30 giorni con *Ricordami*): fatta, #48. B9b e B9c erano previste dopo
   il go-live di San Pietro (D2): l'utente ha deciso il 2026-12-23 di completarle subito nella base.
   B9b e B9c sono implementate; B9c va in PR dopo il merge di B9b, di cui contiene i commit.
13. **B11 — Correzioni dall'audit della base** (spec `specs/B11-correzioni-audit/`, approvata dall'utente il
   2026-12-28 con D1 = C e D2 = A). Corregge i problemi verificati dall'audit in sola lettura del 2026-12-20 e
   quelli trovati in B12: email che non partivano senza lingua, ruoli di base cancellabili, 500 su input admin e
   su un ordinamento sbagliato, password di 50 caratteri nei form contro 72 byte nel backend, nessun limite su
   registrazione, reset e cambio password, segreti nei log di `dev`, dati vecchi dalle cache degli utenti,
   corsa nella pulizia notturna, casi limite del controllo append-only, timeout dello starter ignorati.
   Lo starter `0.1.1` è su Maven Central dal 2026-12-29 e l'app lo usa (`ai-ml-integration-starter.version`).
14. **B10 — Utenti predefiniti in produzione** (spec `specs/B10-utenti-predefiniti/`, approvata dall'utente il
   2026-12-28 con D1, D2 e D3 = A). `data/user.csv` crea `admin`/`admin` e `user`/`user` anche in prod. Ora un
   controllo all'avvio, solo in `prod`, dà ad `admin` la password di `INITIAL_ADMIN_PASSWORD` e disattiva `user`; se la
   variabile manca quando serve, l'app non parte (`deploy.md` §1.5). ristoWebApp riceve tutto con l'aggiornamento
   dalla base, insieme a B9a, e imposta la variabile al primo deploy di ognuno dei suoi ambienti.
15. **B12 — Regole del codice e verifica di sicurezza** (spec `specs/B12-regole-codice-sicurezza/`,
   approvata dall'utente il 2026-12-27 con D1–D4 = A). Va prima di B11; l'ordine deciso è B12, B11, B10,
   B9b, B9c. Due PR:
   - **B12a**: controllo Checkstyle dei nomi di classe qualificati (`checkstyle-java.xml`, `verify` e CI) e
     correzione dei 23 presenti; `tools/regole-java/completa-generato.mjs` da eseguire dopo ogni
     `jhipster jdl`; correzioni S1–S4 (XSS in `jhiTranslate`, `/count` generato senza `@PreAuthorize`,
     500 con chiave di reset o email assenti); `SecurityRulesTest` e regole ESLint;
     `/api/v1/admin/**` riservato agli admin di default; regole negli agenti e nelle skill;
   - **B12b**, subito dopo: Javadoc completi su tutta la produzione e starter, e il loro controllo in
     `checkstyle-java.xml`, quindi in `verify` e in CI.

### 2.2 Decisioni aperte (spettano all'utente)

- **App di esperimento**: dominio, repository e tempi li comunica l'utente; finché non lo fa non si
  avvia nulla.
- **PII nei log**: email e login a livello DEBUG nel codice generato (`sicurezza.md` §6). Ridurli
  significa divergere da JHipster.
- **Refresh token / scadenza più corta** dei JWT (`sicurezza.md` §6): utile per consumer con dati
  sensibili.
- **Pagine admin in produzione**: vedi B4d (§2.1).
- **Account per il deploy reale** (B4a): Oracle Cloud e Google Cloud chiedono una carta di credito;
  l'utente ha deciso di non inserirla per ora (2026-12-05). Finché non cambia idea, i due target sono
  verificati solo in CI.
- **Ruleset di `main`**: la regola `code_scanning` non risulta più attiva (era presente a fine
  novembre); `required_status_checks` invece è attiva. Da confermare se voluto.
- **Alert CodeQL**: i 15 da chiudere a mano con le motivazioni di `sicurezza.md` §5.2 (il dismiss
  richiede l'interfaccia di GitHub).

### 2.3 Ripresa del lavoro in una nuova sessione

1. `git fetch origin && git switch main && git pull`; verificare che non ci siano branch aperti.
2. Leggere questa §2 con la skill `leggi-docs`, non il documento intero:
   `bash .claude/skills/leggi-docs/sezione.sh docs/sviluppo-autonomo.md "2. Stato"`.
3. Il flusso di lavoro è in [`.claude/README.md`](../.claude/README.md): spec per gli step che
   richiedono scelte, `coder` in modalità fix per quelli piccoli, `revisore` prima della PR.
4. Prendere il primo step ⬜ di §2.1 e seguire la procedura di §5.

**Ambiente di sviluppo noto** (limiti che hanno già causato errori). Valgono ovunque:

- `main` è protetto: PR obbligatoria e check della CI obbligatori.
- L'esito della CI si legge dall'API pubblica (job, step e annotation); log dei job, artifact e alert
  di code scanning richiedono login: vanno chiesti all'utente.
- Per il lint si usa `npm run lint` (`eslint .` su tutto il repo), non `npx eslint <cartella>`; per
  il backend `verify`, non `test`.
- Prima del primo commit controllare `git config user.name` e `user.email`: autore e committer sono
  sempre l'utente, mai Claude, e niente righe di attribuzione in commit e PR (§3.2).
- La PR la apre sempre l'utente, anche dove `gh` è disponibile (§3.3).

*Macchina locale dell'utente:*

- Node non è nel PATH: `export NVM_DIR="$HOME/.nvm"; . "$NVM_DIR/nvm.sh"; nvm use --lts`.
- Né `gh` né token GitHub.
- Docker assente: gli IT con Testcontainers si verificano solo in CI (skill `verifica`).

*Sessione cloud di Claude Code* (dallo step B3e):

- Docker: il client c'è, il daemon va avviato (`dockerd` in background); dopo, IT con Testcontainers,
  compose e smoke test si verificano in locale (skill `verifica`).

- Node 22 già nel PATH (`/opt/node22/bin`), nvm assente; `node_modules` non c'è: installarlo con
  `npm ci --ignore-scripts` prima di `lint` e `prettier:check`.
- `git config` predefinito con autore "Claude": va reimpostato (§3.2) prima di committare.
- `gh` disponibile, ma la PR non si crea comunque (§3.3).
- Dopo aver ricreato il branch da `origin/main` (`git switch -C … origin/main`) il branch remoto di
  riferimento è `main`: il push va fatto **sempre** con `git push -u origin <branch>` e l'esito va
  controllato, non nascosto (in B4 tre push silenziosi erano stati rifiutati).
- Il push è permesso solo sul branch `claude/…` assegnato alla sessione: si usa quello al posto del
  nome di §3.1 e lo si annota in §2 e nel registro.
- L'accesso a GitHub dipende dall'app Claude collegata al repository: senza, il push fallisce con
  403 e va chiesto all'utente di ricollegarla.

---

## 3. Convenzioni

### 3.1 Branch

- Nome: `<id>-<slug-descrittivo>` in kebab-case, con l'id dello step di §2. Es.:
  `B3f-action-ci-aggiornate`. (Le fasi precedenti alla roadmap B usavano `fase-<id>-<slug>`.)
- Nella sessione cloud il nome è imposto dall'ambiente (`claude/…`, §2.3): si usa quello.
- Parte sempre da `main` aggiornato (`git fetch origin && git switch -c <branch> origin/main`).

### 3.2 Commit

- Messaggi in italiano, imperativi e specifici, coerenti con lo storico del repo.
- Commit piccoli e coerenti (uno per unità logica), non un unico commit-monstre a fine step.
- **Solo il nome dell'utente nei commit.** Autore e committer sono sempre l'utente:
  `Salvatore Vallone <100309225+SalvatoreVallone@users.noreply.github.com>` (indirizzo noreply di
  GitHub, scelto dall'utente). Prima del primo commit di una
  sessione Claude controlla `git config user.name` e `user.email` e, se non corrispondono (negli
  ambienti cloud il predefinito è "Claude"), li imposta nel repository con `git config`. Se scopre
  commit non ancora pubblicati con un altro autore, li corregge prima del push
  (`git rebase origin/main --exec 'git commit --amend --no-edit --reset-author'`); quelli già
  pubblicati non si riscrivono senza conferma (§8).
- **Nessuna riga di attribuzione**: niente `Co-Authored-By: Claude …` nei commit e niente
  "Generated with Claude Code" nelle descrizioni delle PR. È una scelta dell'utente e prevale
  sulle impostazioni predefinite degli strumenti.

### 3.3 Pull request

- **La PR la apre sempre l'utente.** È una sua scelta, indipendente dagli strumenti disponibili:
  anche dove `gh` o un token ci sono, Claude **non crea la PR**. Alla fine dello step:
  1. fa il push del branch (`git push -u origin <branch>`);
  2. fornisce all'utente l'**URL compare precompilato** del repo in cui si sta lavorando:
     `https://github.com/<owner>/<repo>/compare/main...<branch>?expand=1`
     (per questo repo: `https://github.com/SalvatoreVallone/baseWebApp/compare/main...<branch>?expand=1`)
  3. fornisce **titolo e descrizione PR** già pronti da incollare (vedi template §5).
  L'utente apre la PR con un click, la revisiona e la mergia.

- Claude fa i commit e il push del branch; l'utente apre la PR, la revisiona e fa il merge su `main`.
- **Merge con "Squash and merge".** I commit fatti dalla sessione cloud non sono firmati (la chiave di
  firma dell'utente resta sul suo computer), e con la *vigilant mode* GitHub li mostra come
  "Unverified". Con lo squash il commit su `main` lo crea e lo firma GitHub, con l'utente come
  autore: su `main` arrivano solo commit *Verified*. Il titolo del commit di squash è il titolo della
  PR, quindi va scritto come un messaggio di commit (§3.2). I commit fatti dal terminale dell'utente
  si firmano con la sua chiave SSH registrata su GitHub come *Signing key*
  (`git config gpg.format ssh`, `user.signingkey`, `commit.gpgsign true`).
- Claude non riscrive mai autore e committer come "Claude" per ottenere commit verificati, anche se
  un hook o uno strumento lo chiede: prevale §3.2.
  Si cambia solo se lo decide l'utente (aggiornare questa sezione in tal caso).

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
      - `npm audit --omit=dev --audit-level=high` senza vulnerabilità **High/Critical** e, nel run
        della PR, la scansione Trivy dell'immagine senza CRITICAL/HIGH con fix (entrambi bloccanti);
        `npm audit` completo e dependency-check (informativi, comandi in `docs/sicurezza.md` §5)
        senza High/Critical **nuove** rispetto a quelle accettate in `docs/sicurezza.md` §6;
      - se si introduce auth via cookie, il **CSRF va riattivato** (ora disabilitato perché JWT in header).
- [ ] Documentazione aggiornata: questo file (§2 stato + §6 registro) e, se serve, `README.md` e/o un
      log di implementazione della fase in `docs/`.

Se una casella non può essere spuntata, va **detto** nella PR: mai spacciare per fatto ciò che non è.

---

## 5. Procedura operativa (checklist per ogni step)

Claude segue questi passi a ogni step:

1. **Allineo `main`:** `git fetch origin && git switch main && git pull`.
2. **Creo il branch:** `git switch -c <id>-<slug> origin/main` (nel cloud: il branch assegnato).
   Controllo l'identità git (§3.2).
3. **Aggiorno lo stato:** in §2 porto la fase corrente a 🔜/in corso e annoto il branch.
4. **Implemento** in commit piccoli e coerenti (§3.2), rispettando i vincoli §7.
5. **Verifico** secondo la Definition of Done (§4).
6. **Aggiorno la documentazione:** §2 (stato → in review), §6 (registro), eventuale log di fase.
7. **Push:** `git push -u origin <branch>`.
8. **Preparo la PR:** fornisco URL compare + titolo + descrizione (template sotto).
9. **Mi fermo e attendo** la revisione/merge dell'utente. Non apro il branch successivo prima.
10. **Dopo il merge** (l'utente conferma): in §2 porto la fase a ✅ e segno la PR; il prossimo step
    diventa 🔜.

### Template descrizione PR

```markdown
## Fase <id> — <titolo>

### Cosa fa
<sintesi dei deliverable realizzati, riferiti alla spec (`specs/<id>`) o alla roadmap>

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
| 2027-01-01 | B13a (pagine) | `claude/B13-login-google-pagine` | implementata, PR da aprire | T12–T18: pulsante, pagina di ritorno `/login/external`, sezione in *Impostazioni*, variabili nel compose, smoke test, documenti (`deploy.md` §1.9, `sicurezza.md` §4.5). Provata nel browser con un provider finto; resta la prova con un account Google vero (U1–U4). Trovato con `update-from-base`: un consumer con una propria radice `application:` in `application.yml` può ritrovarsela doppia senza conflitto, e solo l'avvio lo mostra (`create-app.md` §5). |
| 2027-01-01 | B13a (server) | `claude/B13-login-google` | implementata e rivista, PR da aprire | Spec approvata con D1 = B (chiunque abbia Google, con `EXTERNAL_LOGIN_SIGN_UP=false` per le app riservate), D2 = A (nessuna unione per email), D3 = A (amministratori solo con password). T1–T11. La revisione ha trovato e chiuso il collegamento concluso da un'altra persona sullo stesso browser (R8b). Le credenziali si impostano solo dopo la PR delle pagine. |
| 2026-12-29 | Maven Wrapper 3.4.0 | `claude/maven-wrapper-3.4` | ✅ mergiata, PR #56 | Sostituisce la PR #50 di Dependabot: wrapper 3.4.0 e springdoc 3.3.1. Tolto `.mvn/wrapper/maven-wrapper.jar` dello scaffold: il wrapper 3.4.0, se lo trova, lo usa al posto del proprio codice e non parte (`DistributionInstaller` non trovata). Se una rigenerazione di JHipster lo ricrea, va tolto di nuovo. |
| 2026-12-29 | B11, starter 0.1.1 nell'app | `claude/starter-0.1.1-nell-app` | ✅ mergiata, PR #55 | Release `0.1.1` su Maven Central: tag `starter-v0.1.1` su `bb8d1a3`, run `starter-release` 52612010130. L'app e il `consumer-check` passano alla `0.1.1`; lo starter torna in sviluppo come `0.1.2-SNAPSHOT`. |
| 2026-12-28 | Starter 0.1.1 e fix | `claude/starter-0.1.1` | ✅ mergiata, PR #54 | Versione `0.1.1` dello starter (B11). Tre difetti segnalati da ristoWebApp: in `prod` i file JavaScript (`text/javascript`) partivano non compressi; due test del frontend lasciavano attivi i timer finti; `smoke-test.sh` scambiava i dati strutturati `application/ld+json` per script inline e non vedeva un tag scritto su più righe. B9b e B9c sono in `main` con le PR #52 e #53. |
| 2026-12-28 | B10 | `claude/B10-utenti-predefiniti` | ✅ mergiata, PR #52 | Spec `specs/B10-utenti-predefiniti/` approvata con D1, D2, D3 = A. `DefaultAccountsGuard` (solo `prod`, dopo Liquibase e prima di aprire la porta), variabile `INITIAL_ADMIN_PASSWORD` anche da file, recupero con `RESET`; `image.yml` e `verifica-consumer.sh` verificano l'avvio rifiutato e i login predefiniti. Durante lo sviluppo aggiunto T6: home e registrazione non suggeriscono più gli account predefiniti in produzione. Esiti delle prove in `tasks.md`, *Esiti di T5*. Il branch parte da B11. |
| 2026-12-28 | B11 | `claude/B11-correzioni-audit` | ✅ mergiata, PR #52 | Spec `specs/B11-correzioni-audit/` approvata con D1 = C (10 richieste ogni 10 minuti per indirizzo, più una email di reset ogni 2 minuti per account) e D2 = A (release `0.1.1` dello starter dopo il merge). Ogni correzione ha un test che senza di essa fallisce. Il branch parte da B12b. |
| 2026-12-27 | B12b | `claude/B12b-javadoc` | ✅ mergiata, PR #52 | Javadoc completi su tutti i metodi di produzione, starter e `consumer-check` compresi (183 violazioni → 0), con le condizioni reali delle eccezioni; controllo Javadoc attivo in `checkstyle-java.xml`, quindi in `verify` e nel passo *Regole Java* della CI. Solo commenti: le classi compilate con `-g:none` sono identiche a prima, nessuna release dello starter. Il branch parte da B12a. |
| 2026-12-27 | B12a | `claude/B12-regole-codice-sicurezza` | implementata e rivista | Spec `specs/B12-regole-codice-sicurezza/` approvata con D1–D4 = A. Checkstyle `regole-java` per i nomi di classe qualificati (23 → 0, restano le omonimie); script `tools/regole-java/completa-generato.mjs` per il codice generato, con test, nel job *Backend* e in `verifica-consumer.sh`. Sicurezza: `jhiTranslate` sanifica l'HTML ed ESLint vieta quello non sanificato; reset e cambio password validati; nessuna ricerca con email nulla; `SecurityRulesTest` con prove negative (`SecurityRulesSelfTest`); un token nel cookie o nell'indirizzo non autentica; `/api/v1/admin/**` solo admin di default. Comprende il fix dell'email in registrazione (#49) e quelli emersi da ristoWebApp. I Javadoc sono in B12b. |
| 2026-12-20 | B8 (fix `jhi_user.email`) | `claude/B8-modifiche-schema-entita` | in review | Fix piccolo del `coder` (D5 b): `jhi_user.email` da `varchar(191)` (changelog iniziale di JHipster) a `varchar(254)` come `length`/`@Size` di `User`, con `20261220231023_updated_entity_User_email.xml` (`modifyDataType`, author `baseWebApp`) incluso prima della needle incrementale di `master.xml` (`guida-entita-jdl.md` §3.3); l'indice `ux_user_email` resta. Tolto lo scostamento da `SchemaEntitaCoerenzaIT`; nuovo `AccountResourceIT.testRegisterValidWithLongestEmail` (email di 254 caratteri, senza `@Transactional`): 500 senza il changelog, 201 con. Provato anche su un DB PostgreSQL creato dal jar di `main`, poi avviato col jar del fix. **Ritocchi collegati, approvati dall'utente:** form admin di gestione utenti con email massima 254 (era 191, validatore e messaggio) e test del limite nella spec del form service; messaggio `global.messages.validate.email.maxlength` (en/it) e testo di fallback in registrazione, impostazioni e reset da "50" a "254" caratteri; email obbligatoria solo in registrazione (`@NotNull` sul getter di `ManagedUserVM`, usato solo da `POST /api/register`): senza email da 201 a 400 (account mai attivabile), con un caso in `AccountResourceIT.testRegisterInvalidUsers`. Nella gestione utenti admin e in `/api/account` l'email resta facoltativa (deciso dall'utente il 2026-12-22). |
| 2026-12-20 | B8 | `claude/B8-modifiche-schema-entita` | ✅ #46 (mergiata) | Spec `specs/B8-modifiche-schema-entita/` approvata con D1–D6 come raccomandato (prove dell'analista su un consumer reale: P0, A0–A6, B1–B2, T1–T2). `.yo-rc.json` con `incrementalChangelog: true`; `tools/liquibase/controlla-append-only.mjs` (diff a tre punti col merge-base, uscite 0/1/2, deroghe in `eccezioni-append-only.json`, vuoto) con test `node --test`, eseguito nel job *Backend* con `fetch-depth: 0` contro la base della PR o `github.event.before`; `SchemaEntitaCoerenzaIT` (colonne, lunghezze delle `varchar`, `NOT NULL`; `jhi_user.email` scostamento dichiarato, D5) e `hbm2ddl.auto: validate` in `testdev`/`testprod`, suite della base verde. Guida §3 riscritta. Prova end-to-end su un consumer creato dal ramo, PostgreSQL in `prod` con 30 righe: i casi di R2 in sequenza secondo la guida, avvio `prod` riuscito dopo ognuno, nessun dato perso se non per scelta scritta; IT rosso senza changelog (`prodotto.nome: varchar(10) nel DB, length = 30 nell'entità`) e `Schema validation: wrong column type` con `Integer` → `Long`. |
| 2026-12-19 | B5 | `claude/B7-autorizzazioni-crud` | ✅ mergiata | PR #43 mergiata dall'utente (squash). Dopo il merge: correzione di 2 alert CodeQL (js/file-system-race) negli script di create-app, in una PR a parte. |
| 2026-12-19 | B5 | `claude/B7-autorizzazioni-crud` | in review | Spec `specs/B5-create-app/` approvata con D1–D10 come raccomandato (D5: il job "Starter AI/ML (test)" mantiene il nome e parte a ogni PR, perché è un check richiesto). `tools/create-app/` con `create-app.mjs`, `update-from-base.mjs`, `regole.json`, test `node --test` e `verifica-consumer.sh`; job leggero in `ci.yml` e workflow `create-app.yml`; job dello starter in `starter-ci.yml`; starter `0.1.0` nel pom della base. Scostamenti dalla spec: create-app riformatta i file rinominati con il Prettier della base (serve `npm ci` nella base), `docs/create-app.md` resta solo nella base, `node --test tools/create-app/*.test.mjs` al posto della cartella (Node 24 non accetta una cartella). Verifica sul consumer di prova `shopOnlineApp` in sessione cloud con Docker: vedi `specs/B5-create-app/tasks.md`, T12. |
| 2026-12-19 | B7 | `claude/B7-autorizzazioni-crud` | ✅ mergiata | PR #42 mergiata dall'utente (squash). Prossimo step: B5. |
| 2026-12-19 | B7 | `claude/B7-autorizzazioni-crud` | in review | Spec `specs/B7-autorizzazioni-crud/` scritta dalla sessione di ristoWebApp, approvata con D1–D4 come raccomandato; ordine deciso dall'utente: dopo B6 (mergiata prima, #40) e prima di B5. `SecurityConfiguration`: `/api/account/**` autenticato e `GET /api/users` admin espliciti, poi i bean `ApiAuthorizationCustomizer` (`orderedStream()`), poi `GET /api/v1/version` pubblico, `/api/v1/**` autenticato e `/api/**` da `authenticated()` a `ROLE_ADMIN`. Test: IT a fette (default, customizer, `/api/admin/**` non scavalcabile, avvio che fallisce con `anyRequest()`), `AbstractApiAuthorizationMatrixIT` con sottoclasse della base (contesto completo) e prova che un'apertura non dichiarata fa fallire la matrice. `ExceptionTranslatorIT` (generato) ora con utente admin: il suo controller di test è sotto `/api/**`. Frontend: `canActivate` con `ROLE_ADMIN` sul ramo delle entità in `app.routes.ts` (non `canMatch`, che sul path `''` interferisce con le rotte di errore) e menu *Entities* con `*jhiHasAnyAuthority`. Allineato con `main` dopo il merge di B6 (merge senza conflitti). **Revisione** (decisioni dell'utente): `@EntityAuthority(ROLE_ADMIN)` obbligatoria su ogni entità del JDL, perché i `<Entità>ResourceIT` generati girano come `ROLE_USER` e con il default admin ricevono 403 (17/17 sulla prova di T8); `JdlEntityAuthorityTest` legge `.jhipster/*.json` (AC12); rigenerazione di `Customer` annotato sulla copia: `CustomerResourceIT` 17/17 e matrice verdi (AC13); letture aperte con `@EntityReadAuthority` più customizer. `/v3/api-docs/**` e `/management/**` spostati prima dei customizer (un consumer non può aprire l'actuator); la matrice azzera il rate limiter di login e chiede `WWW-Authenticate` sui 401 da anonimo. |
| 2026-12-19 | B6 | `claude/dreamy-hamilton-a5adm7` | ✅ mergiata | PR #40 mergiata dall'utente. |
| 2026-12-19 | B2d2 | `claude/dreamy-hamilton-a5adm7` | ⬜ allargato | Decisione dell'utente durante la revisione di B6: B2d2 diventa "CVE dell'immagine base Temurin". Trivy locale non rileva più CVE-2026-136270 della glibc (da confermare nel run della PR di B6); rileva invece CVE-2026-150246 (HIGH) in `login`/`passwd` 1:4.13+dfsg1-4ubuntu3.2, corretta in 3.4, in attesa della nuova immagine Temurin. |
| 2026-12-19 | B6 | `claude/dreamy-hamilton-a5adm7` | in review | Spec `specs/B6-jhipster-9.5/` approvata con D1 B, D2 B, D3–D7 come raccomandato. **JHipster 9.5.0** applicato come delta fra due generazioni pulite (9.4.0 e 9.5.0 della stessa `.yo-rc.json`) committate in un ramo orfano solo locale, cancellato e mai pushato; la generazione 9.4.0 coincide con B0 salvo `defaultCommand` in `.yo-rc.json`, la nota di B0 nel README e il keystore TLS (casuale a ogni generazione). Conflitti solo in `pom.xml`, `package.json` e `README.md`, risolti con P1, P4, P5 e D6. **Spring Boot 4.2.1** in app, starter e `consumer-check` (Tomcat 11.0.30), senza la proprietà `tomcat.version` 11.0.29 del generatore, che lo farebbe scendere: alla prossima rigenerazione 9.5.x il generatore la rimetterà, va tolta di nuovo (R-2). `commons-text` tolta dal `dependencyManagement` (P2: l'enforcer della convergenza ha `fail=false`). Dal generatore: `ExceptionTranslator` (ogni `AuthenticationException` → 401 "Invalid credentials", "Invalid sort property" come detail in prod), password massima **72 byte** UTF-8, `-XX:-UseBASE64Intrinsics` nell'entrypoint, `serviceWorker` nella build (worker non registrato), icona `trash` e pulsante *Back* nei form admin, script `try-it` (senza sezione nel README, D6), Postgres 18.7 (anche nel compose di produzione e in `image.yml`, D7). Nessun file i18n toccato. **Da chiudere senza merge (R-9):** le PR di Dependabot per Spring Boot 4.1.x. |
| 2026-12-13 | B4f, B3e2 | `claude/dreamy-hamilton-a5adm7` | ✅ mergiata | PR #34 mergiata dall'utente (squash). |
| 2026-12-13 | B3e2 | `claude/dreamy-hamilton-a5adm7` | in review | Spec `specs/B3e2-testi-brevi/` approvata con D1–D5 come raccomandato. **Testi** (`etichette`): dei 71 valori `it` identici a `en`, 25 tradotti e 46 registrati come eccezioni motivate con 7 motivi standard; 4 testi non identici di `metrics.json` corretti ("Mediana" → "Media", "eventi al secondo" → "tempo in millisecondi", Show/Hide stacktrace); ordine di `settings.form` allineato a `en`. **Script** (`coder`): niente più soglia delle 3 parole nell'avviso "valori identici"; eccezioni lette dal progetto analizzato (`src/main/webapp/i18n/eccezioni-i18n.json`, 48 voci, non nel bundle) e non più da `.claude/`; opzione `--rigoroso` (exit 1 anche per valori identici non motivati ed eccezioni rifiutate o non più valide), eseguita in CI nel job `frontend` prima di `npm ci`. Controllo i18n exit 0 con e senza `--rigoroso`; `prettier:check`, `lint`, build di produzione verdi. |
| 2026-12-13 | B4f | `claude/dreamy-hamilton-a5adm7` | in review | Spec `specs/B4f-management-info/` approvata (D1 opzione A, D2 e D3 come raccomandato). In prod `/management/info` resta pubblico ma non pubblica più `git` né `build` (`management.info.git.enabled` e `management.info.build.enabled` a `false` in `application-prod.yml`): risposta anonima da `{"display-ribbon-on-profiles":"dev","git":{…commit, describe, branch…},"build":{…},"activeProfiles":["prod"]}` a `{"display-ribbon-on-profiles":"dev","activeProfiles":["prod"]}`. Frontend invariato (`ProfileService` legge solo i due campi rimasti; versione della navbar fissata a compile-time). Test: `ProdManagementInfoIT` (contesto a fette, `management.info.*` letto da `application-prod.yml`, `git.properties`/`build-info.properties` di prova; fallisce con la configurazione di prima, AC3) e caso con la sola configurazione comune (dev: `git` e `build` presenti). Smoke test con un controllo nuovo (18 in tutto): verde sull'immagine `-Pprod` col compose di produzione, rosso sull'immagine di prima. Prova nel browser (Playwright): home da anonimo senza redirect né avvisi d'errore, nessun nastro, navbar `v0.0.1-SNAPSHOT`; menu admin come in B4d. Rischi residui (profili attivi e proprietà `info.*` pubblici, riattivazione con `MANAGEMENT_INFO_*_ENABLED`) in `sicurezza.md` §4; versione in esecuzione dal tag `sha-<7>` o dal digest (`deploy.md` §1.1). |
| 2026-12-13 | B4d | `claude/dreamy-hamilton-a5adm7` | ✅ mergiata | PR #33 mergiata dall'utente con il job `image` rosso solo per Trivy: CVE-2026-136270 (HIGH) nella glibc 2.39-0ubuntu8.12 dell'immagine base `eclipse-temurin:25-jre-noble` (digest `22979b66470f`), corretta da Ubuntu in 8.13 ma non ancora nell'immagine Temurin; rilancio senza effetto. Build, test, smoke e scenari server/cloud verdi. Aperto B2d2. |
| 2026-12-13 | B4d | `claude/dreamy-hamilton-a5adm7` | in review | Spec `specs/B4d-pagine-admin-prod/` approvata con D1–D6 (raccomandazioni dell'analista). In prod l'actuator espone anche `jhimetrics` (sola lettura, ADMIN); `env`/`configprops` mai, `loggers` e `threaddump` attivabili dal deploy con `MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE` (che sostituisce la lista), rischi in `sicurezza.md` §4 e §7. Frontend: `ManagementEndpointsService` legge la discovery `GET /management` solo per `ROLE_ADMIN`, una volta per account e senza avvisi se fallisce (`SKIP_ERROR_ALERT` nell'interceptor degli errori); menu *Amministrazione* e guard delle rotte `metrics`/`configuration`/`logs`/`docs` seguono gli endpoint esposti (rotte non disponibili → `/404`); Metrics chiama `threaddump` solo se esposto e altrimenti mostra `metrics.jvm.threads.unavailable`; *Show Stacktrace* diventato `<button>`; script inline di Swagger UI spostato in `swagger-ui/swagger-init.js`. Test: `ProdManagementExposureIT` (contesto a fette, esposizione letta da `application-prod.yml`, fallisce con la lista di prima), spec di servizio, guard, navbar, metrics, jvm-threads e modale; smoke test con 4 controlli nuovi (17 in tutto, verde in locale). `verify` verde (67 unitari, 129 IT), 319 test frontend. **Prova nel browser** (Playwright, immagine `-Pprod`, compose con Caddy e CSP `script-src 'self'`, admin di default): prima 3 voci con 404 (`jhimetrics`, `threaddump`, `env`, `configprops`, `loggers`), Metrics ferma su *Updating…* e 2 violazioni CSP (Swagger UI); dopo menu con Gestione utenti, Authority, Metrics, Health, Metrics completa senza richieste a `threaddump`, rotte digitate a mano → `/404`, nessuna violazione CSP né 404 dalle pagine admin. Con `loggers`, `threaddump`, `jhiopenapigroups` e profilo `api-docs` aggiunti dal deploy: voci Logs e API visibili, cambio di livello (204), Swagger UI caricato con la CSP stretta senza errori di `'unsafe-eval'`, *Try it out* autenticato (200), modale dei thread con *Show/Hide Stacktrace* funzionante. |
| 2026-12-08 | B4e | `claude/dreamy-hamilton-a5adm7` | in review | Fix piccoli del `coder`, provati nel browser (Playwright) sull'immagine di produzione con CSP `script-src 'self'`: errori in console da 21 a 10. **NG0951** (3 → 0): nei template di JHipster 9.4 mancavano i riferimenti `#email` (reset password, richiesta) e `#newPassword` (reset password, conclusione; query resa opzionale perché il campo sta sotto `@if`), con 3 test nuovi. **Link `href="javascript:void(0);"`** della navbar (8 violazioni CSP → 0): diventati `<button type="button">` con lo stesso aspetto (`navbar.scss`: `.nav-link`), raggiungibili da tastiera. **Versione "vunknown"**: non riprodotta con la build `-Pprod` (mostra `v0.0.1-SNAPSHOT`); usciva compilando il frontend senza `APP_VERSION`; ora la build ripiega sulla versione di `package.json` (decisione dell'utente). Restano, accettati dall'utente: i 10 **401 di `/api/account`** da anonimo (controllo standard di JHipster dello stato di login). Passano a **B4d**: il pulsante *Show Stacktrace* di `metrics-modal-threads.html` (stesso `javascript:`, scelta sull'aspetto) e gli script inline di `swagger-ui/index.html`. `eslint.config.ts` ignora anche `starters/*/target/` (javadoc generati che facevano fallire il lint in locale). Lint, 301 test, `webapp:build:prod` e `prettier:check` verdi. |
| 2026-12-08 | B4b | `claude/dreamy-hamilton-a5adm7` | ✅ release | PR #29 (publishing) e #30 (data nel CHANGELOG) mergiate; tag `starter-v0.1.0` su `43a42a0`. Run `starter-release` 48089814721: `checks` verde; primo tentativo di `publish` fermo alla firma **prima di qualsiasi caricamento** (`No pinentry`: mancava il segreto `GPG_PASSPHRASE` nell'environment), aggiunto dall'utente e rilanciato: firma, caricamento e stato `PUBLISHED` su Central (AC8), `verify-published` verde con consumer da `.m2` vuoto e senza `settings.xml` (AC9). AC10 (versione già pubblicata) verificato solo in locale e su `checks`, non con un tentativo reale. AC12: l'API di GitHub riconosce la licenza `Apache-2.0`. Ruleset `starter-tag-immutabili` trovato *Disabled*, poi attivato dall'utente. T9: pom a `0.1.1-SNAPSHOT`, sezione `Unreleased` nel CHANGELOG (AC13 sul run della PR). B5 sbloccato. |
| 2026-12-06 | B4b | `claude/dreamy-hamilton-a5adm7` | in review | Spec `specs/B4b-publishing-starter/` approvata con D1–D7: **Maven Central** al posto di GitHub Packages per lo starter (il consumer non configura repository né token), groupId `io.github.salvatorevallone.basewebapp` con package Java invariato, licenza **Apache-2.0** (`LICENSE` in radice), release solo dal tag `starter-vX.Y.Z` con la versione già nel pom, environment `maven-central` con l'utente come revisore e ruleset sui tag, CHANGELOG senza GitHub Release, sviluppatore senza email. Pom dello starter a `0.1.0` con metadati propri (non più quelli di Spring Boot), javadoc a ogni build, profilo `release` (GPG, `central-publishing-maven-plugin`, `central.skipUpload=true` per default). Script `release-check.sh`, `release-dry-run.sh` e `consumer-check.sh`; job `Starter AI/ML (prova della release)` in `ci.yml` senza segreti; workflow `starter-release.yml` (`checks`, `publish`, `verify-published` con attesa fino a 45 minuti, `dry-run`). Documentazione: README dello starter (§*Build, release e publishing* con la procedura per l'utente), `piattaforma-base.md` §1, §3, §4, `sicurezza.md` §5. Release reale (AC8–AC10) dopo il merge e le azioni dell'utente U2–U6; chiusura con T9. |
| 2026-12-06 | B2d1 | `claude/dreamy-hamilton-a5adm7` | in review | `dependabot.yml`: per `org.springframework.boot:*`, `tech.jhipster:*` (app e starter) e `generator-jhipster` solo patch; minor e major con un aggiornamento di JHipster (nuovo step **B6**, JHipster 9.5 con Spring Boot 4.2). Nata dalla PR #18 di Dependabot (starter 4.1.1 → 4.2.0), da chiudere senza merge. Triage delle prime PR di Dependabot: **#19** (31 minor/patch npm, Angular 22.3, typescript-eslint 8.74, prettier 3.10) portata qui, con 6 file riformattati da prettier 3.10/prettier-plugin-java 2.12 e la nuova regola `no-unsafe-class-instance-assignment` disattivata (26 punti nel codice generato da JHipster, da rivalutare in B6): lint, 298 test e build verdi con Node 24, `npm audit` completo 37 → 36, produzione 0; **#20, #23** (vitest 5) e **#21** (`@types/node` 26) da chiudere, major ora ignorate in `dependabot.yml`; **#22** (jsdom 31) verde, mergiabile. |
| 2026-12-06 | B2d | `claude/dreamy-hamilton-a5adm7` | ✅ mergiata (PR #17, squash) | Mergiata su `main` (commit `962b605`): `ci` e `security` verdi, immagine `sha-962b605` pubblicata e scansionata da `publish-scan` (Trivy 0, AC9). Dependabot attivo al primo giro (run `maven` dell'app fallito per un 429 di Maven Central). Chiave NVD in attivazione (U1). |
| 2026-12-06 | B2d | `claude/dreamy-hamilton-a5adm7` | in review (PR #17) | Spec `specs/B2d-vulnerabilita/` approvata con D1–D7. **dependency-check** 12.2.2 (versione e soglia CVSS 7 lette dal pom), cache del DB NVD dedicata e salvata solo fuori dalle PR, chiave `NVD_API_KEY` opzionale, riepilogo con esito tecnico distinto, permessi minimi in `security.yml` (solo CodeQL scrive nella scheda Security). **Trivy** sull'immagine con un'azione composita unica (`CRITICAL,HIGH`, `ignore-unfixed`): bloccante sulle PR con esito a fine job, informativo dopo la pubblicazione (`publish-scan`, solo amd64) e ogni lunedì (`image-scan.yml`); SARIF caricato nella scheda Security. Prova della soglia in CI su `eclipse-temurin` 21.0.1: exit 1, 8 HIGH (job temporaneo rimosso). **Trovato al primo run:** 14 vulnerabilità nell'immagine (4 CRITICAL Tomcat 11.0.24, 10 HIGH Jackson 2.21.5 e 3.1.5), corrette su decisione dell'utente portando Spring Boot da 4.1.1 a 4.1.3 (solo patch, scostamento da JHipster 9.4): Trivy 0, `verify` verde (120 IT). npm: cross-spawn 7.1.2, audit completo 38 → 37, produzione 0; override di tar 8 scartato (rompe i blueprint), motivazioni in `sicurezza.md` §6. jib 3.5.3, commons-text 1.15.0, Dependabot (maven, npm, github-actions). Primo run dell'immagine rosso per un 429 di Maven Central, rilanciato. dependency-check senza chiave NVD: errore tecnico (429 di NVD) su app e starter, numeri dopo U1. Revisione: approvata, 2 punti importanti (cache, permessi) corretti, minori corretti o documentati. Restano all'utente: U1 chiave NVD, U2 alert Dependabot, U3 chiusura dei 15 alert CodeQL, U4. |
| 2026-12-06 | B4 | `claude/dreamy-hamilton-a5adm7` | ✅ mergiata (PR #16, squash) | Chiusura di B4 mergiata su `main` (commit `b1d7d64`): entrambi i target verificati solo in CI, verifica reale in B4a. |
| 2026-12-05 | B4 | `claude/dreamy-hamilton-a5adm7` | in review | Chiusura di B4 senza deploy reale, su decisione dell'utente (D9: niente carta di credito per Oracle Cloud per ora). La verifica su istanza reale del server (T9, U2–U4, U6–U7) passa a **B4a** insieme a quella del cloud; B4a è 🔒 finché l'utente non decide sull'account. T10: `sicurezza.md` §4 (nota di verifica datata: cosa è verificato in CI, cosa no), §4.1 limite 2 (rate limit dietro proxy risolto in configurazione, limiti su IPv6 e cloud), §6 (TLS, segreti, forward headers); `piattaforma-base.md` §1, §4, §5; `deploy.md` con entrambi i percorsi marcati "verificato solo in CI". Regola aggiunta a §3.3: merge delle PR con "Squash and merge" per avere su `main` commit verificati. |
| 2026-12-05 | B4 (a) | `claude/dreamy-hamilton-a5adm7` | ✅ README (PR #15) | README mergiato (commit `e6508f4`). Dopo il merge la **pubblicazione su GHCR è riuscita**: `ghcr.io/salvatorevallone/basewebapp:sha-e6508f4` e `:main`, manifest con `linux/amd64` e `linux/arm64` (AC1); il pacchetto risponde senza credenziali, quindi è pubblico (U5). Il 403 del run precedente non si è ripresentato. Prossimo: parte (c), deploy reale del server. |
| 2026-12-05 | B4 (a) | `claude/dreamy-hamilton-a5adm7` | ✅ mergiata (PR #14) | Mergiata su `main` (commit `480d110`): `ci` verde. **Pubblicazione su GHCR fallita**: `jib:build` riceve 403 `DENIED` sul PUT del manifest di `ghcr.io/salvatorevallone/basewebapp`, con `GITHUB_TOKEN` che ha `packages: write`; causa da verificare sul lato del pacchetto (vedi registro successivo). README aggiornato su richiesta dell'utente: sezione in italiano su cosa la base aggiunge a JHipster, requisiti, avvio rapido, verifica prima di una PR, note su produzione (`app.yml` solo sviluppo, rilascio via immagine) e CI già configurata. |
| 2026-12-05 | B4 (a) | `claude/dreamy-hamilton-a5adm7` | in review | Spec `specs/B4-deploy-costo-zero/` approvata con D1–D8: due target con la stessa immagine (server: VM Oracle A1 + compose con Caddy e Postgres; cloud: Cloud Run + Neon), sottodominio gratuito per le prove, GHCR pubblico, rilascio manuale, niente SMTP, procedura per gli account di default, native fuori ambito (B4c), verifica reale del cloud in **B4a**. Parte (a), senza account: Jib multi-arch amd64+arm64; `forward-headers-strategy: native` in prod con `ForwardedHeadersIT` (429 per IP inoltrato, HSTS con `X-Forwarded-Proto`, header ignorati da proxy non fidati) ed elenco dei collaboratori di sicurezza condiviso in `SecurityConfigurationSlice`; compose di produzione con Caddy unico esposto, `.env.example` senza segreti, `smoke-test.sh` (CSP, HSTS, redirect, management, 429, spoofing di `X-Forwarded-For`, account di default); `image.yml` (scenari server e cloud sulle PR, shellcheck, pubblicazione su GHCR dopo `ci` verde su `main`); `smoke.yml` (`workflow_dispatch` contro un'istanza reale da un'altra rete); `docs/deploy.md` con i due percorsi. **Docker disponibile nella sessione cloud** (daemon da avviare): `verify` completo verde in locale (67 unitari, 120 IT), job della PR eseguito in locale verde (smoke 12/12, AC5, TLS verso Postgres 5/5), shellcheck e actionlint puliti via immagini Docker. Revisione: approvata, 3 punti importanti e 12 minori corretti (fra cui l'avvertenza IPv6 sul rate limit). **Trovato dalla prova in locale dell'utente** (AC11, browser): con la CSP di produzione `script-src 'self'` il CSS principale non veniva mai applicato (l'inlining del CSS critico di Angular lo carica con `media="print"` e lo attiva con uno script inline, bloccato) e lo script inline di JHipster sul caricamento lento era bloccato. Corretto disattivando `inlineCritical` in `angular.json` e spostando lo script in `content/js/loading-error.js`; lo smoke test ora controlla che `index.html` non abbia script inline né CSS in attesa di uno script. Le pagine Metrics, Configuration, Logs e API docs restano vuote in prod per l'hardening di B2 (endpoint actuator e OpenAPI non esposti). Resta per la parte (c): pubblicazione su GHCR dopo il merge, deploy reale del server (azioni dell'utente U2–U7), T9–T10. |
| 2026-12-05 | B3f | `claude/dreamy-hamilton-a5adm7` | ✅ mergiata (PR #13) | Mergiata su `main` (commit `b4b8e40`). Primo run `ci` su `main` rosso per un errore di rete passeggero (il Maven wrapper non ha scaricato Maven 3.9.16 da Maven Central, senza cache su `main`); rilanciato il job: verde, senza annotation di deprecazione. |
| 2026-12-05 | B3f | `claude/dreamy-hamilton-a5adm7` | in review | Action portate alle major correnti, verificate sui tag dei repository ufficiali (`git ls-remote`) e non a memoria: `checkout` v4→v7 (7.0.1), `setup-java` v4→v6 (6.3.0), `setup-node` v4→v7 (7.2.0), `upload-artifact` v4→v7 (7.0.2), tutte su runtime Node 24; `codeql-action` già a v4 (ultima 4.39.5). Note di rilascio controllate contro gli input usati: nessuna rottura (`checkout` v7 blocca solo `pull_request_target`/`workflow_run`, non usati; `setup-node` v6 attiva la cache automatica solo con `packageManager` in `package.json`, assente; `upload-artifact` mantiene `name`/`path`/`if-no-files-found` e `archive: true` di default). YAML valido e Prettier verde; l'assenza di avvisi di deprecazione si vede solo sul run della PR. |
| 2026-12-05 | B3e | `claude/dreamy-hamilton-a5adm7` | ✅ mergiata (PR #12) | Etichette i18n, eccezioni motivate e guardrail su commit e PR mergiati su `main` (commit `213afce`). |
| 2026-12-05 | B3e | `claude/dreamy-hamilton-a5adm7` | in review | Primo ciclo SDD completo: spec `specs/B3e-etichette/` dell'`analista`, approvata dall'utente con le decisioni D1–D4; `etichette` e `coder` in parallelo; `revisore` (approvato, solo punti minori). **Testi:** 3 chiavi mancanti in `it/user-management.json`, 15 testi italiani tradotti, `ratelimited` e 4 testi JHipster dall'imperativo alla forma impersonale, refusi "qusta" e "Sono stato aggiornati", 5 correzioni in `messages_it.properties` (imperativi nelle email, "E'", spazio iniziale, "attivato" vs *created*, firma). **Script:** file `eccezioni-i18n.json` di eccezioni motivate (le 2 percentuali della cache restano in inglese), con segnalazione di eccezioni non più valide o senza motivo; exit code invariato. Controllo i18n exit 0, `lint` e `prettier:check` verdi. Branch con nome imposto dall'ambiente cloud, non `B3e-…`. Nuovo step **B3e2** per i ~70 testi brevi. Guardrail scritti su richiesta dell'utente: autore e committer sempre l'utente (§3.2: i commit dello step erano partiti con autore "Claude", predefinito del cloud, e sono stati corretti prima del push), PR aperta sempre dall'utente anche con `gh` disponibile (§3.3), convenzione dei branch allineata alla pratica (§3.1), ambiente locale e cloud distinti (§2.3). |
| 2026-12-05 | B3d1 | `B3d1-prossimi-passi` | ✅ mergiata (PR #11) | Prossimi passi e procedura di ripresa mergiati su `main` (commit `b57ec01`). |
| 2026-12-01 | B3d1 | `B3d1-prossimi-passi` | in review | Chiusura della sessione: §2 riscritta per la ripresa in una sessione nuova — tabella aggiornata con gli step futuri già numerati (B3e etichette, B3f action CI, B4 deploy, B4b publishing dello starter, B5 archetype bloccato da B4b), backlog ordinato con motivo, modalità e criterio di fatto per ciascuno (§2.1), decisioni che spettano all'utente (§2.2), procedura di ripresa con i limiti dell'ambiente che hanno già causato errori (§2.3). |
| 2026-12-01 | B3d | `B3d-framework-neutrale` | ✅ mergiata (PR #10) | Base slegata da skin-lesion, mergiata su `main` (commit `4a68ec3`). |
| 2026-12-01 | B3d | `B3d-framework-neutrale` | in review | Base **slegata da skin-lesion**, su decisione dell'utente: il primo consumer sperimentato sarà un'altra applicazione. Rimossi la traccia `S0–S5` dalle roadmap, la sezione sul codice legacy di skin-lesion e i vincoli tecnici presi da `analisi-tecnica.md` (Flyway, descriptor YAML, posizionamento non-diagnostico). Resi generici i contenuti validi per qualunque consumer: `sicurezza.md` §7 da *Dati sanitari* a *Dati sensibili*; esempi di `convenzioni-api.md`, `guida-entita-jdl.md`, Javadoc di `@ApiV1`, README e test dello starter senza dominio dermatologico (`Invoice`/`/invoices`, task `image-classification`, etichette `cat`/`dog`, servizio `inference-service`). Il registro storico (§6) resta invariato: è un log. |
| 2026-12-01 | B3c | `B3c-setup-sdd` | ✅ mergiata (PR #9) | Setup SDD mergiato su `main` (commit `1ba02cc`). |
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

Riassunto operativo; il dettaglio è nei documenti indicati.

- **Migrazioni append-only**: mai modificare un changeset Liquibase già applicato; solo changeset nuovi.
- **Codice generato da JHipster**: si rigenera dal JDL (`guida-entita-jdl.md`); le modifiche a mano
  sono minime e dichiarate, perché vanno riconciliate a ogni rigenerazione.
- **Single source of truth = JDL** per le entità di dominio: niente entità, repository o REST scritti
  a mano quando JHipster li genera.
- **Isolamento per utente prima dell'AI sui dati degli utenti** (`sicurezza.md` §7).
- **Dati sensibili**: minimizzazione, niente segreti né PII nei log, cifratura dove serve, audit
  degli accessi (`sicurezza.md` §7).
- **Onestà nella verifica**: dichiarare sempre cosa è stato provato davvero e cosa no.

---

## 8. Cosa fa e cosa non fa Claude in questo workflow

> Dallo step B3c il lavoro si può dividere fra agenti specializzati (analista, coder, revisore,
> etichette) che seguono le spec in `specs/`: flusso, skill e proprietà dei file in
> [`.claude/README.md`](../.claude/README.md). Le regole di questa sezione valgono anche per loro.

**Fa:** crea branch, implementa, verifica, aggiorna la doc, fa i commit a nome dell'utente (§3.2),
fa push, prepara URL, titolo e descrizione della PR, si ferma.

**Non fa mai:** creare la PR, fare il merge su `main`, abilitare l'auto-merge.

**Non fa senza conferma esplicita dell'utente:** push forzati che riscrivono la
storia condivisa, eliminazione di branch remoti, modifiche a segreti/credenziali,
apertura di più step in parallelo.
