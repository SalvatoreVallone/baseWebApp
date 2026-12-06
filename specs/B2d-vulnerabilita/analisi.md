# B2d — Verifica delle vulnerabilità

**Stato:** approvata · **Ambito:** framework · **Autore:** analista · **Data:** 2026-12-06

## Contesto e obiettivo

Riga B2d di `docs/sviluppo-autonomo.md` §2 ("dependency-check backend funzionante, npm audit
high/critical, scansione dell'immagine, alert CodeQL e Dependabot"). Le scansioni introdotte in B2 e
B2c esistono sulla carta, ma oggi **non danno una fotografia affidabile**: le dipendenze Java non
vengono scansionate, l'audit completo del frontend ha High/Critical aperte senza triage, l'immagine
pubblicata su GHCR non è scansionata e gli alert su GitHub non sono gestiti. Il gate DoD
"`npm audit` e dependency-check senza High/Critical nuove" (`docs/sicurezza.md` §8,
`docs/sviluppo-autonomo.md` §4) non è quindi verificabile per la metà backend.

Obiettivo: ogni superficie (dipendenze Java dell'app e dello starter, dipendenze npm di produzione e
di sviluppo, immagine Docker) ha una scansione che **completa**, produce un report e ha una regola
chiara (bloccante o informativa); le High/Critical correggibili sono corrette, le altre motivate per
iscritto con data.

### Stato reale trovato (2026-12-06)

**1. dependency-check (backend) — non funziona.** Ultimo run `security` su `main` (commit
`e6508f4`, letto dalla sessione principale): job *annullato*, con `NvdApiException: NVD Returned
Status Code: 522`, "Failed to process CVE-2026-6785/6786", `DatabaseException ... Value too long for
column "URL CHARACTER VARYING(1000)"`, "Unable to update 1 or more Cached Web DataSource".
Configurazione attuale, letta nei file:

| Elemento | Valore | Problema |
|----------|--------|----------|
| Plugin (`pom.xml`, profilo `security`) | `dependency-check-maven` **12.1.9** (2025-11-11) | La colonna URL troppo corta è un **bug noto, corretto in 12.2.2** (2026-05-03): "fix(db): widen reference URL column to handle long Mozilla CVE URLs (#8467)", con aggiornamento dello schema del DB. 12.2.2 corregge anche errori di parsing dei timestamp NVD (#8427). Ultima versione: **13.0.0** (Maven Central, ~2026-08); le sue note sono solo sulla pagina *Releases* di GitHub, **non raggiungibile da questo ambiente** (403): da leggere prima di adottarla. Baseline Java del plugin invariata (release 11) fra 12.2.2 e 13.0.0 |
| Starter (`security.yml`) | `org.owasp:dependency-check-maven:12.1.9:check` scritto a mano nel comando | Seconda versione da tenere allineata a mano |
| Chiave NVD | `-DnvdApiKey=${{ secrets.NVD_API_KEY }}` | Il segreto **non esiste ancora** (D1, lo crea l'utente: U1). Senza chiave il download iniziale dell'NVD è molto lento e soggetto a rate limit |
| Cache del DB NVD | Nessuna cache dedicata: solo `cache: maven` di `setup-java` | Il DB sta sotto `~/.m2/repository/org/owasp/dependency-check-data/`, ma la cache di `setup-java` ha chiave sull'hash dei `pom.xml` ed è **condivisa con `ci.yml`**: con ogni probabilità la salva per prima `ci` (senza DB), il job di sicurezza la trova già presente e non la risalva mai. Risultato: il DB viene riscaricato da zero a ogni run. Ipotesi da confermare nel log ("Cache restored", assenza di "Cache saved") |
| Timeout | Nessun `timeout-minutes` | Default 6 h. La causa esatta dell'annullamento (concurrency `cancel-in-progress` su un push successivo o annullamento manuale) non è leggibile da qui |
| Esito | `continue-on-error: true`, `failBuildOnCVSS 8` | Il job non è mai rosso: un fallimento tecnico e un CVSS ≥ 8 sono indistinguibili dall'esterno |

L'errore 522 è lato NVD (timeout dell'origine dietro Cloudflare): non si corregge, si assorbe con
cache, chiave API e un job che termina con esito leggibile.

**2. `npm audit` — misurato in questo ambiente** (Node 22.23.5, npm 10.9.9, `node_modules`
installato):

- `npm audit --omit=dev` → **0 vulnerabilità** (gate di produzione verde).
- `npm audit` completo → **38: 32 moderate, 3 high, 3 critical**. Le High/Critical:

| Pacchetto | Sev. | Arriva da | Fix | Rischio reale |
|-----------|------|-----------|-----|---------------|
| `cross-spawn` 7.0.6 | Critical | `eslint` 10.10.0 (range `^7.0.6`) | **Sì, non breaking**: 7.1.2 è nel range. Provato su una copia del lockfile: `npm update cross-spawn` cambia **solo** quella riga → 37 (32 moderate, 3 high, 2 critical). `npm audit fix` (npm 11.21.3) dà 36 ma rimescola anche `@typescript-eslint/*` su versioni miste 8.70/8.74; npm 10.9.9 locale va in errore (`Cannot read properties of null (reading 'edgesOut')`, bug di arborist) | Le tre advisory (GHSA-ghv9-86vm-4v8m, GHSA-m6qr-m48x-3xhh, GHSA-w3gc-668g-rf8f) riguardano **solo Windows**; solo dev (lint) |
| `tar` 7.5.22 | High | `generator-jhipster` → `yeoman-environment` → `fly-import` → `@npmcli/arborist` → `pacote` / `node-gyp` (range `^7.x`) | **Solo con override** a `^8.1.3` (major): provato su una copia del lockfile, porta a 36 (32 moderate, 2 high, 2 critical). Non provato funzionalmente: `pacote`/`node-gyp` dichiarano `^7`. `npm audit fix` porta solo a 7.5.24, ancora vulnerabile | 21 advisory (path traversal via symlink, DoS). Si attiva solo quando il generatore JHipster scarica ed estrae pacchetti (blueprint): solo dev, non in CI, non nell'immagine |
| `simple-git` 3.36.0 + `@simple-git/argv-parser` 1.1.1 | Critical (×2) | `generator-jhipster` 9.4.0 (pin esatto `3.36.0`) e `yeoman-generator` 9.2.0 | **No** senza override major (`simple-git` ^4.0.2, che `yeoman-generator` 10.3.1 usa già) o downgrade di `generator-jhipster` a 7.9.4 (proposto da `--force`, inaccettabile). **`generator-jhipster` 9.5.0** (uscito il 2026-12-04) pinna ancora `simple-git` 3.36.0 | Esecuzione di comandi git: solo eseguendo il generatore su repository non fidati. Già motivato in `sicurezza.md` §6, da aggiornare (versione 9.5.0, data) |
| `generator-jhipster` 9.4.0, `yeoman-generator` 9.2.0 | High | diretta / via `generator-jhipster` | Aggregati: nessuna advisory propria, ereditano `simple-git`, `mem-fs-editor`, ecc. | Come sopra |

Le 32 moderate (eslint/typescript-eslint, vitest, minimatch/glob, catena yeoman/arborist) sono
fuori dal criterio High/Critical: si riportano in §5 come numero, senza triage puntuale.

**3. Alert su GitHub.** CodeQL: la sessione principale non può leggerli (403); 15 sono già motivati
in `sicurezza.md` §5.2 e vanno chiusi a mano. **Dependabot alerts disattivati** sul repository. Non
esiste `.github/dependabot.yml`.

**4. Immagine Docker.** `ghcr.io/<owner>/basewebapp` (base `eclipse-temurin:25-jre-noble`,
`jib-maven-plugin` 3.5.2) è costruita sulle PR (`basewebapp:ci`, job `pr-scenarios` di `image.yml`)
e pubblicata su `main` (job `publish`): **nessuna scansione**. La prova di Trivy su `basewebapp:ci`
richiesta per questa analisi **non è stata eseguita**: il socket `/var/run/docker.sock` esiste ma
nessun processo `dockerd` è attivo ("Cannot connect to the Docker daemon"); l'analista non avvia
servizi di sistema. Nessun esito di scansione dell'immagine è quindi disponibile oggi.

**5. Minori.**
- `jib-maven-plugin` 3.5.2 → **3.5.3** (ultima su Maven Central). CHANGELOG ufficiale, 3.5.3:
  "fix: do not send OAuth2 refresh tokens over plain HTTP unless `sendCredentialsOverHttp` is set
  (#4542)". Rischio pratico basso (GHCR e Docker Hub sono in HTTPS), aggiornamento senza costi.
- Enforcer `DependencyConvergence` (con `fail=false`, quindi solo avviso): `liquibase-core` 5.0.3
  porta `commons-text` **1.15.0** e, via `opencsv` 5.12.0, **1.13.1**; vince 1.15.0. Nessun impatto
  di sicurezza (entrambe ben oltre il fix di Text4Shell, 1.10.0); l'avviso sporca il log.
- Starter AI/ML: progetto Maven indipendente, già nel job dependency-check (passo dedicato) e in
  CodeQL; non finisce nell'immagine.

## Requisiti

- R1 — **dependency-check affidabile** per l'app e per lo starter: plugin 13.0.0 o 12.2.2, scelto
  dal coder dopo averne verificato la compatibilità; se le note della 13 non sono leggibili, 12.2.2
  (D6); **una sola versione** dichiarata per entrambi; cache dedicata della
  directory dati NVD, separata dalla cache Maven, con chiave che ne permetta il salvataggio a ogni
  run e il ripristino dal più recente; uso di `NVD_API_KEY` quando presente; `timeout-minutes`
  esplicito; report HTML e JSON caricati come artefatto anche in caso di fallimento.
- R2 — **Esito leggibile** del job dependency-check, che resta **informativo** (D3) con
  `failBuildOnCVSS` **7** (D4): un errore tecnico (NVD irraggiungibile, DB non aggiornabile) si
  distingue da "vulnerabilità sopra soglia" nel riepilogo del job. Il job funziona **anche senza
  chiave NVD** (più lento, con un avviso nel riepilogo) e la usa appena esiste il segreto
  `NVD_API_KEY` (D1); la chiave non compare mai nei log (passata via variabile d'ambiente, non
  interpolata nella riga di comando).
- R3 — **npm, dipendenze di sviluppo**: `cross-spawn` aggiornato a ≥ 7.1.1 con modifica mirata del
  lockfile; `tar` portato a ≥ 8.0.2 via `overrides` **solo** se il generatore JHipster continua a
  funzionare (verifica in T5, D7), altrimenti motivato in §6; `simple-git` e derivati motivati in §6 con
  versione del generatore verificata (9.5.0) e data. Il gate di produzione resta
  `npm audit --omit=dev --audit-level=high` a 0.
- R4 — **Scansione dell'immagine** con Trivy (azione ufficiale `aquasecurity/trivy-action`, ultima
  versione dai tag: **v0.36.0**, commit `ed142fd0673e97e23eac54620cfb913e5ce36c25`, fissata per SHA):
  (a) sulle PR, su `basewebapp:ci` subito dopo la build del job `pr-scenarios`; (b) su `main`, dopo
  la pubblicazione, sull'immagine `sha-<7>`; (c) settimanale (stessa cron di `security.yml`)
  sull'immagine `:main`, per le CVE nuove su immagine invariata. Soglia (D4): severità
  `CRITICAL,HIGH`, `ignore-unfixed: true`; tabella dei risultati nel riepilogo del job. Sulle PR la
  scansione è **bloccante** (D3); su `main` e nella schedulazione informa. SARIF caricato nella
  scheda *Security* se funziona con i permessi del repository, altrimenti solo riepilogo (D5).
- R4b — **Dependabot** (D2): alert attivati dall'utente (U2) e version updates con
  `.github/dependabot.yml` per `maven` (app e starter), `npm` e `github-actions`, settimanale, con
  limite di PR aperte e aggiornamenti minor/patch raggruppati per ecosistema.
- R5 — `jib-maven-plugin` 3.5.3.
- R6 — Convergenza di `commons-text`: versione fissata in `dependencyManagement` (1.15.0, quella già
  risolta), così l'enforcer non avvisa più. Nessun cambio della versione effettiva.
- R7 — **Documentazione**: `docs/sicurezza.md` §5 riscritta con data ed esiti misurati (strumenti,
  comandi, numeri per severità, cosa blocca e cosa informa), §5.1 con gli aggiornamenti di B2d, §6
  aggiornata (simple-git, tar, generatore 9.5.0), §8 e DoD (`docs/sviluppo-autonomo.md` §4) e skill
  `verifica` aggiornate se cambiano comandi o gate; riga B2d in §2 e registro §6 di
  `sviluppo-autonomo.md`.
- R8 — Azioni sull'interfaccia GitHub elencate come azioni dell'utente (U1–U4 in `tasks.md`), con le
  motivazioni pronte già scritte in `sicurezza.md` §5.2.

## Fuori ambito

- Upgrade di `generator-jhipster` a 9.5.0 e rigenerazione: è un aggiornamento del framework, non
  risolve `simple-git` (verificato: pin invariato). Si annota in §6 come prossima rivalutazione.
- Triage puntuale delle 32 moderate npm.
- Correzione delle vulnerabilità del **sistema operativo** dell'immagine base quando non c'è fix
  (`ignore-unfixed`): si segue l'aggiornamento di `eclipse-temurin:25-jre-noble`.
- Chiusura degli alert CodeQL e attivazione degli alert Dependabot: sono azioni dell'utente (U-task).
- OSV-Scanner come terzo strumento (vedi *Rischi e decisioni*).

## Criteri di accettazione

- **AC1** — Dato un run di `security` su una PR e uno su `main` dopo il merge, quando il job
  dependency-check termina, allora non è *cancelled* né in errore tecnico, il log non contiene
  `Value too long for column`, e l'artefatto `dependency-check-report` contiene i report HTML e JSON
  **sia** dell'app **sia** dello starter.
- **AC2** — Dato il `pom.xml` e `security.yml`, quando si cerca la versione di
  `dependency-check-maven`, allora compare **un solo valore** ≥ 12.2.2, usato sia dal profilo
  `security` sia dal passo dello starter (grep riportato nella PR).
- **AC3** — Dati due run consecutivi del job dependency-check, quando parte il secondo, allora il log
  mostra il ripristino della cache dedicata del DB NVD (chiave diversa da quella Maven) e il primo
  run mostra il suo salvataggio; le durate dei due run sono riportate nella PR.
- **AC4** — Dato il job dependency-check, quando l'NVD non risponde o il DB non si aggiorna, allora
  il job termina entro il suo `timeout-minutes` e il riepilogo del job dice "errore tecnico" e non
  "vulnerabilità"; quando invece una dipendenza supera la soglia CVSS, il riepilogo lo dice con il
  nome della dipendenza. (Verifica: un run con URL NVD volutamente errato o simulazione equivalente,
  riportata nella PR; il secondo caso con il report JSON.) Il job resta informativo (D3) e usa
  `failBuildOnCVSS` 7 (D4).
- **AC4b** — Dato il repository senza segreto `NVD_API_KEY`, quando gira il job dependency-check,
  allora completa comunque e il riepilogo mostra un avviso "senza chiave NVD"; con il segreto
  presente l'avviso sparisce. In nessuno dei due casi il valore della chiave compare nel log (la
  chiave arriva da variabile d'ambiente, non dalla riga di comando; grep sul log riportato nella PR).
- **AC5** — Dato il lockfile aggiornato, quando si esegue `npm audit` completo, allora `cross-spawn`
  non compare e non ci sono High/Critical con fix non breaking (`npm audit` non propone più
  `npm audit fix` per High/Critical); ogni High/Critical residua è elencata in `sicurezza.md` §6 con
  motivo, versione verificata del generatore e data. I numeri prima/dopo sono nella PR e in §5.
- **AC6** — Dato il lockfile aggiornato, quando si eseguono `npm audit --omit=dev
  --audit-level=high`, prettier, eslint, i test frontend e la build di produzione, allora sono tutti
  verdi; il diff del lockfile tocca solo i pacchetti dichiarati in T4/T5.
- **AC7** — Data una PR, quando gira `image.yml`, allora il job `pr-scenarios` scansiona
  `basewebapp:ci` con Trivy e il riepilogo del job contiene la tabella dei risultati con il numero
  per severità (anche se zero); con CRITICAL/HIGH correggibili il job fallisce e la PR è bloccata
  (D3). Se il caricamento SARIF funziona con i permessi del repository, i risultati compaiono anche
  nella scheda *Security*; altrimenti la PR lo dichiara e resta solo il riepilogo (D5).
- **AC8** — Data un'immagine nota vulnerabile (es. una vecchia immagine `eclipse-temurin` con CVE
  HIGH/CRITICAL con fix), quando la si scansiona con **lo stesso comando e la stessa soglia** del
  workflow, allora la scansione la segnala ed esce con codice ≠ 0. La prova si fa **in CI** (run
  manuale o passo temporaneo su un branch: eseguire Trivy col socket Docker montato è stato negato in
  locale). Esito (run, immagine, conteggio, exit code) riportato nella PR: prova che la soglia non è
  vuota.
- **AC9** — Dato un push su `main` che pubblica l'immagine, quando il job `publish` termina, allora
  l'immagine `sha-<7>` risulta scansionata nel riepilogo; e la schedulazione settimanale scansiona
  `:main` (verificabile con un'esecuzione manuale `workflow_dispatch` dopo il merge, da registrare
  nel registro dello step).
- **AC10** — Data la nuova azione di scansione, quando si legge il workflow, allora è fissata per SHA
  completo con la versione in commento, e i permessi del job non aumentano oltre quelli necessari
  (`security-events: write` solo nel job che carica il SARIF, D5).
- **AC11** — Dato il `pom.xml`, quando si esegue `./mvnw -Dskip.installnodenpm -Dskip.npm verify`,
  allora `jib-maven-plugin` è 3.5.3, l'enforcer non avvisa più per `commons-text` e
  `dependency:tree` mostra ancora `commons-text` 1.15.0; il job `pr-scenarios` (build e scenari
  dell'immagine) resta verde.
- **AC12** — Dati i documenti, quando si leggono `sicurezza.md` §5 (con data, strumenti, numeri per
  severità e regola bloccante/informativa per ogni scansione), §5.1, §6, §8 e la DoD, allora
  descrivono i comandi e i gate effettivamente presenti nei workflow; `sviluppo-autonomo.md` §2 e §6
  registrano B2d.
- **AC13** — Dato `.github/dependabot.yml`, quando GitHub lo valida (scheda *Insights → Dependency
  graph → Dependabot*, nessun errore di configurazione), allora sono coperti `maven` in `/` e in
  `/starters/ai-ml-integration-starter`, `npm` in `/` e `github-actions` in `/`, con cadenza
  settimanale, `open-pull-requests-limit` esplicito e un gruppo minor/patch per ecosistema (D2).

## Impatti

| Area | Impatto | Riferimento |
|------|---------|-------------|
| API (`/api/v1`, errori RFC 7807) | Nessuno | `docs/convenzioni-api.md` |
| Modello dati / JDL | Nessuno | `docs/guida-entita-jdl.md` |
| Sicurezza (accessi, log, dati sensibili) | È il cuore dello step: gate §8 e DoD diventano verificabili anche per backend e immagine. Segreti: solo `NVD_API_KEY` (già referenziato) letto da `secrets`, mai stampato; il login a GHCR per la scansione riusa `GITHUB_TOKEN` con `packages: read`. Nessun dato sensibile trattato | `docs/sicurezza.md` §5, §6, §8 |
| Frontend | Solo lockfile (e `overrides` in `package.json` se T5 passa): nessun codice dell'app | — |
| Starter AI/ML | Incluso nel dependency-check con la stessa versione del plugin; nessuna modifica al codice | README dello starter |
| CI | `security.yml` (dependency-check, schedulazione della scansione immagine), `image.yml` (scansione su PR e dopo la pubblicazione). Durata del job `pr-scenarios` in aumento (download del DB di Trivy) | `.github/workflows/` |

## Testi e chiavi i18n

Nessuna chiave: lo step non tocca l'interfaccia. Nessun task per l'agente `etichette`.

## Rischi e decisioni

- **Riparare dependency-check invece di sostituirlo.** È lo strumento già documentato (B2, §5,
  §8, DoD) e copre lo starter con lo stesso comando; il guasto ha cause precise (bug corretto in
  12.2.2, cache inefficace, eventuale chiave mancante). *Scartato*: sostituirlo con OSV-Scanner
  (`google/osv-scanner-action` v2.7.1). Non dipende dall'NVD né da una chiave ed è più veloce, ma è
  un terzo strumento da documentare e mantenere, e la copertura delle dipendenze Java a runtime
  arriva già, indipendente dall'NVD, dalla scansione dell'immagine (Trivy legge i jar in
  `/app/libs`) e dagli alert Dependabot. Da rivalutare se dependency-check resta instabile dopo B2d.
- **Trivy invece di Grype** (`anchore/scan-action` v7.4.3). Entrambi validi; Trivy copre OS e jar in
  un solo passo, ha `ignore-unfixed` e riepilogo in tabella. L'azione è di terze parti: si fissa per
  **SHA completo** (AC10), buona pratica che impedisce a un tag spostato di cambiare il codice
  eseguito, con la versione presa dai tag ufficiali. Grype resta l'alternativa con lo stesso impianto.
- **Gate dell'immagine solo su `fixed`.** Con `ignore-unfixed` la PR non si blocca per CVE dell'OS
  senza patch, che lo sviluppatore non può correggere. *Scartato*: bloccare su tutte le HIGH/CRITICAL,
  che renderebbe il gate rosso in modo permanente e quindi ignorato.
- **`cross-spawn` con aggiornamento mirato, non `npm audit fix`.** Il fix completo rimescola
  `@typescript-eslint/*` su versioni miste (misurato); la modifica mirata cambia una riga. Con npm 10
  locale `npm audit fix` fallisce comunque (bug di arborist): usare npm 11 (quello di Node 24 della
  CI) o `npm update cross-spawn`.
- **Override di `tar` a una major nuova** in una dipendenza solo di sviluppo: rischio di rompere il
  generatore JHipster, che nessuna CI esercita. Per questo è condizionato alla prova di T5.
- **Override di `simple-git` 4**: *scartato*, `generator-jhipster` pinna la 3.36.0 in modo esatto
  e lo usa per le operazioni git della generazione; un override major non verificabile in CI su una
  dipendenza che esegue comandi è peggio dell'advisory, che si attiva solo eseguendo il generatore.
- **Cache del DB NVD**: chiave con suffisso variabile (es. `run_id`) e `restore-keys` sul prefisso,
  così ogni run salva una versione aggiornata e il successivo riparte da quella. Costo: spazio di
  cache del repository (il DB occupa centinaia di MB); da tenere d'occhio nel limite di 10 GB.

## Decisioni dell'utente (2026-12-06)

- **D1 — Chiave NVD**: non esiste ancora, la richiede l'utente (U1). Il job funziona anche senza
  (più lento, avviso nel riepilogo) e la usa appena c'è il segreto; mai nei log.
- **D2 — Dependabot**: alert e version updates (`maven` app e starter, `npm`, `github-actions`),
  settimanale, limite di PR aperte, minor/patch raggruppati per ecosistema.
- **D3 — Bloccanti**: `npm audit` di produzione e Trivy sulle PR (CRITICAL/HIGH con fix).
  Informativi: dependency-check e `npm audit` completo.
- **D4 — Soglie**: `failBuildOnCVSS` 7 (report informativo); immagine `CRITICAL,HIGH` +
  `ignore-unfixed`.
- **D5 — SARIF**: sì per Trivy nella scheda *Security*, se il caricamento funziona con i permessi del
  repository (CodeQL già carica); altrimenti solo riepilogo.
- **D6 — Versione di dependency-check**: la sceglie il coder fra 13.0.0 e 12.2.2 dopo averne
  verificato la compatibilità; se le note della 13 non sono leggibili, 12.2.2.
- **D7 — npm**: `cross-spawn` aggiornato; override di `tar` 8 solo se la prova del generatore JHipster
  passa, altrimenti `tar` motivato; `simple-git` motivato in `sicurezza.md` fino al fix di JHipster.

## Domande aperte

- Nessuna. La spec resta in bozza fino all'approvazione dell'utente (U5).
