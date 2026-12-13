# B3e2 — Testi brevi non tradotti

**Stato:** approvata (2026-12-13: D1–D5 come raccomandato) · **Ambito:** framework · **Autore:** analista · **Data:** 2026-12-13

## Contesto e obiettivo

Passo 5 di `docs/sviluppo-autonomo.md` §2.1, nato dalla decisione D4 di `specs/B3e-etichette/`.
Il controllo `node .claude/skills/etichette-i18n/controlla-i18n.mjs` (eseguito il 2026-12-13 sul
branch `claude/dreamy-hamilton-a5adm7`, allineato a `main`) esce con **exit 0**, senza avvisi e con 2
eccezioni motivate applicate. Non segnala però i valori `it` identici a `en` **sotto le 3 parole**,
esclusi dall'avviso per scelta: oggi sono **71**, in 10 file. Alcuni sono legittimi ("ID", "Email",
"p95"), altri sono testi rimasti in inglese ("Refresh list", "Bad request.", "Invalid ID").

La revisione di B3e ha lasciato inoltre tre punti sullo script e sui file:

1. **Eccezioni dichiarate ma mai applicate.** Lo script filtra per numero di parole *prima* di
   consultare le eccezioni: una voce breve scritta in `eccezioni-i18n.json` non è né applicata né
   segnalata come non valida. Oggi non succede, ma succederebbe appena si registrano i testi brevi.
2. **File di eccezioni accanto allo script.** Lo script accetta la radice del progetto da analizzare
   come argomento, ma legge le eccezioni da `.claude/skills/etichette-i18n/`: su un consumer
   applicherebbe le eccezioni di baseWebApp.
3. **Ordine delle chiavi in `it/settings.json`**: `form.button` e `form.language` sono invertite
   rispetto a `en/settings.json`.

Infine il controllo non gira in CI: lo eseguono solo gli agenti.

**Obiettivo:** ogni valore `it` identico a `en`, di qualunque lunghezza, è tradotto oppure ha un
motivo scritto e controllato dallo script; le eccezioni appartengono al progetto analizzato; il
controllo, se l'utente lo decide (D3), blocca la CI.

## Requisiti

- R1 — Tradurre le voci marcate **traduci** nella tabella *Esito dei 71 valori*, con i testi della
  sezione *Testi e chiavi i18n*.
- R2 — Per le voci marcate **dubbio**, applicare l'esito scelto dall'utente in D2 (la tabella riporta
  la raccomandazione).
- R3 — Registrare le voci marcate **lascia** (e i dubbi lasciati) come eccezioni motivate, con il
  motivo della tabella *Motivi standard*.
- R4 — Lo script considera nell'avviso "valori identici" tutti i valori `it` identici a `en`, senza
  soglia di parole (decisione D1), così ogni eccezione dichiarata è applicata o segnalata.
- R5 — Lo script legge le eccezioni dal progetto analizzato, in
  `<radice>/src/main/webapp/i18n/eccezioni-i18n.json` (decisione D4); il file accanto allo script
  viene rimosso e il suo contenuto migra nel nuovo.
- R6 — Opzione `--rigoroso`: exit 1 anche se l'avviso "valori identici" ha voci, se ci sono eccezioni
  rifiutate o non più valide. Senza l'opzione l'exit code resta quello di oggi (decisione D3).
- R7 — La CI esegue il controllo con `--rigoroso` nel job `frontend` (decisione D3).
- R8 — In `it/settings.json` le chiavi di `settings.form` seguono l'ordine di `en/settings.json`.
- R9 — Correggere i testi `it` rimasti in inglese o tradotti male che lo script non vede perché non
  identici a `en`, elencati in *Testi non identici* (decisione D5).
- R10 — Non rinominare né cancellare chiavi, e non toccare i file `en`.

### Esito dei 71 valori

Elenco ottenuto confrontando le chiavi di `src/main/webapp/i18n/{en,it}/*.json` con la stessa regola
dello script (esclusi i segnaposto `jhipster-needle`), ma senza soglia di parole. "Uso" dice dove
compare il testo; "—" vuol dire nessun uso statico nei template (chiave dinamica o non usata).
Colonna **Motivo**: codice della tabella *Motivi standard* per le voci da lasciare, proposta per i
dubbi.

| # | Chiave | File `it` | en = it | Uso | Esito | Proposta `it` / Motivo |
|---|--------|-----------|---------|-----|-------|------------------------|
| 1 | `baseWebApp.adminAuthority.home.title` | `adminAuthority.json` | Authorities | `authority.html`, titolo di pagina | lascia | M5 |
| 2 | `baseWebApp.adminAuthority.home.refreshListLabel` | `adminAuthority.json` | Refresh list | `authority.html` | traduci | Aggiorna lista |
| 3 | `baseWebApp.adminAuthority.detail.title` | `adminAuthority.json` | Authority | `authority-detail.html` | lascia | M5 |
| 4 | `baseWebApp.adminAuthority.name` | `adminAuthority.json` | Name | dettaglio e modifica authority | traduci | Nome |
| 5 | `error.http.400` | `error.json` | Bad request. | dinamica (`error.http.<status>`) | traduci | Richiesta non valida. |
| 6 | `global.title` | `global.json` | BaseWebApp | navbar, titolo della pagina | lascia | M1 |
| 7 | `global.menu.home` | `global.json` | Home | navbar | lascia | M3 |
| 8 | `global.menu.entities.adminAuthority` | `global.json` | Authority | navbar | lascia | M5 |
| 9 | `global.menu.account.password` | `global.json` | Password | navbar, reset password | lascia | M3 |
| 10 | `global.menu.admin.apidocs` | `global.json` | API | navbar, rotte admin | lascia | M2 |
| 11 | `global.menu.admin.database` | `global.json` | Database | — | lascia | M3 |
| 12 | `global.form.currentpassword.label` | `global.json` | Current password | `password.html` | traduci | Password attuale |
| 13 | `global.form.currentpassword.placeholder` | `global.json` | Current password | `password.html` | traduci | Password attuale |
| 14 | `global.form.email.label` | `global.json` | Email | registrazione, impostazioni | lascia | M3 |
| 15 | `global.field.id` | `global.json` | ID | — | lascia | M2 |
| 16 | `global.ribbon.dev` | `global.json` | Development | dinamica (`page-ribbon.ts`) | traduci | Sviluppo |
| 17 | `entity.action.open` | `global.json` | Open | — | traduci | Apri |
| 18 | `entity.action.show` | `global.json` | Show {{otherEntity}} | — | traduci | Mostra {{otherEntity}} |
| 19 | `entity.filters.clear` | `global.json` | Clear filter | `shared/filter/filter.html` | traduci | Rimuovi filtro |
| 20 | `error.idnull` | `global.json` | Invalid ID | — (chiave di errore JHipster) | traduci | ID non valido |
| 21 | `health.stacktrace` | `health.json` | Stacktrace | modale health | lascia | M4 |
| 22 | `health.indicator.ssl` | `health.json` | SSL | dinamica (`health.indicator.<nome>`) | lascia | M2 |
| 23 | `health.indicator.mail` | `health.json` | Email | dinamica | lascia | M3 |
| 24 | `health.indicator.livenessState` | `health.json` | Liveness state | dinamica | **dubbio** | Raccomandato: traduci, "Stato di liveness" |
| 25 | `health.indicator.readinessState` | `health.json` | Readiness state | dinamica | **dubbio** | Raccomandato: traduci, "Stato di readiness" |
| 26 | `health.indicator.ping` | `health.json` | Application | dinamica | traduci | Applicazione |
| 27 | `health.indicator.db` | `health.json` | Database | dinamica | lascia | M3 |
| 28 | `health.status.UNKNOWN` | `health.json` | UNKNOWN | dinamica (`health.status.<stato>`) | traduci | SCONOSCIUTO |
| 29 | `health.status.OUT_OF_SERVICE` | `health.json` | OUT_OF_SERVICE | dinamica | traduci | FUORI SERVIZIO |
| 30 | `home.github` | `home.json` | GitHub | `home.html` | lascia | M1 |
| 31 | `login.form.password` | `login.json` | Password | `login.html` | lascia | M3 |
| 32 | `metrics.jvm.threads.title` | `metrics.json` | Threads | `jvm-threads.html` | **dubbio** | Raccomandato: traduci, "Thread" |
| 33 | `metrics.jvm.threads.runnable` | `metrics.json` | Runnable | `jvm-threads.html` | lascia | M6 |
| 34 | `metrics.jvm.threads.timedwaiting` | `metrics.json` | Timed waiting | `jvm-threads.html` | lascia | M6 |
| 35 | `metrics.jvm.threads.waiting` | `metrics.json` | Waiting | `jvm-threads.html` | lascia | M6 |
| 36 | `metrics.jvm.threads.blocked` | `metrics.json` | Blocked | `jvm-threads.html` | lascia | M6 |
| 37 | `metrics.jvm.threads.dump.title` | `metrics.json` | Threads dump | `metrics-modal-threads.html` | traduci | Dump dei thread |
| 38 | `metrics.jvm.threads.dump.id` | `metrics.json` | Id:␠ | — | lascia | M2 |
| 39 | `metrics.jvm.threads.dump.blockedtime` | `metrics.json` | Blocked Time | `metrics-modal-threads.html` | **dubbio** | Raccomandato: lascia, M6 |
| 40 | `metrics.jvm.threads.dump.blockedcount` | `metrics.json` | Blocked Count | `metrics-modal-threads.html` | **dubbio** | Raccomandato: lascia, M6 |
| 41 | `metrics.jvm.threads.dump.waitedtime` | `metrics.json` | Waited Time | `metrics-modal-threads.html` | **dubbio** | Raccomandato: lascia, M6 |
| 42 | `metrics.jvm.threads.dump.waitedcount` | `metrics.json` | Waited Count | `metrics-modal-threads.html` | **dubbio** | Raccomandato: lascia, M6 |
| 43 | `metrics.jvm.threads.dump.lockname` | `metrics.json` | Lock name | `metrics-modal-threads.html` | traduci | Nome del lock |
| 44 | `metrics.jvm.threads.dump.stacktrace` | `metrics.json` | Stacktrace | — | lascia | M4 |
| 45 | `metrics.jvm.gc.title` | `metrics.json` | Garbage collections | `metrics-garbagecollector.html` | lascia | M4 |
| 46 | `metrics.jvm.http.code.ok` | `metrics.json` | Ok | — | lascia | M2 |
| 47 | `metrics.servicesstats.table.count` | `metrics.json` | Count | `metrics-garbagecollector.html` | traduci | Numero |
| 48 | `metrics.servicesstats.table.mean` | `metrics.json` | Mean | `metrics-garbagecollector.html` | traduci | Media |
| 49 | `metrics.servicesstats.table.min` | `metrics.json` | Min | GC, datasource | lascia | M2 |
| 50 | `metrics.servicesstats.table.max` | `metrics.json` | Max | GC | lascia | M2 |
| 51 | `metrics.servicesstats.table.p50` | `metrics.json` | p50 | GC, datasource | lascia | M7 |
| 52 | `metrics.servicesstats.table.p75` | `metrics.json` | p75 | GC, datasource | lascia | M7 |
| 53 | `metrics.servicesstats.table.p95` | `metrics.json` | p95 | GC, datasource | lascia | M7 |
| 54 | `metrics.servicesstats.table.p99` | `metrics.json` | p99 | GC, datasource | lascia | M7 |
| 55 | `metrics.cache.gets` | `metrics.json` | Cache Gets | `metrics-cache.html` | lascia | M4 (come `hitPercent` in B3e) |
| 56 | `metrics.cache.puts` | `metrics.json` | Cache Puts | `metrics-cache.html` | lascia | M4 |
| 57 | `metrics.cache.removals` | `metrics.json` | Cache Removals | `metrics-cache.html` | lascia | M4 |
| 58 | `metrics.datasource.name` | `metrics.json` | Pool usage | — | traduci | Utilizzo del pool |
| 59 | `metrics.datasource.count` | `metrics.json` | Count | `metrics-datasource.html` | traduci | Numero |
| 60 | `metrics.datasource.mean` | `metrics.json` | Mean | `metrics-datasource.html` | traduci | Media |
| 61 | `metrics.datasource.min` | `metrics.json` | Min | — | lascia | M2 |
| 62 | `metrics.datasource.max` | `metrics.json` | Max | `metrics-datasource.html` | lascia | M2 |
| 63 | `metrics.datasource.p50` | `metrics.json` | p50 | — | lascia | M7 |
| 64 | `metrics.datasource.p75` | `metrics.json` | p75 | — | lascia | M7 |
| 65 | `metrics.datasource.p95` | `metrics.json` | p95 | — | lascia | M7 |
| 66 | `metrics.datasource.p99` | `metrics.json` | p99 | — | lascia | M7 |
| 67 | `sessions.table.useragent` | `sessions.json` | User Agent | — | lascia | M4 |
| 68 | `userManagement.home.refreshListLabel` | `user-management.json` | Refresh list | `user-management.html` | traduci | Aggiorna lista |
| 69 | `userManagement.id` | `user-management.json` | ID | `user-management-update.ts` | lascia | M2 |
| 70 | `userManagement.login` | `user-management.json` | Login | lista, dettaglio e modifica utente | **dubbio** | Raccomandato: traduci, "Nome utente" |
| 71 | `userManagement.email` | `user-management.json` | Email | dettaglio e modifica utente | lascia | M3 |

`␠` = spazio finale, da preservare.

**Totali:** 21 **traduci**, 42 **lascia**, 8 **dubbi**. Con le raccomandazioni di D2: 25 da tradurre
e 46 da lasciare. Con le 2 eccezioni già esistenti (`metrics.cache.hitPercent`,
`metrics.cache.missPercent`) il file di eccezioni avrà **48** voci.

### Motivi standard

Il motivo è obbligatorio per ogni voce del file di eccezioni (lo script rifiuta le voci senza). Per
leggibilità e controllo si usano questi testi, uguali per tutte le voci dello stesso gruppo:

| Codice | Motivo (testo da scrivere nel file) | Voci |
|--------|-------------------------------------|------|
| M1 | Nome proprio di prodotto o servizio | 6, 30 |
| M2 | Sigla o abbreviazione uguale in italiano | 10, 15, 22, 38, 46, 49, 50, 61, 62, 69 |
| M3 | Parola inglese d'uso corrente in italiano, già usata negli altri testi italiani | 7, 9, 11, 14, 23, 27, 31, 71 |
| M4 | Termine tecnico lasciato in inglese, coerente con le voci vicine dello stesso blocco | 21, 44, 45, 55, 56, 57, 67 |
| M5 | Termine di dominio di Spring Security, lasciato in inglese e al maschile come deciso in B3e | 1, 3, 8 |
| M6 | Nome di uno stato o di un campo dei thread della JVM (Thread.State, ThreadInfo) | 33–36 (e 39–42 se D2 accetta la raccomandazione) |
| M7 | Percentile, notazione statistica uguale in italiano | 51–54, 63–66 |

Le 2 eccezioni di B3e mantengono il loro motivo attuale.

### Testi non identici (R9, decisione D5)

Lo script non li vede perché `it` è diverso da `en`, ma sono testi rimasti in inglese o tradotti
male, trovati classificando i 71 valori. Tutti in `metrics.json`:

| Chiave | en | it oggi | Problema | it (proposta) |
|--------|----|---------|----------|---------------|
| `metrics.jvm.threads.dump.show` | Show Stacktrace | Show | inglese, e accorciato | Mostra stacktrace |
| `metrics.jvm.threads.dump.hide` | Hide Stacktrace | Hide | inglese, e accorciato | Nascondi stacktrace |
| `metrics.jvm.http.title` | HTTP requests (time in milliseconds) | Richieste HTTP (eventi al secondo) | significato diverso: la tabella mostra tempi in ms | Richieste HTTP (tempo in millisecondi) |
| `metrics.jvm.http.table.mean` | Mean | Mediana | la mediana non è la media; in `metrics-request.html` la colonna mostra `mean` | Media |

`metrics.jvm.http.table.average` ("Average" → "Media") resta com'è: non è usata nei template.
`metrics.cache.hits`/`misses`/`evictions` ("Hits", "Misses", "Evictions", in `en` con il prefisso
"Cache") restano: sono gli stessi termini tecnici lasciati in B3e.

## Fuori ambito

- Valori `it` diversi da `en` ma rimasti in inglese, oltre ai 4 di *Testi non identici*: non c'è un
  modo deterministico di trovarli, e una ricerca a mano su tutti i file è un altro step.
- Modifiche ai testi `en`, alle chiavi, ai template e ai `messages_*.properties` (il backend non ha
  valori identici da valutare: B3e l'ha già rivisto).
- Le chiavi che lo step **B4f** (`specs/B4f-management-info/`, in scrittura in parallelo) dovesse
  aggiungere: valgono per loro le regole nuove, se B3e2 viene mergiato prima (vedi *Rischi*).
- Aggiornare il registro e la tabella di `docs/sviluppo-autonomo.md`: lo fa chi chiude lo step.

## Criteri di accettazione

- **AC1** — Dato il branch dello step, quando si esegue
  `node .claude/skills/etichette-i18n/controlla-i18n.mjs`, allora l'output non contiene sezioni di
  chiavi mancanti o di disparità, né le sezioni "valori identici", "eccezioni rifiutate" o "eccezioni
  non più valide", e l'exit code è 0.
- **AC2** — Dato lo stesso controllo, quando lo si esegue, allora la riga "Eccezioni motivate
  applicate" dichiara tante eccezioni quante sono le voci "lascia" finali più le 2 di B3e (48 con le
  raccomandazioni di D2), e fra queste ci sono voci di una sola parola (`global.field.id`,
  `metrics.servicesstats.table.p95`).
- **AC3** — Dati i file `it` toccati, quando si leggono le chiavi marcate "traduci" (più i dubbi
  tradotti in D2), allora hanno i valori della sezione *Testi e chiavi i18n*, con il segnaposto
  `{{otherEntity}}` preservato, e nessuna chiave `it` è identica a `en` senza un'eccezione.
- **AC4** — Dato `it/settings.json`, quando si confronta l'elenco ordinato delle chiavi con
  `en/settings.json`, allora le chiavi sono le stesse e nello stesso ordine (`language` prima di
  `button`).
- **AC5** — Dato un progetto sintetico con `.yo-rc.json` e file `en`/`it` ma senza
  `src/main/webapp/i18n/eccezioni-i18n.json`, quando si esegue lo script passando la sua radice,
  allora nessuna eccezione è applicata (quelle di baseWebApp non vengono lette) e i valori identici
  compaiono nell'avviso. Dato baseWebApp, il file `.claude/skills/etichette-i18n/eccezioni-i18n.json`
  non esiste più e le eccezioni stanno in `src/main/webapp/i18n/eccezioni-i18n.json`.
- **AC6** — Dato un valore `it` fittizio di una sola parola identico a `en` e non registrato, quando
  si esegue lo script, allora compare nell'avviso "valori identici". Data un'eccezione fittizia per
  una chiave breve con valore identico, allora è contata fra le applicate; con valore non più
  identico, compare fra le "eccezioni non più valide". Le voci fittizie sono poi rimosse.
- **AC7** — Dato uno degli stati di AC6 (avviso non vuoto, eccezione rifiutata o non più valida),
  quando si esegue lo script con `--rigoroso`, allora l'exit code è 1 e l'output dice quale regola
  lo ha causato; senza `--rigoroso` l'exit code è 0. Sullo stato pulito di AC1, con `--rigoroso`
  l'exit code è 0. Le chiavi dinamiche non incidono mai sull'exit code.
- **AC8** — Dato `.github/workflows/ci.yml`, quando si legge il job `frontend`, allora ha un passo
  che esegue lo script con `--rigoroso`; e la CI della PR dello step è verde.
- **AC9** — Dato il build di produzione (`npm run webapp:build:prod`), quando si cerca nell'output il
  testo di un motivo (es. "Percentile, notazione statistica"), allora non si trova: il file di
  eccezioni non finisce nel bundle servito al browser.
- **AC10** — Dato il diff dello step, quando lo si guarda per file, allora tocca solo
  `src/main/webapp/i18n/it/**`, `src/main/webapp/i18n/eccezioni-i18n.json`,
  `.claude/skills/etichette-i18n/**`, `.claude/skills/verifica/SKILL.md`, `.github/workflows/ci.yml`
  e `specs/B3e2-testi-brevi/**`; in più, dopo la revisione (2026-12-13), le righe B3e2 di
  `docs/sviluppo-autonomo.md` e `.claude/agents/etichette.md` e `revisore.md` allineati a `--rigoroso`.
  Nessun file `en` modificato, nessuna chiave rinominata o rimossa.
- **AC11** — Dati i file modificati, quando si eseguono `npm run prettier:check` e `npm run lint`,
  allora passano entrambi.
- **AC12** — (se D5 = sì) Dato `it/metrics.json`, quando si leggono le 4 chiavi di *Testi non
  identici*, allora hanno i valori proposti.

## Impatti

| Area | Impatto | Riferimento |
|------|---------|-------------|
| API (`/api/v1`, errori RFC 7807) | Nessuno sul contratto. Cambia solo la traduzione italiana di `error.http.400` (chiave restituita nel problem+json) e di `error.idnull` | `docs/convenzioni-api.md` §2 |
| Modello dati / JDL | Nessuno | — |
| Sicurezza (accessi, log, dati sensibili) | Nessuno. Il file di eccezioni non contiene dati sensibili e non è servito al browser (AC9: il plugin `build-plugins/i18n-esbuild.ts` unisce solo `i18n/<lingua>/*.json`, e `src/main/webapp/i18n` non è fra gli `assets` di `angular.json`) | — |
| Frontend | Solo testi in `src/main/webapp/i18n/it/*.json` (`adminAuthority`, `error`, `global`, `health`, `metrics`, `user-management`, `settings`) e il nuovo `src/main/webapp/i18n/eccezioni-i18n.json`. Nessun template o componente. Il nuovo file cambia l'hash `I18N_HASH` (calcolato su tutti i `*.json` della cartella): effetto solo sulla cache dei bundle di lingua | |
| Strumenti e CI | `controlla-i18n.mjs` (soglia, percorso delle eccezioni, `--rigoroso`), `SKILL.md` di `etichette-i18n` e riga i18n di `verifica`, un passo nel job `frontend` di `ci.yml` | skill `etichette-i18n`, `verifica` |
| Consumer | Lo script letto da un consumer usa le eccezioni del consumer (R5). Un consumer che copia lo script senza il file vede l'avviso completo: è il comportamento voluto | |
| Starter AI/ML | Nessuno | — |

## Testi e chiavi i18n

Lingue del progetto: `en` (nativa, **invariata**) e `it`. Nessuna chiave nuova: si cambiano solo
valori `it` esistenti.

### Da tradurre (R1)

| Chiave | File `it` | en | it (proposta) |
|--------|-----------|----|---------------|
| `baseWebApp.adminAuthority.home.refreshListLabel` | `adminAuthority.json` | Refresh list | Aggiorna lista |
| `baseWebApp.adminAuthority.name` | `adminAuthority.json` | Name | Nome |
| `error.http.400` | `error.json` | Bad request. | Richiesta non valida. |
| `global.form.currentpassword.label` | `global.json` | Current password | Password attuale |
| `global.form.currentpassword.placeholder` | `global.json` | Current password | Password attuale |
| `global.ribbon.dev` | `global.json` | Development | Sviluppo |
| `entity.action.open` | `global.json` | Open | Apri |
| `entity.action.show` | `global.json` | Show {{otherEntity}} | Mostra {{otherEntity}} |
| `entity.filters.clear` | `global.json` | Clear filter | Rimuovi filtro |
| `error.idnull` | `global.json` | Invalid ID | ID non valido |
| `health.indicator.ping` | `health.json` | Application | Applicazione |
| `health.status.UNKNOWN` | `health.json` | UNKNOWN | SCONOSCIUTO |
| `health.status.OUT_OF_SERVICE` | `health.json` | OUT_OF_SERVICE | FUORI SERVIZIO |
| `metrics.jvm.threads.dump.title` | `metrics.json` | Threads dump | Dump dei thread |
| `metrics.jvm.threads.dump.lockname` | `metrics.json` | Lock name | Nome del lock |
| `metrics.servicesstats.table.count` | `metrics.json` | Count | Numero |
| `metrics.servicesstats.table.mean` | `metrics.json` | Mean | Media |
| `metrics.datasource.name` | `metrics.json` | Pool usage | Utilizzo del pool |
| `metrics.datasource.count` | `metrics.json` | Count | Numero |
| `metrics.datasource.mean` | `metrics.json` | Mean | Media |
| `userManagement.home.refreshListLabel` | `user-management.json` | Refresh list | Aggiorna lista |

### Dubbi, se D2 accetta la raccomandazione di tradurli (R2)

| Chiave | File `it` | en | it (proposta) |
|--------|-----------|----|---------------|
| `health.indicator.livenessState` | `health.json` | Liveness state | Stato di liveness |
| `health.indicator.readinessState` | `health.json` | Readiness state | Stato di readiness |
| `metrics.jvm.threads.title` | `metrics.json` | Threads | Thread |
| `userManagement.login` | `user-management.json` | Login | Nome utente |

Note sul tono e sulla terminologia, ricavate dai testi esistenti:

- "Aggiorna lista": `health.refresh.button` e `metrics.refresh.button` sono già "Aggiorna".
- "Apri", "Mostra …", "Rimuovi filtro" sono etichette di azione, come "Visualizza" e "Rimuovi tutti
  i filtri" (`entity.filters.clearAll`, tradotta in B3e): la regola contro l'imperativo riguarda le
  istruzioni nei messaggi, non i pulsanti.
- "Password attuale" segue "Nuova password" (`global.form.newpassword.label`).
- "SCONOSCIUTO" e "FUORI SERVIZIO" in maiuscolo come "DISPONIBILE" e "NON DISPONIBILE" dello stesso
  blocco `health.status`.
- "Numero" segue `metrics.jvm.http.table.count`; "Media" è la traduzione corretta di *mean* (vedi
  *Testi non identici*).
- "Thread" invariabile al plurale, come in `metrics.jvm.threads.unavailable` ("Il dump dei thread").
  Stesso criterio per "Dump dei thread".
- "Stato di liveness/readiness": come "Tempo medio di get" in B3e, si traduce la frase e si tiene il
  termine tecnico (sonde di Kubernetes/Spring Boot).
- "Nome utente" per `userManagement.login`: è il campo username; `global.form.username.label` è
  "Utente" e `register.json` usa "Il nome utente".

### File di eccezioni (R3, R5)

Nuovo file `src/main/webapp/i18n/eccezioni-i18n.json`, nello stesso formato di oggi
(`{ "it": { "<chiave>": "<motivo>" } }`), con le 2 voci di B3e e le voci "lascia" della tabella
*Esito*, ciascuna con il testo del suo codice in *Motivi standard*. Ordine: per file e poi nell'ordine
del file `it`, per rendere facili le revisioni. Esempio delle prime voci:

```json
{
  "it": {
    "baseWebApp.adminAuthority.home.title": "Termine di dominio di Spring Security, lasciato in inglese e al maschile come deciso in B3e",
    "baseWebApp.adminAuthority.detail.title": "Termine di dominio di Spring Security, lasciato in inglese e al maschile come deciso in B3e",
    "global.title": "Nome proprio di prodotto o servizio"
  }
}
```

## Rischi e decisioni

- **Ordine di lavoro fra etichette e coder.** Lo script nuovo (T5) senza il file nuovo (T4) mostra
  tutte le 73 voci nell'avviso; il file nuovo senza lo script nuovo non viene letto. Nessun problema
  finché il controllo finale (T9) gira dopo entrambi.
- **Parallelo con B4f.** Se B4f aggiunge chiavi `it`/`en` (per esempio in `global.json` per la
  versione nella navbar), può toccare gli stessi file. Con `--rigoroso` in CI, una chiave nuova di
  B4f con valore identico a `en` e senza eccezione rende rossa la CI dello step che viene mergiato per
  secondo. Mitigazione: chi mergia per secondo riesegue il controllo e traduce o registra.
- **Rigenerazione JHipster.** Può riscrivere i file `it` e annullare le traduzioni; con D3 = C la CI
  lo intercetta. Il file di eccezioni non è un file di JHipster e non viene toccato.
- **File di eccezioni lungo (48 voci).** È il prezzo dell'opzione D1-A; i motivi standard lo rendono
  leggibile, e lo script segnala le voci che diventano inutili.
- **"Home", "Password", "Email", "Database" lasciati.** Alternativa scartata: "Pagina iniziale",
  "Parola d'ordine", "Posta elettronica", "Base dati". Sono parole d'uso comune in italiano e i testi
  italiani esistenti le usano già ("la tua email", "Nuova password", "home page").
- **Stati dei thread lasciati in inglese.** Alternativa scartata: "Eseguibile", "In attesa",
  "Bloccato". Sono i nomi di `Thread.State` che chi legge un thread dump cerca, e la riga dello stack
  trace accanto resta comunque in inglese.

## Decisioni da prendere (l'utente sceglie)

- [ ] **D1 — Soglia delle 3 parole nell'avviso "valori identici".**
  - **A (raccomandata):** togliere la soglia: ogni valore `it` identico a `en` è nell'avviso, a meno
    di un'eccezione motivata. Ogni eccezione dichiarata è quindi applicata o segnalata (risolve il
    punto 1 della revisione di B3e), e una chiave breve nuova non tradotta si vede subito.
  - B: tenere la soglia; tradurre i testi di questa spec e documentare i "lascia" solo qui. Scartata
    perché le regressioni brevi future restano invisibili; servirebbe comunque correggere lo script
    perché un'eccezione breve dichiarata sia contata (o segnalata come superflua).
  - C: togliere la soglia ma ammettere, oltre alle eccezioni per chiave, un elenco di **valori**
    invarianti ("Email", "ID", "p95": ~20 valori invece di 48 chiavi). Scartata: un valore ammesso
    vale anche per chiavi future dove andrebbe tradotto (es. "Login" come azione e non come campo), e
    lo script diventa più complesso.
- [ ] **D2 — Gli 8 dubbi.** Raccomandazione: tradurre `livenessState`, `readinessState`,
  `metrics.jvm.threads.title`, `userManagement.login` (testi in *Dubbi*), lasciare i 4 campi del
  thread dump (`blockedtime`, `blockedcount`, `waitedtime`, `waitedcount`) con il motivo M6.
  Alternativa: lasciarli tutti e 8 (registrati come eccezioni) o tradurli tutti (per i 4 campi:
  "Tempo bloccato", "Numero di blocchi", "Tempo in attesa", "Numero di attese").
- [ ] **D3 — Controllo in CI.**
  - A: nessun passo in CI (oggi). Scartata: le regressioni si vedono solo se un agente esegue lo
    script.
  - B: passo in CI senza opzioni: blocca solo le chiavi mancanti e le disparità; gli avvisi restano
    avvisi.
  - **C (raccomandata):** passo in CI con `--rigoroso` (R6, R7): blocca anche valori identici non
    motivati ed eccezioni rifiutate o non più valide. Senza l'opzione, in locale lo script resta
    informativo come oggi. Il passo va nel job `frontend` dopo `actions/setup-node` e **prima** di
    `npm ci` (lo script non ha dipendenze: fallisce in pochi secondi).
  - Alternativa scartata a C: rendere rigoroso il comportamento predefinito. Cambierebbe l'exit code
    che B3e ha tenuto invariato e che gli agenti `etichette` e `revisore` interpretano oggi come
    "manca una chiave".
- [ ] **D4 — Dove registrare le eccezioni.**
  - A: lasciarle in `.claude/skills/etichette-i18n/eccezioni-i18n.json`. Scartata: legate allo
    script e non al progetto analizzato (punto 2 della revisione di B3e); su un consumer sarebbero
    sbagliate.
  - **B (raccomandata):** `<radice>/src/main/webapp/i18n/eccezioni-i18n.json`, accanto ai testi che
    descrive. È nella proprietà dell'agente `etichette` (che lo aggiorna insieme alle traduzioni, senza
    passare dal coder), non finisce nel bundle (AC9) e JHipster non lo genera né lo cancella.
  - C: un file nella radice del progetto (`eccezioni-i18n.json`). Scartata: aggiunge un file alla
    radice e non ha un proprietario chiaro fra gli agenti.
- [ ] **D5 — I 4 testi non identici di `metrics.json`** (*Testi non identici*): includerli nello
  step? Raccomandato **sì**: costano 4 righe nello stesso file e "Mediana" e "eventi al secondo" danno
  un'informazione sbagliata a chi legge le metriche. Alternativa: rimandarli a uno step di revisione
  generale dei testi `it`.

## Domande aperte

Nessuna oltre alle decisioni D1–D5. La spec resta in `bozza` fino all'approvazione dell'utente; i
task sono scritti per le opzioni raccomandate e vanno aggiornati dall'analista se l'utente ne sceglie
altre.
