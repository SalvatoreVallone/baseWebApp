# B5 — Archetype/create-app: avvio ripetibile di un consumer

**Stato:** approvata (2026-12-19: D1–D10 come raccomandato; D5 con il job "Starter AI/ML (test)" che mantiene il nome e parte a ogni PR della base, perché è un check richiesto dal ruleset di main; nomi tools/create-app/, .basewebapp.json, docs/create-app.md approvati) · **Ambito:** framework · **Autore:** analista · **Data:** 2026-12-19

## Contesto e obiettivo

Roadmap: `piattaforma-base.md` §4 (riga B5: *JDL base + dipendenza starter AI/ML + convenzioni;
eventuale Angular lib*) e `sviluppo-autonomo.md` §2.1 punto 10 (*JDL iniziale, dipendenza dallo
starter, copia della `.claude` con l'indice adattato*). Il primo consumer reale, ristoWebApp, è nato
copiando la base a mano; B6 e B7 hanno mostrato che la base cambia ancora (JHipster 9.5, default
`ROLE_ADMIN`), e un consumer copiato a mano non ha una strada per riceverle.

Obiettivo: **un comando** che, da un checkout della base, produce in una cartella nuova una webapp
consumer con nome, package e immagine propri, che compila e passa tutte le verifiche della base senza
ritocchi; e **un secondo comando** che porta nel consumer le modifiche della base fra due versioni,
con un merge a 3 vie, come in B6.

Lavoro tutto nel repo della base (framework): il consumer riceve il risultato, non contribuisce
codice a questa spec.

## Fatti verificati (2026-12-19, sul branch allineato a `main` dopo la PR #42)

Regole di nome del generatore, lette in `node_modules/generator-jhipster` 9.5.0
(`dist/lib/utils/basename.js`, `dist/generators/project-name/application.js`,
`dist/generators/java/support/util.js`, `dist/generators/client/application.js`):

| Forma | Regola JHipster | Valore nella base | Dove compare (esempi) |
|-------|-----------------|-------------------|-----------------------|
| `baseName` | come in `.yo-rc.json` | `baseWebApp` | `application.yml` (`spring.application.name`, mittente mail), nome e utente del DB, `messages*.properties`, `app.jdl`, `index.html` |
| `frontendAppName` | `camelCase(baseName)` + `App` se non finisce già in `App` | `baseWebApp` | prefisso delle chiavi i18n delle entità (`baseWebApp.adminAuthority.*`, anche in `eccezioni-i18n.json`), eventi `baseWebApp.httpError` |
| `mainClass` | `upperFirst(camelCase(baseName))` + `App` se non finisce già in `App` | `BaseWebApp` | `BaseWebApp.java`, `start-class` del pom, `entrypoint.sh` di Jib |
| `capitalizedBaseName` | `upperFirst(baseName)` | `BaseWebApp` | `global.title`, `navbar.html`, `manifest.webapp`, `devcontainer.json` |
| `dasherizedBaseName` | `kebabCase(baseName)` | `base-web-app` | `artifactId` del pom |
| `humanizedBaseName` | `startCase(baseName)` | `Base Web App` | `<name>` del pom |
| `lowercaseBaseName` | `toLowerCase(baseName)` | `basewebapp` | immagine (`basewebapp:ci`, `ghcr.io/${OWNER,,}/basewebapp`), progetto compose `basewebapp-prod`, servizio Cloud Run in `deploy.md` |
| `packageName` | come in `.yo-rc.json` | `com.basewebapp` | 75 file Java in `src/main/java/com/basewebapp/`, test, `logback*.xml`, `junit-platform.properties`, `sonar-project.properties`, `groupId` del pom, livelli di log |

Nella base `baseName` finisce in `App`: per questo `frontendAppName` coincide con `baseName` e
`mainClass` con `capitalizedBaseName`. Per un nome senza il suffisso (es. `shop`) le forme si
separano (`shopApp`, `ShopApp`, `Shop`): vedi D4.

Altri fatti:

- Occorrenze nei file tracciati (623), escluso `specs/`: `basewebapp` 470, `baseWebApp` 137,
  `BaseWebApp` 16, `base-web-app` 13, `Base Web App` 8, `BASEWEBAPP` 1
  (`jhipster-control-center.yml`).
- **Da non rinominare**: le coordinate dello starter `io.github.salvatorevallone.basewebapp`
  (pom, workflow, README) e il suo package `com.basewebapp.platform.ai`, che contiene la stringa del
  package dell'app. Una sostituzione cieca di `com.basewebapp` o di `basewebapp` le romperebbe.
- Il pom dell'app **non** dipende dallo starter; lo usa solo `starters/consumer-check/`.
  Lo starter in sviluppo è `0.1.1-SNAPSHOT` con parent 4.2.1; su Maven Central c'è solo `0.1.0`
  (parent 4.1.3).
- Riferimenti allo starter nei workflow: job `starter-ai-ml` e `starter-ai-ml-release` di `ci.yml`,
  passo di dependency-check e passo *Build (starter AI/ML)* di CodeQL in `security.yml`, tutto
  `starter-release.yml`, blocco `directory: /starters/ai-ml-integration-starter` di `dependabot.yml`.
- Segreto JWT di sviluppo e test (`jwtSecretKey` di `.yo-rc.json`) ripetuto in
  `src/test/resources/config/application.yml`, `application-secret-samples.yml` e
  `jhipster-control-center.yml`. In produzione il segreto arriva solo da variabile d'ambiente (B4).
- Nessuna entità nella base (`"entities": []`, niente `.jhipster/`); `JdlEntityAuthorityTest` passa
  a vuoto. La matrice degli accessi (`AbstractApiAuthorizationMatrixIT` e i controller di test) sta
  in `src/test`: il consumer la eredita copiando il sorgente.
- Su `main` si fa *Squash and merge* (`sviluppo-autonomo.md` §3.3): la storia dei branch non arriva
  su `main`. È lo stesso motivo per cui B6 ha scartato `jhipster upgrade` (D1 di B6).
- `docs/sviluppo-autonomo.md` mescola il processo (§1, §3–§5, §7, §8, validi per ogni consumer) con
  lo stato della base (§2 roadmap, §6 registro). §2.3 *Ripresa* dice "prendere il primo step ⬜ di
  §2.1": copiato tale e quale, farebbe partire un agente del consumer sugli step della base.
- `.claude/README.md` §*Consumer*: il consumer copia la cartella e adatta solo `indice.md` e le
  *Convenzioni aggiunte* di `stile-codice`; "Lo step B5 (archetype) renderà la copia automatica".

## Opzioni e raccomandazione dell'analista

### D1 — Come nasce un consumer

| Opzione | Come | Pro | Contro |
|---------|------|-----|--------|
| **A** Repository template di GitHub | *Use this template* sulla base | Un click, nessun codice | Non rinomina nulla (package, nomi, immagine restano della base: andrebbe fatto a mano come per ristoWebApp); storia non condivisa, quindi nessuna strada di aggiornamento; legato all'interfaccia di GitHub |
| **B** Fork | Fork della base | Storia condivisa | GitHub non permette il fork di un proprio repository nello stesso account; il fork di un repo pubblico non può diventare privato; stessa rinomina manuale di A |
| **C** Script `create-app` | Script nella base che legge i file tracciati di un ref (`git archive`), esclude quelli della sola base, rinomina con le regole di JHipster, rigenera i segreti, scrive un manifest | Rinomina completa e verificabile; ripetibile e deterministico, quindi riusabile per gli aggiornamenti (D3); nessuna dipendenza da GitHub | Va mantenuto: ogni identificatore nuovo nella base deve essere coperto dalle regole (mitigato dal controllo dei residui in CI, R3) |
| **D** Maven archetype | `archetype:generate` da un archetype pubblicato | Strumento standard Maven | Copre bene solo Java: Angular, i18n, workflow e `.claude` diventano risorse Velocity, in conflitto con i `${...}` di YAML e TypeScript; una seconda copia del progetto da tenere allineata; nessuna strada di aggiornamento |
| **E** Blueprint JHipster | Le personalizzazioni della base (B1–B7) riscritte come template di un blueprint | Il consumer è "JHipster + blueprint", rigenerabile | Riscrivere come template EJS tutte le modifiche fatte sui file generati; i blueprint si rompono a ogni minor di JHipster (B6 ne sarebbe diventato due); sproporzionato per un solo consumer |
| **F** Generazione JHipster nuova + sovrapposizione | `jhipster` col nuovo `baseName`, poi si applica il diff "base meno generato" | Le forme del nome le calcola JHipster | Serve il generatore (rete, minuti) a ogni creazione; il diff delle personalizzazioni va comunque rinominato; non deterministico (`creationTimestamp`, segreti) |

**Raccomandazione: C.** È l'unica che rinomina tutto e che si può ripetere in modo identico, e la
ripetibilità è quello che rende possibile l'aggiornamento di D3. Scartate A e B perché lasciano la
rinomina a mano (il problema di oggi); D perché duplica il progetto in un formato che non regge il
frontend; E ed F perché costano molto di più e dipendono dagli interni del generatore. Un repository
template resta possibile *dopo*, come scorciatoia per creare il repo vuoto su GitHub: non è parte di B5.

### D2 — Linguaggio dello script

| Opzione | Pro | Contro |
|---------|-----|--------|
| **A** Node (`.mjs`, solo moduli di Node, nessuna dipendenza npm) | Node serve già (npm, `controlla-i18n.mjs`); JSON (`.yo-rc.json`, `package.json`, manifest) letti e scritti come oggetti; stesso comportamento su Linux, macOS e Windows; `node --test` per i test senza dipendenze; coperto da `npm run lint` | Più lungo di uno script sed per i casi banali |
| **B** Bash | Breve | `sed -i` diverso fra GNU e BSD (macchina dell'utente); file binari e permessi da gestire a mano; JSON fragile |

**Raccomandazione: A.** Scartata B per la portabilità: la macchina locale dell'utente non è la
sessione cloud (`sviluppo-autonomo.md` §2.3). Gli script restano in `tools/create-app/` della base e
**non** vengono copiati nel consumer.

**D2 rivista (2026-12-19, decisione dell'utente).** Gli script non hanno dipendenze npm proprie
(importano solo moduli di Node), ma per la formattazione usano il **Prettier della base**, dopo
`npm ci` nella base: con un nome più lungo di `baseWebApp` la rinomina porta alcune righe oltre
`printWidth` e il consumer non passerebbe `prettier:check` né `lint`. `create-app` controlla che
Prettier ci sia prima di creare la cartella (codice 2, nessun file), avvisa se la versione installata
differisce da quella del `package-lock.json` del ref, e se un passo successivo alla scrittura fallisce
riporta la cartella com'era.

### D3 — Come un consumer si aggiorna rispetto alla base

| Opzione | Come | Pro | Contro |
|---------|------|-----|--------|
| **A** Remote `upstream` + `git merge` | Il consumer nasce da un clone della base con la storia, più un commit di rinomina; poi `git merge upstream/main` | Strumento git standard | Serve la storia condivisa, e ogni PR di sincronizzazione nel consumer va mergiata con *merge commit*, non con lo squash di §3.3, altrimenti la base del merge resta indietro e i conflitti si ripetono (stesso difetto di `jhipster upgrade` in B6); la storia della base (e i suoi `specs/`, `starters/`) entra nel consumer |
| **B** Delta a 3 vie fra due consumer generati | `update-from-base` legge il manifest del consumer (ref della base e parametri), genera con `create-app` un consumer "vuoto" dal ref vecchio e uno dal ref nuovo, li committa in un repo temporaneo e applica il secondo con `git cherry-pick --no-commit` sul branch del consumer: base del merge = generato vecchio, nostro = consumer, loro = generato nuovo | Stessa tecnica di B6 (D1-B), già provata; compatibile con lo squash; nessuna storia estranea; il delta è già rinominato e già senza i file esclusi, quindi le modifiche a `starters/`, `specs/B*` o alla roadmap della base non arrivano mai nel consumer; conflitti solo sui file che il consumer ha cambiato | Richiede che `create-app` sia deterministico (stessi parametri e stesso ref → stessi file) e che il manifest resti nel consumer |
| **C** Cherry-pick manuale dei commit della base | Si riportano a mano i commit, rinominando | Nessuno strumento | Lento, a rischio di errori, ogni volta diverso |

**Raccomandazione: B.** Ognuno dei due lati si genera con il `create-app` **del proprio ref**, così
anche un cambiamento delle regole di rinomina arriva nel consumer come parte del delta. Lo script
non fa commit: lascia le modifiche (e gli eventuali conflitti) nel working tree, il consumer apre la
sua PR di aggiornamento con il flusso normale. Scartate A per l'incompatibilità con lo squash merge e
C perché non è una ricetta.

### D4 — Vincolo sul `baseName`

| Opzione | Effetto |
|---------|---------|
| **A** `baseName` obbligatoriamente in camelCase e con il suffisso `App` (es. `ristoWebApp`, `shopApp`) | Come nella base, `frontendAppName` = `baseName` e `mainClass` = `capitalizedBaseName`: ogni forma della tabella dei fatti corrisponde a **una sola** stringa, e la rinomina per token (`baseWebApp`, `BaseWebApp`, `base-web-app`, `Base Web App`, `basewebapp`, `BASEWEBAPP`) è senza ambiguità |
| **B** Qualunque `baseName` valido per JHipster | Le forme si separano: `BaseWebApp` va reso `ShopApp` nel nome della classe e `Shop` nel titolo, `baseWebApp` va reso `shop` nel nome del DB e `shopApp` nelle chiavi i18n. La rinomina deve conoscere il significato di ogni occorrenza (elenco di file e contesti da mantenere a ogni cambio della base) |

**Raccomandazione: A.** ristoWebApp rispetta già il vincolo. Un nome senza suffisso si può sempre
scrivere con il suffisso (`shopApp`); il titolo visibile resta modificabile dopo, in `global.json`.
Scartata B per il costo e il rischio di errori silenziosi (una chiave i18n rinominata nella forma
sbagliata non fa fallire la build).

### D5 — Parti della base che riguardano solo lo starter

| Opzione | Come |
|---------|------|
| **A** Separare nella base, escludere per file | I due job dello starter di `ci.yml` passano in un workflow nuovo `starter-ci.yml` (stessi nomi dei job, quindi stessi check richiesti); i due passi dello starter in `security.yml` prendono `if: hashFiles('starters/ai-ml-integration-starter/pom.xml') != ''` e nel consumer si saltano da soli; il blocco dello starter in `dependabot.yml` è delimitato da commenti marcatori che `create-app` rimuove. Nel consumer non arrivano `starter-ci.yml`, `starter-release.yml`, `starters/` |
| **B** Condizioni sul nome del repository | Ogni job e passo dello starter prende `if: github.repository == 'SalvatoreVallone/baseWebApp'`, nessun file escluso |
| **C** `create-app` modifica i YAML | Lo script toglie job e passi dai workflow |

**Raccomandazione: A.** Il consumer riceve `ci.yml` e `security.yml` identici a quelli della base
(salvo la rinomina), quindi gli aggiornamenti dei workflow arrivano senza conflitti. Scartata B
perché lascia nel consumer job morti con il nome del repo della base scritto dentro; scartata C
perché togliere blocchi da YAML con uno script è fragile. **Da verificare con l'utente**: se il
ruleset di `main` della base elenca i check per nome, lo spostamento dei job in un altro workflow
non li cambia, ma il primo run va controllato (§2.2: `required_status_checks` attiva).

### D6 — Documenti e file che descrivono la base

| Opzione | Come |
|---------|------|
| **A** Riscrittura mirata da parte di `create-app` | `docs/sviluppo-autonomo.md`: §2 (tabella, §2.1, §2.2) e §6 sostituiti da sezioni vuote del consumer con lo stesso numero, §2.3 *Ripresa* e il resto del processo copiati e rinominati. `README.md` sostituito da un README del consumer (nome, avvio, rimando alla base e a `docs/create-app.md`). `docs/piattaforma-base.md` copiato **senza** rinomina (descrive il framework). `indice.md` della skill `leggi-docs` con la sezione *Consumer* pronta da compilare. Poiché la riscrittura è nello script, vale su entrambi i lati del delta di D3: le modifiche della base a §2 e §6 non producono mai conflitti nel consumer |
| **B** Dividere `sviluppo-autonomo.md` nella base | Processo in un documento nuovo, roadmap della base nell'attuale | Più pulito, ma cambia i riferimenti `§3.1`, `§4`, `§5` citati da agenti, skill e spec chiuse |
| **C** Copia letterale, roadmap del consumer in un altro file | Nessuna riscrittura, ma §2.3 manda gli agenti del consumer sugli step della base |

**Raccomandazione: A.** Scartata B per il numero di riferimenti da cambiare, C per il rischio
concreto descritto nei fatti. Regola generale della rinomina, per area:

| Area | Rinomina |
|------|----------|
| Codice, configurazione, workflow, `docs/` del framework (`convenzioni-api`, `sicurezza`, `guida-entita-jdl`, `deploy`), i18n | completa (tutte le forme), salvo i token protetti |
| `.claude/**`, `docs/piattaforma-base.md` | solo package e percorso Java (`com.basewebapp` → package nuovo, `com/basewebapp` → cartella nuova), salvo i token protetti: la parola *baseWebApp* lì indica il framework |
| Token protetti, ovunque | `io.github.salvatorevallone.basewebapp`, `com.basewebapp.platform.ai`, URL del repository della base dove si parla della base |

### D7 — Dipendenza dallo starter AI/ML

| Opzione | Come | Effetto |
|---------|------|---------|
| **A** Solo nel consumer | `create-app` aggiunge la dipendenza al pom del consumer | La base resta senza starter; la versione si aggiorna nel consumer a mano, e la riga aggiunta dallo script è un punto di conflitto a ogni modifica del pom |
| **B** Nella base | Il pom della base dichiara `io.github.salvatorevallone.basewebapp:ai-ml-integration-starter:0.1.0` e `application-prod.yml` imposta `platform.ai.mock.enabled: false`; il consumer la riceve con la copia | La base diventa il primo consumer del proprio starter (integrazione provata a ogni PR, Dependabot ne propone le versioni nuove), e un aumento di versione arriva ai consumer con il delta di D3; nessuna trasformazione del pom; nell'immagine della base entra lo starter (poche classi, nessun endpoint, nessuna regola nuova nella matrice) |
| **C** Opzionale con un flag | `--senza-ai` per non metterla | Due varianti da verificare |

**Raccomandazione: B**, con la `0.1.0` di Maven Central (compilata con Spring Boot 4.1.3, ma le
versioni delle dipendenze le decide il BOM 4.2.1 dell'app: AC12 lo verifica). Rilasciare la `0.1.1`
con parent 4.2.1 resta una decisione separata (README dello starter, *Versioni*). Scartata A per il
punto di conflitto permanente nel pom; C per la verifica doppia senza un caso d'uso.

### D8 — Verifica di `create-app` nella CI della base

| Opzione | Costo | Cosa intercetta |
|---------|-------|-----------------|
| **A** Verifica completa a ogni PR | ~20–25 min in più per PR (verify con Testcontainers, frontend, immagine, smoke) | Tutto, sempre |
| **B** Job leggero a ogni PR + workflow completo `create-app.yml` su `workflow_dispatch`, settimanale e sulle PR che toccano `tools/create-app/**` | ~3–4 min per PR | A ogni PR: generazione, controllo dei residui, test dello script, compilazione e test unitari del consumer, i18n `--rigoroso`, lint. Il resto settimanale o quando cambia lo script |
| **C** Solo la verifica locale dello step | Nessuno | Niente dopo il merge: il primo identificatore nuovo nella base rompe `create-app` in silenzio |

**Raccomandazione: B**, con il job leggero fra i check richiesti di `main` (azione dell'utente) e il
workflow completo non richiesto. Scartate A per il tempo su ogni PR, C perché la base cambia spesso
(R3).

### D9 — `LICENSE` della base nel consumer

| Opzione | Effetto |
|---------|---------|
| **A** Copiata | Il consumer si dichiara Apache-2.0 anche se privato o proprietario |
| **B** Esclusa, con una riga nel README del consumer: "deriva da baseWebApp, Apache-2.0" | Il consumer sceglie la propria licenza; l'attribuzione resta |
| **C** Flag `--licenza <file>` | Più opzioni da verificare |

**Raccomandazione: B.** È una scelta dell'utente (titolare di base e consumer): vedi *Domande aperte*.

### D10 — Agganciare un consumer esistente (ristoWebApp)

| Opzione | Effetto |
|---------|---------|
| **A** Procedura documentata in `docs/create-app.md`: scrivere a mano il manifest con il commit della base da cui il consumer è stato copiato e i suoi parametri, poi `update-from-base --genera-vecchio-con <ref>` (il ref vecchio non ha ancora `create-app`: si usa lo script del ref nuovo anche per il lato vecchio). Il primo delta sarà più grande (anche le differenze di rinomina fatte a mano) | Una strada per ristoWebApp senza codice dedicato |
| **B** Fuori ambito | ristoWebApp resta copiato a mano |

**Raccomandazione: A.** La prova su ristoWebApp la fa l'utente nel suo repository (non è
raggiungibile da qui); in B5 si verifica l'opzione `--genera-vecchio-con` su un consumer di prova.

## Requisiti

- R1 — `node tools/create-app/create-app.mjs --base-name <nome> --package <package> --repo <owner>/<repo> [--ref <ref>] <cartella>`
  crea il consumer in una cartella nuova o vuota, partendo dai **file tracciati** del ref indicato
  (default `HEAD`) letti con `git archive`: i file non committati della base non entrano mai.
- R2 — Validazione prima di scrivere: `baseName` in camelCase con suffisso `App` (D4) e valido per
  JHipster (lettera iniziale, solo lettere e cifre), diverso da `baseWebApp`; package Java valido
  (segmenti minuscoli), diverso da `com.basewebapp` e non sotto `com.basewebapp`; `--repo` nella forma
  `owner/nome`; cartella inesistente o vuota. Un errore termina con codice ≠ 0 e un messaggio che
  nomina il parametro, senza creare file.
- R3 — Rinomina secondo la tabella dei fatti e le aree di D6, con i token protetti mascherati prima
  delle sostituzioni; i file Java e di test spostati nella cartella del package nuovo; file binari
  copiati senza toccarne il contenuto; permessi di esecuzione conservati (`mvnw`, `npmw`,
  `.husky/pre-commit`, `src/main/docker/jib/entrypoint.sh`, `src/main/docker/prod/smoke-test.sh`).
- R4 — Esclusioni (D5, D6, D9): `starters/`, `tools/create-app/`, `specs/` tranne `specs/README.md`,
  `.github/workflows/starter-ci.yml`, `.github/workflows/starter-release.yml`, il blocco marcato dello
  starter in `dependabot.yml`, `LICENSE` (se D9-B). Regole, forme, esclusioni, aree e token protetti
  stanno in un file dati (`tools/create-app/regole.json`), non sparsi nel codice.
- R5 — Segreti: un `jwtSecretKey` nuovo (casuale, base64 di 64 byte come quello di JHipster) in
  `.yo-rc.json` e in tutti i file che oggi ripetono quello della base; nessun valore della base resta
  nel consumer. `creationTimestamp` invariato.
- R6 — Manifest `.basewebapp.json` nel consumer: URL del repository della base, commit esatto del ref
  usato, versione delle regole, `baseName`, `packageName`, `repo`. Nessun segreto nel manifest (quello
  JWT si rilegge da `.yo-rc.json` del consumer).
- R7 — Determinismo: stessi parametri, stesso ref e stesso segreto JWT (`--da-consumer <cartella>`,
  che legge manifest e `.yo-rc.json` di un consumer esistente) producono alberi identici byte per byte.
- R8 — Riscritture di D6: stub di §2 e §6 in `sviluppo-autonomo.md`, `README.md` del consumer,
  sezione *Consumer* di `indice.md` pronta da compilare, `entities.jdl` con solo commenti che
  rimandano a `guida-entita-jdl.md` §2 e all'obbligo di `@EntityAuthority(ROLE_ADMIN)`.
- R9 — Controllo dei residui (`create-app.mjs --verifica-residui <cartella>`): elenca ogni
  occorrenza, senza distinzione di maiuscole, di `basewebapp`, `base-web-app`, `base web app` fuori
  dai token protetti e dalle aree a rinomina parziale, ed esce con codice ≠ 0 se ce n'è almeno una.
  `create-app` lo esegue alla fine di ogni creazione.
- R10 — `git init -b main` nella cartella del consumer, **senza commit** (autore e firma sono
  dell'utente, `sviluppo-autonomo.md` §3.2), e stampa i passi successivi, gli stessi elencati in `docs/create-app.md`.
- R11 — `node tools/create-app/update-from-base.mjs --consumer <cartella> --to <ref> [--genera-vecchio-con <ref>]`
  applica il delta di D3-B: rifiuta un working tree del consumer non pulito; non fa commit; aggiorna il
  commit della base nel manifest; stampa l'elenco dei file in conflitto ed esce con codice 1 se ce ne
  sono, 0 se il delta si applica pulito; i repository temporanei vengono cancellati in ogni caso.
- R12 — Workflow della base secondo D5-A; job leggero e workflow completo secondo D8-B.
- R13 — Starter nella base secondo D7-B.
- R14 — Documentazione: `docs/create-app.md` (prerequisiti, creare, cosa si rinomina e cosa si
  esclude, azioni dell'utente dopo la creazione, aggiornare, agganciare un consumer esistente), riga
  in `indice.md`, §*Consumer* di `.claude/README.md` aggiornata, `piattaforma-base.md` §5 e roadmap.

## Fuori ambito

- Creare il repository GitHub del consumer, il ruleset, l'environment, la visibilità del pacchetto
  GHCR, i segreti di deploy: azioni dell'utente, elencate in `docs/create-app.md`.
- Lingue diverse da `en` e `it`: il consumer le aggiunge dopo con `jhipster languages`.
- Entità di dominio del consumer e loro rigenerazione dopo un aggiornamento di JHipster nella base
  (documentata come passo del consumer, non automatizzata).
- Angular library condivisa (`platform-ui`): nessun componente condiviso emerso.
- Release `0.1.1` dello starter; blueprint JHipster; repository template.
- Aggiornare davvero ristoWebApp: lo fa l'utente nel suo repository con la procedura di D10.

## Criteri di accettazione

Nei criteri, "consumer di prova" è quello creato con
`--base-name shopOnlineApp --package it.example.shop --repo acme/shop-online` in una cartella
temporanea, dal commit del branch dello step.

- **AC1 — Creazione.** Dato un checkout della base, quando si esegue `create-app` con i parametri
  del consumer di prova, allora termina con codice 0, la cartella è un repository git su `main`
  senza commit, contiene `.basewebapp.json` con il commit della base usato e i parametri, il codice
  sta in `src/main/java/it/example/shop/` e `src/test/java/it/example/shop/`, la classe principale è
  `ShopOnlineApp`, e `mvnw`, `npmw`, `.husky/pre-commit`, `entrypoint.sh`, `smoke-test.sh` sono
  eseguibili.
- **AC2 — Validazione.** Dato `--base-name shop` (senza suffisso), `--base-name baseWebApp`,
  `--package com.basewebapp.shop`, `--package It.Example`, `--repo acme` o una cartella non vuota,
  quando si esegue `create-app`, allora esce con codice ≠ 0, il messaggio nomina il parametro
  sbagliato e la cartella di destinazione non viene creata o resta com'era.
- **AC3 — Rinomina e residui.** Dato il consumer di prova, allora `--verifica-residui` esce con
  codice 0; `.yo-rc.json` ha `baseName` `shopOnlineApp` e `packageName` `it.example.shop`; il pom ha
  `groupId` `it.example.shop`, `artifactId` `shop-online-app`, `<name>` `Shop Online App`,
  `start-class` `it.example.shop.ShopOnlineApp`; `global.title` vale `ShopOnlineApp` in `en` e `it`;
  le chiavi i18n delle entità iniziano con `shopOnlineApp.`; `image.yml` pubblica
  `ghcr.io/${OWNER,,}/shoponlineapp`; il DB di sviluppo si chiama `shopOnlineApp`; le coordinate
  `io.github.salvatorevallone.basewebapp:ai-ml-integration-starter` sono intatte.
- **AC4 — Residuo intercettato.** Dato un consumer di prova in cui si aggiunge a mano un file con la
  stringa `basewebapp`, quando si esegue `--verifica-residui`, allora esce con codice ≠ 0 e stampa
  file e riga.
- **AC5 — Esclusioni e riscritture.** Dato il consumer di prova, allora non esistono `starters/`,
  `tools/create-app/`, `specs/B*`, `starter-ci.yml`, `starter-release.yml`, `LICENSE` (se D9-B), e
  `dependabot.yml` non nomina `starters/`; esistono `.claude/` (con `com.basewebapp` sostituito solo
  nei package Java), `specs/README.md`, `entities.jdl`, i quattro documenti del framework rinominati e
  `docs/piattaforma-base.md` con la parola *baseWebApp* intatta; `sviluppo-autonomo.md` ha §2 e §6
  vuoti con gli stessi titoli e §1, §2.3, §3–§5, §7, §8 uguali a quelli della base rinominati;
  `README.md` è quello del consumer.
- **AC6 — Segreti.** Dato il consumer di prova, allora il `jwtSecretKey` di `.yo-rc.json` è diverso
  da quello della base, decodificato è lungo 64 byte, ed è lo stesso in tutti i file che nella base
  ripetevano il segreto della base; il segreto della base non compare in nessun file; il manifest non
  contiene segreti. Due creazioni senza `--da-consumer` producono segreti diversi.
- **AC7 — Determinismo.** Dato il consumer di prova, quando lo si ricrea in un'altra cartella con
  `--da-consumer <consumer di prova>` dallo stesso commit, allora `diff -r` fra le due cartelle
  (esclusa `.git/`) è vuoto.
- **AC8 — Backend.** Dato il consumer di prova, quando si esegue
  `./mvnw -ntp -Dskip.installnodenpm -Dskip.npm verify` (con Docker), allora è verde, compresi
  `TechnicalStructureTest`, `ApiAuthorizationMatrixIT`, `ApiAuthorizationMatrixSelfTestIT`,
  `JdlEntityAuthorityTest`; anche `./mvnw -ntp checkstyle:check` è verde.
- **AC9 — Frontend e i18n.** Dato il consumer di prova dopo `npm ci`, quando si eseguono
  `npm run lint`, `npm run prettier:check`, `npm test`, `npm run webapp:build:prod` e
  `node .claude/skills/etichette-i18n/controlla-i18n.mjs --rigoroso`, allora sono tutti verdi.
- **AC10 — Prima entità con il default di B7.** Dato il consumer di prova, quando si importa il JDL
  di esempio di `guida-entita-jdl.md` §2 (`Customer`, `Invoice` con `@EntityAuthority(ROLE_ADMIN)`)
  con `jhipster jdl … --force --skip-install --no-insight` e si esegue `verify`, allora è verde,
  compresi `CustomerResourceIT` e `InvoiceResourceIT`, e la matrice degli accessi copre
  `/api/customers/**` con esito admin-only senza eccezioni dichiarate. Tolta l'annotazione da
  `Invoice`, `JdlEntityAuthorityTest` fallisce nominando `Invoice`.
- **AC11 — Avvio in Docker.** Dato il consumer di prova, quando si costruisce l'immagine con Jib
  (`<lowercaseBaseName>:ci`, come `image.yml`) e la si avvia con il profilo `prod` e un Postgres,
  allora `src/main/docker/prod/smoke-test.sh` passa, e la pagina servita ha titolo `shopOnlineApp`.
- **AC12 — Starter.** Data la base con la dipendenza di D7-B, quando si esegue `verify` della base e
  del consumer di prova, allora il contesto contiene un `InferenceProviderRegistry`; con il profilo
  `prod` il provider mock non è registrato (`platform.ai.mock.enabled: false`) e l'app parte comunque
  (AC11); la matrice degli accessi della base resta verde senza eccezioni nuove.
- **AC13 — Workflow.** Dato il consumer di prova, allora `actionlint` sui suoi workflow non segnala
  errori, nessun job di `ci.yml` nomina `starters/`, i due passi dello starter di `security.yml` hanno
  la condizione `hashFiles` di D5-A. Nella base, il run della PR mostra i job `Starter AI/ML (test)` e
  `Starter AI/ML (prova della release)` verdi da `starter-ci.yml`.
- **AC14 — Aggiornamento pulito e con conflitto.** Dato un consumer di prova creato da un commit `X`
  di un clone temporaneo della base, con una modifica locale committata in un file `F1` e una in un
  file `F2`, e un commit `Y` della base che modifica `F2` nelle stesse righe e un file `F3` non toccato
  dal consumer, quando si esegue `update-from-base --to Y`, allora `F3` contiene la modifica della base
  già rinominata, `F1` resta come nel consumer, `F2` ha i marcatori di conflitto, il manifest punta a
  `Y`, non c'è un commit nuovo, l'uscita è 1 ed elenca `F2`. Con soli cambiamenti non in conflitto
  l'uscita è 0.
- **AC15 — Aggiornamento senza contenuti della base.** Dato lo scenario di AC14, quando `Y` modifica
  anche un file di `starters/`, uno di `specs/B*` e la §2 di `sviluppo-autonomo.md`, allora nessuna di
  queste modifiche compare nel working tree del consumer. Dato un working tree del consumer non pulito,
  `update-from-base` esce con codice ≠ 0 senza toccare nulla.
- **AC16 — Aggancio di un consumer copiato a mano.** Dato un consumer di prova a cui si toglie il
  manifest e se ne scrive uno a mano secondo `docs/create-app.md`, quando si esegue `update-from-base
  --to Y --genera-vecchio-con Y`, allora il delta si applica con lo stesso comportamento di AC14.
- **AC17 — Test dello script e lint.** Quando si eseguono `node --test tools/create-app/*.test.mjs` e
  `npm run lint` nella base, allora sono verdi; i test coprono almeno AC2, AC4, AC6, AC7, AC14, AC15.
- **AC18 — CI della base.** Nel run della PR dello step, il job leggero di `create-app` in `ci.yml`
  e il workflow completo `create-app.yml` (attivato dal filtro sui percorsi di `tools/create-app/**`)
  sono verdi; il workflow completo esegue AC8–AC11 sul consumer di prova.
- **AC19 — Documentazione.** `docs/create-app.md` esiste con le sezioni di R14 e l'elenco delle
  azioni dell'utente dopo la creazione; `indice.md` ha la riga del documento; `.claude/README.md`
  §*Consumer* descrive `create-app` e `update-from-base` e non dice più "B5 renderà la copia
  automatica"; `bash .claude/skills/leggi-docs/sezione.sh docs/create-app.md` mostra le sezioni.

## Impatti

| Area | Impatto | Riferimento |
|------|---------|-------------|
| API (`/api/v1`, errori RFC 7807) | Nessun endpoint nuovo. Lo starter (D7-B) non espone endpoint: matrice degli accessi invariata (AC12) | `docs/convenzioni-api.md` |
| Modello dati / JDL | Nessuna entità nella base. Il consumer riceve `app.jdl` rinominato e `entities.jdl` di soli commenti; AC10 prova la prima entità con `@EntityAuthority(ROLE_ADMIN)` | `docs/guida-entita-jdl.md` §2–§3 |
| Sicurezza (accessi, log, dati sensibili) | Segreto JWT rigenerato per ogni consumer, nessun segreto nel manifest; default `ROLE_ADMIN` e matrice ereditati; workflow di sicurezza (dependency-check, CodeQL, Trivy) attivi nel consumer senza le parti dello starter; il README del consumer ricorda `sicurezza.md` §7 per i dati sensibili e la visibilità del pacchetto GHCR (pubblico per default, `deploy.md` §1). Lo starter nell'immagine della base va coperto dalla scansione Trivy (AC18 via `image.yml`) | `docs/sicurezza.md` §5, §7, §8 |
| Frontend | Nessun cambio nella base; nel consumer titolo, manifest, prefisso delle chiavi ed eventi rinominati | |
| Starter AI/ML | La base dichiara la `0.1.0` (D7-B) e spegne il mock in `prod`; job dello starter spostati in `starter-ci.yml` (D5-A) | README dello starter, *Uso*, *Configurazione* |
| CI | Job leggero in `ci.yml`, workflow nuovo `create-app.yml`, workflow nuovo `starter-ci.yml`, condizioni in `security.yml`, marcatori in `dependabot.yml`. Possibile aggiornamento dei check richiesti del ruleset (utente) | `sviluppo-autonomo.md` §2.2 |
| Agenti e skill | `.claude/README.md` §*Consumer*, `leggi-docs/indice.md` (riga nuova). Come per B7 T10, toccare `.claude/` va confermato dall'utente prima (T11) | `.claude/README.md` |

## Testi e chiavi i18n

Nessuna chiave nuova né testo nuovo nella base: lo step non tocca l'interfaccia. Nel consumer i
valori che contengono il nome (`global.title`, `messages*.properties`, chiavi `<frontendAppName>.*`
ed `eccezioni-i18n.json`) sono prodotti dalla rinomina meccanica e verificati da AC3 e AC9. Nessun
task per l'agente `etichette`.

## Rischi e decisioni

- **R-1 Token protetti.** La stringa del package dell'app è contenuta nel package dello starter e
  nelle sue coordinate. Mitigazione: mascheramento prima delle sostituzioni, AC3 (coordinate intatte)
  e AC12 (il consumer risolve lo starter).
- **R-2 Forme del nome.** Risolto da D4-A; se l'utente sceglie D4-B la spec va rivista (regole per
  contesto, più test).
- **R-3 Identificatori nuovi nella base.** Ogni step futuro può introdurre una stringa con il nome
  della base (un file nuovo, un workflow). Mitigazione: il job leggero di D8-B fallisce sulla PR che la
  introduce, con file e riga (AC4); la Definition of Done non cambia.
- **R-4 Conflitti ricorrenti negli aggiornamenti.** `package-lock.json`, `.yo-rc.json` (elenco
  `entities`), `master.xml` di Liquibase e i file di framework che un consumer modifica. Mitigazione:
  `docs/create-app.md` indica come risolverli (lock rigenerato con `npm install`, `entities` del
  consumer conservato, changelog in coda); il consumer estende con i punti previsti
  (`ApiAuthorizationCustomizer`, `@ApiV1`) invece di modificare i file di framework.
- **R-5 Aggiornamento di JHipster nella base.** Il delta porta i file generici, non rigenera le
  entità del consumer. Il consumer rigenera le proprie entità con la nuova versione: passo documentato,
  fuori ambito.
- **R-6 Determinismo fra versioni dello script.** D3-B usa lo script di ciascun ref: un consumer
  creato prima di B5 non ha un "lato vecchio" generabile, da cui `--genera-vecchio-con` (D10).
  Ordinamento dei file, fine riga (`.gitattributes`) e permessi vanno fissati, altrimenti AC7 fallisce.
- **R-7 Starter `0.1.0` su Spring Boot 4.2.1.** Compilato con 4.1.3; il BOM dell'app sceglie le
  versioni delle dipendenze. AC12 e il verify del consumer lo verificano; se fallisse, D7 si sposta
  sulla release `0.1.1` (decisione dell'utente).
- **R-8 Tempo di CI.** D8-B limita a pochi minuti per PR il costo fisso; il workflow completo gira
  solo quando serve.
- **R-9 Sessione e macchina locale.** La verifica completa (AC8, AC10, AC11) richiede Docker: in
  sessione cloud col daemon avviato, sulla macchina dell'utente solo in CI (skill `verifica`).
- **R-10 Lavoro non verificabile da qui.** Creazione di un repository consumer reale su GitHub, primo
  run dei suoi workflow, pubblicazione su GHCR del consumer, aggancio di ristoWebApp: restano
  all'utente, con la checklist di `docs/create-app.md`.

## Domande aperte

- [ ] **D1** strategia di creazione: script `create-app` (raccomandata C)?
- [ ] **D2** Node senza dipendenze (raccomandata A)?
- [ ] **D3** aggiornamento con delta a 3 vie fra due consumer generati, come in B6 (raccomandata B)?
- [ ] **D4** `baseName` obbligatoriamente con suffisso `App` (raccomandata A)?
- [ ] **D5** job dello starter in `starter-ci.yml`, condizioni `hashFiles` in `security.yml`,
      marcatori in `dependabot.yml` (raccomandata A)? Il ruleset di `main` elenca i check per nome?
- [ ] **D6** riscrittura mirata di `sviluppo-autonomo.md` §2/§6 e del README, `piattaforma-base.md`
      senza rinomina (raccomandata A)?
- [ ] **D7** dipendenza dallo starter `0.1.0` nella base, con il mock spento in `prod`
      (raccomandata B)?
- [ ] **D8** job leggero a ogni PR (da rendere check richiesto) e workflow completo settimanale, manuale
      e sulle modifiche allo script (raccomandata B)?
- [ ] **D9** licenza del consumer: `LICENSE` esclusa con attribuzione nel README (raccomandata B), o
      copiata?
- [ ] **D10** procedura di aggancio per consumer copiati a mano come ristoWebApp (raccomandata A)?
- [ ] Nomi: `tools/create-app/`, `.basewebapp.json`, `docs/create-app.md` vanno bene?
