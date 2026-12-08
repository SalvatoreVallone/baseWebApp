# B4b — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

La spec è **approvata** (D1–D7 decise il 2026-12-06, vedi `analisi.md`). I task
qui sotto seguono le decisioni (D1 = Maven Central).

Nessun task per l'agente `etichette`: la spec non ha chiavi i18n.

## (a) Nella PR — coder, verificabili prima del merge

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | `LICENSE` in radice con il testo integrale della licenza di D3 (dalla fonte ufficiale, non a memoria) | coder | AC12 | U1 | [x] | Testo da https://www.apache.org/licenses/LICENSE-2.0.txt (sha256 cfc7749b…d30), invariato |
| T2 | `starters/ai-ml-integration-starter/pom.xml`: tutti i metadati di R1, che sovrascrivono quelli del parent: `groupId` di D2, `url`, `licenses`, `developers` di D7 senza email, `scm` senza path aggiunto, `issueManagement`. `maven-javadoc-plugin` con `jar` a ogni build (R2). Profilo `release` con `maven-gpg-plugin` (passphrase da variabile d'ambiente) e `central-publishing-maven-plugin`, compresa una modalità che costruisce il bundle senza caricarlo (R3). Rimozione del `distributionManagement` commentato. Versione `0.1.0`. Versioni dei plugin e nomi dei parametri presi dalla documentazione ufficiale e dalle release. Correzione dei javadoc che il doclint segnala, senza disattivarlo (R-3) | coder | AC1, AC2 | U1 | [x] | Riportare nel rapporto l'estratto di `help:effective-pom` su licenses, developers, scm e url. groupId D2, versione 0.1.0, metadati R1 (verificati con `help:effective-pom`, nessun riferimento a Spring), javadoc 3.12.0 e source 3.4.0 dal parent, gpg 3.2.8 (`bestPractices`, passphrase da `MAVEN_GPG_PASSPHRASE`), central-publishing 0.12.0 (`autoPublish`, `waitUntil=PUBLISHED`, `skipUpload` da `central.skipUpload`, default `true`). Il doclint non segnala nulla |
| T3 | `starters/ai-ml-integration-starter/CHANGELOG.md` (Keep a Changelog) con la voce `0.1.0` (D6) | coder | AC11 | U1 | [x] | Voce `0.1.0` datata 2026-12-06: allineare la data se il tag esce un altro giorno |
| T4 | Script dei controlli di R4 (es. `starters/ai-ml-integration-starter/release-check.sh`): tag uguale a `starter-v` + versione, SemVer di release, commit raggiungibile da `origin/main`, versione già su Central (HEAD su `repo1.maven.org`: 200 ferma, 404 procede, altro errore; URL base sovrascrivibile per la prova). Messaggi che nominano il controllo fallito. shellcheck pulito | coder | AC5, AC6 | U1 | [x] | Riportare l'esito dei casi di AC5 e AC6 eseguiti in locale. `release-check.sh`; URL base, groupId, artifactId e ref di main sovrascrivibili via env. Casi AC5/AC6 eseguiti in locale (rapporto) |
| T5 | `starters/consumer-check/` (R5): pom indipendente con lo starter alla versione passata per proprietà (es. `-Dstarter.version`), una classe che usa `InferenceProviderRegistry`, un test che avvia il contesto e verifica il registry, il provider mock e una chiamata a `infer(...)`. Nessun `<repositories>` nel pom | coder | AC4, AC9 | T2 | [x] | Più `consumer-check.sh` (repository locale nuovo, settings vuoto o con il solo repository su file). Prova positiva e negativa in locale |
| T6 | `.github/workflows/ci.yml`, job nuovo *Starter AI/ML (prova della release)* (R6). Genera una chiave GPG effimera, costruisce con `-Prelease` il bundle in modalità a secco, controlla il contenuto (`.asc`, `.md5`, `.sha1` per pom, jar, sources e javadoc) e le firme, e controlla nel pom del bundle licenza, scm e sviluppatore, senza `spring-projects/spring-boot`. Poi deploya su un repository su file e builda `consumer-check` con un `-Dmaven.repo.local` vuoto. Prova negativa senza il repository su file (AC4). Riepilogo nel `GITHUB_STEP_SUMMARY`. Permessi `contents: read`, azioni fissate per SHA, nessun segreto | coder | AC3, AC4, AC7 | T2, T5 | [x] | La prova negativa si può fare in locale e dichiarare nel rapporto, se in CI allunga troppo. Job `starter-ai-ml-release`; logica in `release-dry-run.sh` (condiviso col dry-run di T7). Il repository su file è il bundle estratto, non un `deploy` separato. Prova negativa in CI, saltata se la versione è già su Central |
| T7 | `.github/workflows/starter-release.yml` (R7, R8). Trigger: tag `starter-v*` e `workflow_dispatch` (`dry-run`, `verify-published` con versione). `permissions: {}` in testa e `contents: read` nei job; `concurrency` per tag senza cancellare un run in corso. Job `publish` nell'environment `maven-central`: `fetch-depth: 0`, script di T4, `setup-java` con `server-id` e `gpg-private-key`, `deploy -Prelease` con attesa della pubblicazione, riepilogo. Job `verify-published`: `consumer-check` con `.m2` vuoto, senza `settings.xml`, riprovando entro un limite dichiarato (R-4). Azioni fissate per SHA dalle release ufficiali; nessun `-X`, `--debug` o `set -x` | coder | AC7, AC8, AC9, AC10 | T2, T4, T5 | [x] | AC8–AC10 si verificano solo dopo il merge (U6). Nella PR: lettura del file per AC7, actionlint se disponibile, e una prova del job `dry-run` dopo il merge se serve. Job `checks` (senza environment, prima dell'approvazione), `publish` (ripete i controlli), `verify-published` (attesa fino a 45 min), `dry-run`. actionlint pulito. AC8–AC10 dopo il merge |
| T8 | Documentazione (R9): README dello starter (§*Uso* con le coordinate di release; §*Build, release e publishing* con procedura, fallimenti, rotazione di chiave e token, SemVer `0.x`); `piattaforma-base.md` §1, §3, §4; `sviluppo-autonomo.md` §2.1 punto 4 e §6; `sicurezza.md` §5 (firma, environment e segreti); `indice.md` se cambia il titolo di una sezione; README della radice se cita le coordinate | coder | AC11 | T2, T6, T7 | [x] | Riportare il grep di AC11. README dello starter riscritto (§*Uso* con `0.1.0` senza repository; §*Build, release e publishing*: job, comandi locali, U2–U6 passo per passo, procedura, fallimenti, rotazione, SemVer `0.x`); `piattaforma-base.md` §1, §3, §4 e nota §5; `sviluppo-autonomo.md` §2, §2.1 punto 4, §6; `sicurezza.md` §5; README della radice (starter, workflow, licenza); `indice.md` e skill `verifica`. Grep di AC11: una sola occorrenza, nel registro §6 (voce B3). `consumer-check/pom.xml`: parent allineato a quello dello starter, con la nota di allineamento. Aggiornamento: ora il parent dello starter e di consumer-check è **4.1.3** |

T1, T3 e T4 sono indipendenti e si possono fare in parallelo; T5 può partire appena T2 ha fissato le
coordinate.

## (b) Azioni dell'utente

Nessun agente può farle. Il dettaglio passo per passo finisce nel README dello starter (T8).

| Id | Azione | Serve a | Stato |
|----|--------|---------|-------|
| U1 | Decidere D1–D7 e la conferma su `piattaforma-base.md` §1, poi approvare la spec | tutto | [x] 2026-12-06 |
| U2 | Creare l'account sul Central Portal (`central.sonatype.com`) **accedendo con GitHub**, così il namespace `io.github.<account>` risulta verificato. Controllare sul portale com'è scritto esattamente (maiuscole e minuscole) e comunicarlo, perché fissa il groupId di D2. Generare uno **user token** del portale | T2, T7 | [x] |
| U3 | Generare una chiave GPG dedicata (RSA 4096, con passphrase e scadenza) e pubblicare la chiave pubblica su un keyserver che Central consulta (es. `keyserver.ubuntu.com`, `keys.openpgp.org`). Conservare offline il certificato di revoca | T7 | [x] |
| U4 | Nel repository, creare l'environment `maven-central`: regola di deployment limitata ai tag `starter-v*`, te come revisore obbligatorio (D5), e i segreti `CENTRAL_TOKEN_USERNAME`, `CENTRAL_TOKEN_PASSWORD`, `GPG_PRIVATE_KEY` (export ASCII-armored della chiave privata) e `GPG_PASSPHRASE`. **Non** come segreti del repository | T7 | [x] |
| U5 | Ruleset sui tag `starter-v*`: creazione riservata agli amministratori, nessun aggiornamento né cancellazione | AC10 | [x] |
| U6 | Dopo il merge: creare e pushare il tag `starter-v0.1.0` sul commit di merge in `main`, poi approvare il deployment nell'environment | AC8, AC9 | [x] |

## (c) Dopo la release — coder

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T9 | PR di chiusura: pom dello starter a `0.1.1-SNAPSHOT` e sezione `Unreleased` nel CHANGELOG. Registro di `sviluppo-autonomo.md` §6 con l'esito di AC8–AC10 e i link ai run. Verificare AC12 con l'API di GitHub. `piattaforma-base.md` §4: B4b chiuso e B5 sbloccato | coder | AC8, AC9, AC10, AC12, AC13 | U6, T7, T8 | [x] | Dire esplicitamente cosa è stato verificato sul run reale e cosa no (AC10) |

## Verifica finale

- [ ] Comandi della skill `verifica` per le aree toccate (starter, workflow, documentazione), con esito riportato
- [ ] Controllo i18n senza chiavi mancanti: non applicabile, nessuna chiave nuova
- [ ] Revisione del `revisore` senza punti bloccanti, con particolare attenzione a AC2, AC3 e AC7
- [x] AC8 e AC9 verdi sul run reale dopo U6 (run 48089814721, 2026-12-08)
