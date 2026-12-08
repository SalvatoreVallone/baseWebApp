# B4b — Publishing dello starter AI/ML

**Stato:** approvata · **Ambito:** framework · **Autore:** analista · **Data:** 2026-12-06

## Contesto e obiettivo

Passo 4 di `docs/sviluppo-autonomo.md` §2.1 e riga B4b di `docs/piattaforma-base.md` §4. Lo starter
`starters/ai-ml-integration-starter` (`com.basewebapp.platform:ai-ml-integration-starter:0.1.0-SNAPSHOT`)
oggi si consuma solo dal repository Maven **locale** (`./mvnw ... install`). La CI di qualsiasi consumer
parte da un `.m2` vuoto e quindi **non risolve la dipendenza**. B4b è prerequisito di B5 (archetype,
che dichiara la dipendenza dallo starter) e dell'app di esperimento.

**Obiettivo:** lo starter si pubblica su un registro Maven remoto **da GitHub Actions**, mai dalla
macchina di uno sviluppatore. La prima release è `0.1.0` (SemVer). Un progetto Maven qualsiasi, con un
`.m2` vuoto, risolve `0.1.0` dal registro e avvia l'auto-configuration.

## Stato attuale (verificato nel codice il 2026-12-06)

| Elemento | Stato | Dove |
|----------|-------|------|
| Coordinate | `com.basewebapp.platform:ai-ml-integration-starter:0.1.0-SNAPSHOT`, package Java `com.basewebapp.platform.ai` | `starters/ai-ml-integration-starter/pom.xml` |
| Parent | `spring-boot-starter-parent` 4.1.1. **Attenzione**: questo parent dichiara `url`, `licenses`, `developers` e `scm` **di Spring Boot**. Lo starter non li sovrascrive, quindi il pom pubblicato oggi attribuirebbe il progetto a Spring (rischio R-1) | pom dello starter |
| Artefatti prodotti da `verify` | jar e jar dei sorgenti (`maven-source-plugin`, `jar-no-fork`). Manca il jar del **javadoc** | pom dello starter |
| Publishing | `distributionManagement` verso `https://maven.pkg.github.com/SalvatoreVallone/baseWebApp`, **commentato** | pom dello starter, README §*Build e publishing* |
| Licenza | **Nessun file `LICENSE`** nel repository; l'API di GitHub riporta `license: null`. Il repository è **pubblico** | radice del repo |
| CI dello starter | job `starter-ai-ml` di `ci.yml`: `./mvnw -ntp -f starters/ai-ml-integration-starter/pom.xml verify`. Lo starter non ha un wrapper suo: usa quello della radice | `.github/workflows/ci.yml` |
| Azioni | In `ci.yml` le azioni sono fissate per tag (`actions/checkout@v7`, `actions/setup-java@v6`). Le azioni nuove di B2d sono fissate per SHA completo con la versione in commento (es. `actions/checkout@3d3c42e5… # v7.0.1`) | `image.yml`, `image-scan.yml`, B2d AC10 |
| Permessi | `contents: read` in testa ai workflow; `packages: write` solo nel job che pubblica su GHCR; `permissions: {}` in testa a `image-scan.yml` | `image.yml`, `image-scan.yml` |
| Dependabot | Ecosistema `maven` sulla cartella `/starters/ai-ml-integration-starter` (solo patch di Spring Boot) e `github-actions` sulla radice, che copre anche un workflow nuovo | `.github/dependabot.yml` |
| Decisione precedente | `piattaforma-base.md` §1 indica *GitHub Packages* come registro di Maven e npm. Questa spec propone di **rivederla** per lo starter (D1) | `docs/piattaforma-base.md` §1 |

## Decisioni (prese dall'utente il 2026-12-06: tutte le raccomandazioni dell'analista)

D1 Maven Central (conferma la revisione di `piattaforma-base.md` §1); D2 groupId `io.github.salvatorevallone.basewebapp`; D3 Apache-2.0; D4–D7 come raccomandato.

| # | Tema | Raccomandazione | Alternative scartate e perché |
|---|------|-----------------|-------------------------------|
| D1 | **Registro** | **Maven Central** tramite il *Central Portal* (`central.sonatype.com`). Il consumer non deve configurare niente: nessun `<repository>`, nessun `settings.xml`, nessun token né in locale né in CI. B5 resta una sola dipendenza nel pom generato. Il costo si paga **una volta sola**, dall'utente (U2–U4): account, namespace, chiave GPG, 4 segreti. Servono anche metadati e artefatti in più (sources, javadoc, firma), che in ogni caso sono buona pratica | **GitHub Packages (Maven)**: zero setup per pubblicare (basta il `GITHUB_TOKEN` del workflow) ed è coerente con `piattaforma-base.md` §1. Però anche un pacchetto **pubblico** si scarica solo con autenticazione (token con `read:packages`). Ogni sviluppatore di ogni consumer deve quindi creare un PAT e configurare `settings.xml`, e ogni CI di consumer deve configurare credenziali. Se basti il `GITHUB_TOKEN` del repository consumer per un pacchetto pubblico di un altro repository va verificato sulla documentazione ufficiale. In ogni caso B5 dovrebbe generare `settings.xml` e istruzioni sui segreti: è proprio l'attrito che B4b vuole togliere. **JitPack**: niente credenziali, ma il build gira su un servizio terzo a partire dal tag (supply chain fuori dal nostro controllo), il groupId diventa `com.github.SalvatoreVallone`, per una sottocartella serve `jitpack.yml`, la disponibilità non è garantita e non c'è firma |
| D2 | **groupId** (dipende da D1) | `io.github.salvatorevallone.basewebapp`: un sottogruppo del namespace verificato automaticamente col login GitHub (U2), che lascia spazio ad altri progetti dello stesso account. Il **package Java resta** `com.basewebapp.platform.ai`: Central non chiede che coincida col groupId, e cambiarlo romperebbe import e proprietà senza alcun beneficio. Oggi nessun consumer dipende dalle vecchie coordinate: cambiarle adesso costa poco | `io.github.salvatorevallone` (va bene, ma è meno ordinato se l'account pubblica altro). Tenere `com.basewebapp.platform`: su Central richiede di **possedere il dominio** `basewebapp.com` e di verificarlo con un record DNS TXT. Va scelto solo se l'utente possiede il dominio. Con GitHub Packages il groupId può restare com'è |
| D3 | **Licenza** | **Apache-2.0** per tutto il repository (`LICENSE` in radice) e dichiarata nel pom dello starter. È la licenza di Spring Boot e di JHipster, include una concessione esplicita sui brevetti ed è adatta a una base riusata da più consumer. Central **richiede** una licenza nel pom; anche con GitHub Packages, un pacchetto pubblico senza licenza non è riusabile legalmente | MIT: più corta, ma senza clausola sui brevetti e diversa dallo stack. Licenza solo per lo starter: lascerebbe il resto del repository pubblico senza licenza |
| D4 | **Trigger e versione** | Push di un tag **`starter-v<X.Y.Z>`** su un commit di `main`. La versione di release è **scritta nel pom** e arriva su `main` tramite PR, come ogni altra modifica. Il workflow si ferma prima di firmare se: il tag non coincide con la versione del pom, la versione finisce in `-SNAPSHOT`, il commit non appartiene a `main`, oppure la versione è già pubblicata. Dopo la release, una PR riporta il pom a `0.1.1-SNAPSHOT` (T9). `workflow_dispatch` solo per una prova a secco o per ripetere la verifica del consumer, **mai** per pubblicare | `versions:set` dal tag in CI: il sorgente taggato direbbe `-SNAPSHOT` e il pom pubblicato no, quindi la release non è riproducibile dal tag. Trigger su *GitHub Release*: aggiunge un passaggio nell'interfaccia e niente di più del tag. Pubblicare a ogni merge: produrrebbe versioni non decise |
| D5 | **Barriera prima della pubblicazione** | Segreti in un **environment** GitHub `maven-central`, accessibile solo dai tag `starter-v*` e con **l'utente come revisore obbligatorio**. Si aggiunge un ruleset sui tag `starter-v*` (U5). Una pubblicazione su Central è **irreversibile**: una conferma in più costa un clic | `autoPublish=false` del plugin (si conferma il deployment sul portale): stessa sicurezza, ma la verifica del consumer non potrebbe girare nello stesso run. Solo ruleset sui tag: chi ha permesso di scrittura e può creare il tag pubblica senza un secondo controllo |
| D6 | **Note di rilascio** | `starters/ai-ml-integration-starter/CHANGELOG.md` (formato *Keep a Changelog*), aggiornato nella PR che porta la versione di release. **Nessuna GitHub Release automatica**: richiederebbe `contents: write` nel job che ha anche i segreti di firma | GitHub Release creata dal workflow: comoda, ma allarga i permessi del job più sensibile. L'utente può sempre crearla a mano dal tag |
| D7 | **Sviluppatore nel pom** | `<developer>` con `id` e `name` presi dall'account GitHub e `url` del profilo, **senza email** (dato personale in un artefatto pubblico e immutabile) | Email nel pom: Central non la richiede, e un artefatto pubblicato non si può più correggere |

**Se l'utente sceglie GitHub Packages (D1):** D2 e la firma GPG cadono. T2 diventa
"`distributionManagement` attivo e profilo `release` senza GPG". Il job di pubblicazione usa il
`GITHUB_TOKEN` con `packages: write` e non servono U2–U4. La verifica del consumer (T5, T7) deve
configurare un `settings.xml` con un token `read:packages`. AC3 perde la parte sulla firma, AC8 e AC9
cambiano URL. Il README e B5 devono documentare il PAT. Il resto della spec vale com'è.

## Requisiti

Scritti per la raccomandazione (D1 = Central). Sono vincolanti solo dopo l'approvazione delle decisioni.

- R1 — **Metadati del pom** dello starter, sovrascritti tutti rispetto al parent di Spring Boot:
  `groupId` (D2), `name`, `description`, `url` del repository, `licenses` (D3), `developers` (D7),
  `scm` (`url`, `connection`, `developerConnection` del repository) e `issueManagement`.
  L'URL di `scm` **non** deve ereditare il path aggiunto dal parent: serve
  `child.scm.*.inherit.append.path="false"` o un equivalente, da verificare con `help:effective-pom`.
- R2 — **Artefatti**: `verify` produce jar, `-sources.jar` e `-javadoc.jar` a ogni build. Così il CI
  delle PR scopre subito gli errori di javadoc, invece di scoprirli alla release.
- R3 — **Profilo `release`** nel pom dello starter: firma GPG di tutti gli artefatti
  (`maven-gpg-plugin`, passphrase letta da variabile d'ambiente e mai passata come argomento) e
  `central-publishing-maven-plugin`. Il plugin pubblica soltanto con il comando esplicito del workflow
  e deve avere un modo per costruire il bundle **senza** caricarlo (prova a secco). Versioni e
  parametri dei plugin (es. `autoPublish`, `waitUntil`, `skipPublishing`) vanno verificati sulla
  documentazione ufficiale e sulle release, **non a memoria**. Il blocco `distributionManagement`
  commentato si rimuove.
- R4 — **Controlli prima della pubblicazione** in uno script versionato, eseguibile in locale e in CI
  e verificato con shellcheck. Lo script riceve tag, versione del pom e SHA del commit e fallisce con
  un messaggio chiaro se:
  - (a) il tag non è `starter-v` + la versione del pom;
  - (b) la versione non è una release SemVer `X.Y.Z`, per esempio finisce in `-SNAPSHOT`;
  - (c) il commit non è raggiungibile da `origin/main`;
  - (d) la versione risulta già pubblicata. Si controlla con una HEAD sul pom in
    `repo1.maven.org/maven2/...`: 200 vuol dire già pubblicata, 404 vuol dire procedere, qualunque
    altra risposta è un errore.

  Central rifiuta comunque una versione già esistente: (d) serve a fallire subito e con un messaggio
  chiaro.
- R5 — **Progetto consumer di prova** (`starters/consumer-check/`, pom indipendente e minimale). La
  versione dello starter si passa con una proprietà. Il progetto contiene una classe che usa
  `InferenceProviderRegistry` e un test che avvia il contesto Spring. Il test verifica che
  l'auto-configuration registri il registry con il provider mock e che `infer(...)` risponda. Non
  dipende dal pom della radice né da quello dello starter.
- R6 — **Prova nella PR** (job nuovo in `ci.yml`, **senza segreti**):
  - genera nel job una chiave GPG effimera;
  - costruisce con `-Prelease` il bundle per Central in modalità a secco;
  - verifica che il bundle contenga pom, jar, sources e javadoc, ognuno con `.asc`, `.md5` e `.sha1`,
    e che le firme siano valide;
  - verifica che il pom nel bundle contenga licenza, scm e sviluppatore di questo progetto e nessun
    riferimento a `spring-projects/spring-boot`;
  - deploya lo starter su un repository su file nel runner;
  - builda `consumer-check` con un repository locale **vuoto** (`-Dmaven.repo.local` nuovo), che
    risolve lo starter solo da quel repository su file e il resto da Central.
- R7 — **Workflow di release** `.github/workflows/starter-release.yml`:
  - trigger: `push` di tag `starter-v*`, e `workflow_dispatch` con una scelta fra `dry-run` (bundle
    senza pubblicazione, senza l'environment) e `verify-published` (solo la verifica del consumer su
    una versione data);
  - `permissions: {}` in testa e `contents: read` nei job;
  - `concurrency` per tag, senza cancellare un run in corso;
  - job `publish` nell'environment `maven-central` (D5): checkout con la storia completa, controlli
    di R4, `deploy -Prelease` con attesa fino a pubblicazione avvenuta, riepilogo nel
    `GITHUB_STEP_SUMMARY` (coordinate e link);
  - job `verify-published` dopo `publish`: builda `consumer-check` con un `.m2` vuoto e **senza**
    `settings.xml` né repository aggiuntivi, contro la versione appena pubblicata. Se Central non ha
    ancora propagato la versione, riprova con un limite di tempo dichiarato.
- R8 — **Sicurezza del workflow**:
  - tutte le azioni sono fissate per **SHA completo**, con la versione in commento (come in B2d). Gli
    SHA si prendono dalle release ufficiali;
  - i segreti (`CENTRAL_TOKEN_USERNAME`, `CENTRAL_TOKEN_PASSWORD`, `GPG_PRIVATE_KEY`, `GPG_PASSPHRASE`)
    esistono **solo** nell'environment `maven-central`;
  - i segreti arrivano ai comandi solo tramite `env:` o gli input di `setup-java` (`server-id`,
    `gpg-private-key`): mai in un argomento della riga di comando, mai in un `echo`, mai con
    `mvn -X`/`--debug`, mai con `set -x`;
  - nessun trigger `pull_request` né `pull_request_target` nel workflow di release;
  - il job della PR (R6) non legge segreti.
- R9 — **Documentazione**:
  - README dello starter: §*Uso* con le coordinate di release, che si risolvono senza `<repository>`.
    §*Build e publishing* diventa *Build, release e publishing*, con la procedura (PR di versione e
    CHANGELOG, tag, approvazione dell'environment, verifica, PR di ritorno a SNAPSHOT), cosa fare se
    la release fallisce e la regola SemVer `0.x` (API non ancora stabile);
  - `piattaforma-base.md` §1 (riga *Publishing artefatti*), §3 (riga dello starter), §4 (riga B4b);
  - `sviluppo-autonomo.md` §2.1 punto 4 e §6 (registro);
  - `sicurezza.md` §5: riga sulla firma degli artefatti e sui segreti dell'environment;
  - `.claude/skills/leggi-docs/indice.md` se cambia il nome di una sezione del README;
  - il README della radice se cita le coordinate.
- R10 — **Licenza**: file `LICENSE` in radice con il testo integrale della licenza scelta in D3,
  coerente con `licenses` nel pom.
- R11 — **Dopo la release**: PR che porta lo starter a `0.1.1-SNAPSHOT` e scrive nel registro di
  `sviluppo-autonomo.md` §6 l'esito della pubblicazione e della verifica, con i link ai run.

## Fuori ambito

- Pubblicazione di versioni `-SNAPSHOT` (Central le supporta solo se abilitate sul namespace: non
  servono finché i consumer usano release).
- Archetype e progetto consumer reale (B5) e app di esperimento.
- Libreria npm `platform-ui` (`piattaforma-base.md` §3).
- Modifiche all'API Java dello starter: la `0.1.0` pubblica il codice com'è oggi.
- Allineamento del parent dello starter a Spring Boot 4.1.3 o 4.2: segue Dependabot o B6.
- Firma senza chiave (Sigstore) e attestazioni di provenienza SLSA: possibile miglioramento
  successivo, oggi Central richiede GPG.

## Criteri di accettazione

### Verificabili nella PR (prima del merge)

- **AC1** — Dato il pom dello starter, quando il CI esegue `verify`, allora in `target/` ci sono
  `ai-ml-integration-starter-<versione>.jar`, `-sources.jar` e `-javadoc.jar`, e il job è verde.
- **AC2** — Dato il pom dello starter, quando si esegue `help:effective-pom`, allora `groupId` è quello
  di D2, `licenses` contiene solo la licenza di D3, `developers` contiene solo lo sviluppatore di D7
  senza email, e `url`/`scm` puntano a `github.com/SalvatoreVallone/baseWebApp` senza path aggiunti.
  Nessun elemento contiene `spring-projects/spring-boot` o sviluppatori di Spring.
- **AC3** — Data una PR, quando gira il job di prova della release in `ci.yml`, allora il bundle
  contiene pom, jar, sources e javadoc, ognuno con `.asc`, `.md5` e `.sha1`. Le firme risultano valide
  con la chiave effimera e il riepilogo del job elenca il contenuto del bundle. Il job non legge
  alcun segreto e non contatta il Central Portal per pubblicare.
- **AC4** — Data una PR, quando `consumer-check` viene buildato con un repository locale vuoto e con
  lo starter disponibile solo nel repository su file del runner, allora la compilazione e il test di
  avvio del contesto passano. Lo stesso build **fallisce** se si toglie il repository su file: la
  prova è negativa, dichiarata nel rapporto del task, e dimostra che lo starter non arriva da un
  `.m2` esistente.
- **AC5** — Dato lo script dei controlli di R4, quando si esegue sui casi tag diverso dalla versione,
  versione `-SNAPSHOT`, commit fuori da `main` e caso valido, allora i primi tre falliscono con un
  messaggio che nomina il controllo e l'ultimo passa. shellcheck non segnala nulla.
- **AC6** — Dato lo script dei controlli, quando la versione risulta già presente su Central (caso
  simulato con una versione pubblicata di un artefatto noto, o con un URL base sovrascrivibile),
  allora lo script fallisce **prima** della firma e della pubblicazione. Una risposta diversa da 200 e
  404 fa fallire lo script.
- **AC7** — Dato `starter-release.yml`, quando lo si legge, allora risultano tutte vere queste
  condizioni:
  - `permissions: {}` in testa e solo `contents: read` nei job;
  - ogni `uses:` è fissato per SHA di 40 caratteri con la versione in commento;
  - i trigger sono solo `push` di tag `starter-v*` e `workflow_dispatch`;
  - i segreti compaiono solo nel job con `environment: maven-central` e solo tramite `env:` o gli
    input di `setup-java`;
  - non compaiono `-X`, `--debug`, `set -x`, né un `echo` di variabili di segreto.

  Il nuovo job in `ci.yml` rispetta le stesse regole su azioni e permessi.

### Verificabili dopo il merge (release reale, richiedono U2–U6)

- **AC8** — Dato il tag `starter-v0.1.0` sul commit di merge in `main` e l'approvazione
  dell'environment, quando gira `starter-release.yml`, allora il job `publish` è verde e il pom di
  `0.1.0` risponde 200 su `repo1.maven.org`, al percorso del groupId di D2. Il riepilogo del job riporta
  coordinate e link. Nei log del run non compaiono valori dei segreti: GitHub li maschera, e si
  controlla anche che non ci sia la chiave in chiaro.
- **AC9** — Dopo AC8, quando gira `verify-published` (in automatico o con `workflow_dispatch`), allora
  `consumer-check` risolve `0.1.0` da Central con un `.m2` vuoto e **senza** `settings.xml`, e il test
  passa.
- **AC10** — Dato un secondo push dello stesso tag (o un tag `starter-v0.1.0` ricreato) o un tag con
  versione diversa dal pom, quando parte il workflow, allora il job fallisce nei controlli di R4 e
  nessun artefatto viene caricato. Si verifica sul run reale **solo se** capita; altrimenti vale AC6,
  e lo si dichiara.

### Documentazione e chiusura

- **AC11** — Dato il README dello starter, quando lo si legge, allora §*Uso* mostra le coordinate di
  D2 con la versione `0.1.0` e nessun `<repository>` né `settings.xml`, e la procedura di release
  copre i punti di R9. Inoltre `grep -rn "0.1.0-SNAPSHOT\|com.basewebapp.platform:ai-ml" docs README.md
  starters` trova occorrenze **solo** nel registro storico (§6) o nel CHANGELOG.
- **AC12** — Dato il repository, quando si interroga l'API di GitHub dopo il merge, allora `license`
  corrisponde alla licenza di D3. Il `LICENSE` in radice coincide con `licenses` del pom.
- **AC13** — Dopo AC9, quando si guarda `main`, allora il pom dello starter è a `0.1.1-SNAPSHOT`, il
  CI è verde e il registro di `sviluppo-autonomo.md` §6 riporta l'esito con i link ai run di AC8 e AC9.

## Impatti

| Area | Impatto | Riferimento |
|------|---------|-------------|
| API (`/api/v1`, errori RFC 7807) | Nessuno | `docs/convenzioni-api.md` |
| Modello dati / JDL | Nessuno | `docs/guida-entita-jdl.md` |
| Sicurezza (accessi, log, dati sensibili) | Supply chain: quattro segreti nuovi, confinati in un environment con revisore e limitato ai tag. Chiave GPG dell'utente. Artefatto pubblico e **immutabile**: niente dati personali oltre al nome (D7). Azioni fissate per SHA, permessi minimi, nessun segreto nei log. Dopo un'esposizione della chiave GPG o del token: revoca e rotazione (procedura nel README, R9). Nessun dato di utenti finali coinvolto | `docs/sicurezza.md` §5, §8 |
| Frontend | Nessuno | |
| Starter AI/ML | Coordinate nuove (D2) con lo stesso package Java. Metadati del pom, javadoc obbligatorio a ogni build, profilo `release`, versione `0.1.0` poi `0.1.1-SNAPSHOT`, CHANGELOG, README | README dello starter |
| CI | Job nuovo in `ci.yml` (prova della release, circa 2 minuti in più per PR). Workflow nuovo `starter-release.yml`. Dependabot `github-actions` lo copre già (directory `/`). `consumer-check` **non** è coperto da Dependabot, di proposito: la sua unica dipendenza variabile è lo starter, passato per proprietà | `.github/workflows/`, `.github/dependabot.yml` |
| B5 / consumer | La dipendenza dallo starter si dichiara con le sole coordinate, senza credenziali né repository. Le coordinate di D2 sono quelle che B5 userà | `piattaforma-base.md` §4 |
| Documentazione | R9; inoltre la decisione di `piattaforma-base.md` §1 cambia per lo starter (D1) | |

## Testi e chiavi i18n

Nessuna chiave nuova: la spec non tocca l'interfaccia né i messaggi dell'applicazione. Nessun task
per l'agente `etichette`.

## Rischi e decisioni

- **R-1 — Metadati ereditati da Spring Boot.** Senza R1, il pom pubblicato attribuirebbe licenza,
  sviluppatori e SCM a Spring. Su Central l'artefatto è immutabile: l'errore resterebbe per sempre su
  `0.1.0`. AC2 e AC3 lo controllano **prima** del merge.
- **R-2 — Irreversibilità.** Una versione pubblicata su Central non si cancella e non si
  sovrascrive. Mitigazioni: la prova a secco nella PR (AC3, AC4), la revisione nell'environment (D5)
  e i controlli di R4. Se `0.1.0` esce difettosa, si pubblica `0.1.1`; la `0.1.0` resta.
- **R-3 — Javadoc a ogni build.** Il doclint può far fallire build oggi verdi. Si correggono i
  commenti nella stessa PR. Disattivare il doclint è sconsigliato: nasconderebbe javadoc rotti nel jar
  pubblicato.
- **R-4 — Propagazione su Central.** Dopo la pubblicazione, `repo1.maven.org` può richiedere decine di
  minuti. `verify-published` riprova con un limite di tempo; se scade, si rilancia con
  `workflow_dispatch` (R7). Il limite esatto si decide in implementazione, sulla base della
  documentazione del portale.
- **R-5 — Chiave e token dell'utente.** La chiave GPG e il token del portale sono dell'utente: se
  vanno persi, servono una chiave nuova, pubblicata su un keyserver, e i segreti aggiornati. Il
  README documenta la rotazione; il certificato di revoca resta offline (U3).
- **R-6 — Cambio di groupId (D2).** Non rompe nessuno oggi (non esistono consumer). Dopo la `0.1.0`
  cambiarlo sarebbe una rottura per i consumer: va deciso adesso.
- **Scelta: versione nel pom invece che dal tag** (D4). La release si riproduce dal tag; la
  scorciatoia scartata è `versions:set` in CI.
- **Scelta: prova a secco con chiave effimera** invece di una prova con i segreti veri sulla PR.
  Nessun segreto è esposto a codice non ancora revisionato. Il costo è che l'autenticazione verso il
  portale si prova solo alla prima release reale (AC8).

## Domande aperte

Tutte chiuse dall'utente il 2026-12-06 (vedi *Decisioni*).

- [x] **D1** — Registro: Maven Central (raccomandato), GitHub Packages o JitPack? → **Maven
  Central** (Central Portal).
- [x] **D2** — groupId: `io.github.salvatorevallone.basewebapp` (raccomandato),
  `io.github.salvatorevallone`, oppure `com.basewebapp.platform` (solo se possiedi il dominio
  `basewebapp.com`)? Confermi che il package Java resta `com.basewebapp.platform.ai`? →
  **`io.github.salvatorevallone.basewebapp`**; il package Java resta `com.basewebapp.platform.ai`.
- [x] **D3** — Licenza dell'intero repository: Apache-2.0 (raccomandata) o un'altra? → **Apache-2.0**.
- [x] **D4** — Tag `starter-vX.Y.Z` con versione scritta nel pom e ritorno a `0.1.1-SNAPSHOT` dopo
  la release: va bene? → **Sì**, come raccomandato.
- [x] **D5** — Revisore obbligatorio (tu) sull'environment `maven-central`, più un ruleset sui tag
  `starter-v*`? → **Sì**, come raccomandato.
- [x] **D6** — CHANGELOG nello starter senza GitHub Release automatica: va bene? → **Sì**, come
  raccomandato.
- [x] **D7** — Quale nome e quale URL vanno in `<developer>`? (Raccomandazione: nome come sul
  profilo GitHub, URL del profilo, nessuna email.) → **Come raccomandato**: id e nome dell'account
  GitHub, URL del profilo, nessuna email.
- [x] **Decisione precedente** — Confermi che, se scegli Central, la riga *Publishing artefatti* di
  `piattaforma-base.md` §1 cambia per gli artefatti Maven, mentre GHCR resta per l'immagine e
  GitHub Packages resta per un'eventuale libreria npm? → **Sì**, revisione confermata con D1.
