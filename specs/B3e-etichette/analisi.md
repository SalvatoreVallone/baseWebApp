# B3e — Etichette i18n

**Stato:** approvata · **Ambito:** framework · **Autore:** analista · **Data:** 2026-12-05

## Contesto e obiettivo

Passo 1 di `docs/sviluppo-autonomo.md` §2.1, ed è anche il primo giro completo degli agenti
(analista → utente → etichette → revisore). Il controllo
`node .claude/skills/etichette-i18n/controlla-i18n.mjs` (eseguito il 2026-12-05 sul branch
`claude/dreamy-hamilton-a5adm7`) esce con **exit 1** e riporta:

- 3 chiavi presenti in `en` e assenti in `it/user-management.json`: `userManagement.home.notFound`,
  usata in `src/main/webapp/app/entities/admin/user-management/list/user-management.html:29` (in
  italiano oggi la lista utenti vuota mostra il testo di fallback inglese), `userManagement.id` e
  `userManagement.imageUrl`;
- 17 valori `it` identici a `en`, segnalati come "probabilmente non tradotti";
- inoltre `login.messages.error.ratelimited` (introdotta in B2b) usa l'imperativo, mentre la skill
  `etichette-i18n` prescrive la forma impersonale.

**Obiettivo:** il controllo esce con 0 chiavi mancanti (exit 0), e ogni testo `it` rimasto identico
a `en` ha un motivo scritto (termine tecnico, non un'omissione).

## Requisiti

- R1 — Aggiungere in `src/main/webapp/i18n/it/user-management.json` le 3 chiavi mancanti, nella stessa
  posizione che hanno in `en/user-management.json`.
- R2 — Tradurre le 15 voci della tabella *Esito delle 17 voci* marcate **traduci**, con i testi
  proposti nella sezione *Testi e chiavi i18n*.
- R3 — Lasciare invariate le 2 voci marcate **lascia** (`metrics.cache.hitPercent`,
  `metrics.cache.missPercent`), con il motivo riportato qui e nel file di eccezioni letto dallo
  script (R7).
- R4 — Riscrivere `login.messages.error.ratelimited` (`it`) nella forma impersonale.
- R5 — Non rinominare né cancellare chiavi, e non toccare i file `en`: questa spec cambia solo testi
  italiani.
- R6 — Correggere i problemi del backend `messages_it.properties` elencati nella sezione *Backend*
  (decisione D2).
- R7 — Lo script di controllo accetta un file di eccezioni motivate,
  `.claude/skills/etichette-i18n/eccezioni-i18n.json`, e lo applica all'avviso "valori identici"
  (decisione D1).
- R8 — Correggere i 4 testi `it` all'imperativo scritti da JHipster e i 2 refusi elencati nella
  sezione *Imperativi e refusi del frontend* (decisione D3).

### Esito delle 17 voci

Ognuna è definita nei file `it` indicati. "Uso" dice dove compare il testo, per capirne il peso.

| # | Chiave | File `it` | Uso | Esito | Motivo |
|---|--------|-----------|-----|-------|--------|
| 1 | `baseWebApp.adminAuthority.home.notFound` | `adminAuthority.json` | `entities/admin/authority/list/authority.html:29` | traduci | Frase, non termine tecnico. Si tiene "Authority" (al maschile), come il resto del file |
| 2 | `error.http.405` | `error.json` | dinamica: `ExceptionTranslator` restituisce `error.http.<status>` | traduci | Messaggio di errore mostrato all'utente |
| 3 | `error.http.500` | `error.json` | dinamica, come sopra | traduci | Idem |
| 4 | `error.concurrencyFailure` | `error.json` | `ErrorConstants.ERR_CONCURRENCY_FAILURE` | traduci | Idem |
| 5 | `error.validation` | `error.json` | `ErrorConstants.ERR_VALIDATION` | traduci | Idem |
| 6 | `entity.validation.patternLogin` | `global.json` | `user-management-update.html:26` | traduci | Messaggio di validazione; i vicini sono già in italiano |
| 7 | `entity.filters.set` | `global.json` | `shared/filter/filter.html:3` | traduci | Frase |
| 8 | `entity.filters.clearAll` | `global.json` | `shared/filter/filter.html:5` (title dell'icona) | traduci | Etichetta di azione: come gli altri pulsanti (`Visualizza`, `Accedi`) |
| 9 | `error.idnotfound` | `global.json` | nessun uso statico nel frontend (chiave di errore JHipster) | traduci | Messaggio di errore |
| 10 | `error.file.could.not.extract` | `global.json` | `core/util/data-util.service.ts:72` | traduci | Idem |
| 11 | `error.file.not.image` | `global.json` | `core/util/data-util.service.ts:54` | traduci | Idem; il segnaposto `{{ fileType }}` resta |
| 12 | `metrics.cache.hitPercent` | `metrics.json` | `metrics-cache.html:16` (intestazione di colonna) | **lascia** | Termine tecnico delle cache, coerente con le voci vicine già lasciate in inglese ("Hits", "Misses", "Cache Gets", "Cache Puts"); "Percentuale di successi" sarebbe meno chiaro per chi legge le metriche |
| 13 | `metrics.cache.missPercent` | `metrics.json` | `metrics-cache.html:17` | **lascia** | Come la voce 12 |
| 14 | `metrics.cache.averageGetTime` | `metrics.json` | nessun uso nei template | traduci | "Average … time" è una frase; restano in inglese solo i nomi delle operazioni (get, put, remove), come in "Cache Gets" |
| 15 | `metrics.cache.averagePutTime` | `metrics.json` | nessun uso nei template | traduci | Come la voce 14 |
| 16 | `metrics.cache.averageRemoveTime` | `metrics.json` | nessun uso nei template | traduci | Come la voce 14 |
| 17 | `register.messages.validate.login.pattern` | `register.json` | `account/register/register.html:75` | traduci | Le chiavi vicine sono già in italiano ("Il nome utente …") |

Totale: 15 da tradurre, 2 da lasciare. Dopo B3e l'avviso "valori identici" non riporta nessuna voce:
le voci 12 e 13 sono eccezioni motivate (R7).

### Backend (`src/main/resources/i18n/messages_it.properties`)

Il controllo non segnala niente sul backend: 14 chiavi usate e 14 definite, nessuna disparità
`en`/`it`, nessun testo rimasto in inglese. Ci sono però problemi **analoghi** di tono e qualità,
che lo script non può vedere:

| Chiave | Oggi | Problema |
|--------|------|----------|
| `email.activation.text1` | "…, clicca sul link qui sotto per attivare:" | imperativo; manca l'oggetto ("attivarlo") |
| `email.creation.text1` | "L'account baseWebApp è stato attivato, clicca sul link qui sotto per accedere:" | imperativo; significato diverso da `en` ("has been **created**") |
| `email.reset.text1` | "E' stata richiesta …, clicca sul seguente URL per ripristinarlo:" | imperativo; "E'" al posto di "È"; "ripristinarlo" si riferisce all'account, mentre va reimpostata la password |
| `error.subtitle` | " E' stato riscontrato un errore." | spazio iniziale nel valore; "E'" al posto di "È" |
| `email.signature` | "baseWebApp." | in `en` è "baseWebApp Team." |

`messages.properties` (fallback) e `messages_en.properties` sono identici e non vanno toccati.
Proposte nella sezione *Testi e chiavi i18n*; incluse nello step (decisione D2).

## Fuori ambito

- Valori `it` identici a `en` sotto le 3 parole, che lo script non segnala per scelta: oggi sono 70.
  Molti sono legittimi ("ID", "Email", "p95", "Stacktrace"), alcuni no ("Refresh list", "Bad
  request.", "Invalid ID", "Clear filter", "Current password", "Open", "Development"). Vanno nello
  step separato **B3e2**, a bassa priorità e dopo B4, con un elenco "traduci/lascia" come in questa
  spec (decisione D4).
- Modifiche ai testi `en`, alle chiavi o ai template.
- Aggiornare la nota "Eccezione da correggere" nella skill `etichette-i18n` dopo la correzione di
  `ratelimited`. Non è nella proprietà di `etichette`: la fa chi chiude lo step, insieme al registro
  di `docs/sviluppo-autonomo.md`.

## Criteri di accettazione

- **AC1** — Dato il branch dello step, quando si esegue
  `node .claude/skills/etichette-i18n/controlla-i18n.mjs`, allora l'output non contiene né la sezione
  "usate ma assenti" né la sezione "presenti in 'en' ma non in 'it'", e l'exit code è 0.
- **AC2** — Dato `it/user-management.json`, quando lo si confronta con `en/user-management.json`,
  allora le chiavi sono le stesse e sono nello stesso ordine, e i valori di `home.notFound`, `id` e
  `imageUrl` sono quelli della sezione *Testi*.
- **AC3** — Dato lo stesso controllo, quando lo si esegue, allora la sezione "valori identici a
  'en'" non compare e lo script dichiara 2 eccezioni motivate (`metrics.cache.hitPercent`,
  `metrics.cache.missPercent`). Le 15 voci "traduci" hanno i valori della sezione *Testi*.
- **AC4** — Dato `it/login.json`, quando si legge `login.messages.error.ratelimited`, allora il testo
  non contiene verbi all'imperativo e usa la forma "Si prega di …", come
  `login.messages.error.authentication`.
- **AC5** — Dato il diff dello step, quando lo si guarda per file, allora tocca solo
  `src/main/webapp/i18n/it/**`, `src/main/resources/i18n/messages_it.properties` e
  `.claude/skills/etichette-i18n/` (script, file di eccezioni, `SKILL.md`). Nessuna chiave è rinominata o rimossa, nessun file
  `en` è modificato, e tutti i segnaposto (`{{ fileType }}`, `<strong>`) sono preservati.
- **AC6** — Dati i file modificati, quando si eseguono `npm run prettier:check` e `npm run lint`,
  allora passano entrambi.
- **AC7** — Dato `messages_it.properties`, quando lo si legge, allora non
  contiene "clicca", "E'" né valori con spazi iniziali, e ha le stesse chiavi di
  `messages_en.properties`. Il controllo i18n non riporta disparità nel backend.
- **AC8** — Dato il file di eccezioni con una voce la cui chiave non esiste più o
  il cui valore `it` non è più identico a `en`, quando si esegue lo script, allora la voce compare in
  una sezione di avviso "eccezioni non più valide" e l'exit code non cambia. Data una voce senza
  motivo, lo script la rifiuta con un errore.
- **AC9** — Dati `it/register.json`, `it/reset.json`, `it/error.json` e `it/user-management.json`,
  quando si leggono le 6 chiavi della sezione *Imperativi e refusi del frontend*, allora hanno i
  valori proposti: nessuna istruzione all'imperativo, niente "qusta" né "Sono stato aggiornati".

## Impatti

| Area | Impatto | Riferimento |
|------|---------|-------------|
| API (`/api/v1`, errori RFC 7807) | Nessuno sul contratto. Cambiano solo le traduzioni italiane delle chiavi `error.*` che il problem+json restituisce (`error.http.*`, `error.concurrencyFailure`, `error.validation`) | `docs/convenzioni-api.md` §2 |
| Modello dati / JDL | Nessuno | — |
| Sicurezza (accessi, log, dati sensibili) | Nessuno. Il messaggio di rate limit cambia solo nella forma; il contenuto resta lo stesso (nessun dettaglio su soglie o tempi) | `docs/sicurezza.md` §4.1 |
| Frontend | Solo i file `src/main/webapp/i18n/it/*.json` (`user-management`, `adminAuthority`, `error`, `global`, `metrics`, `register`, `reset`, `login`). Nessun template o componente | |
| Backend | Solo `messages_it.properties` (testi delle mail e della pagina di errore) | |
| Strumenti | `.claude/skills/etichette-i18n/controlla-i18n.mjs`, nuovo `eccezioni-i18n.json`, sezione *Controllo* di `SKILL.md` | skill `etichette-i18n` |
| Starter AI/ML | Nessuno | — |

## Testi e chiavi i18n

Le lingue del progetto sono `en` (nativa) e `it`. Per tutte le voci `en` **non cambia**: si riporta
solo come riferimento.

### Chiavi mancanti in `it` (R1)

| Chiave | en | it | Dove |
|--------|----|----|------|
| `userManagement.home.notFound` | No user found | Nessun utente trovato | `user-management/list/user-management.html:29`; in `home`, dopo `createOrEditLabel` |
| `userManagement.id` | ID | ID | colonne e dettaglio utente; prima di `login`. Identico a `en` e a `global.field.id` ("ID"): legittimo, sotto la soglia dell'avviso |
| `userManagement.imageUrl` | Image | Immagine | dopo `email` |

### Testi da tradurre (R2)

| Chiave | en | it (proposta) |
|--------|----|---------------|
| `baseWebApp.adminAuthority.home.notFound` | No Authorities found | Nessun Authority trovato |
| `error.http.405` | The HTTP verb you used is not supported for this URL. | Il metodo HTTP utilizzato non è supportato per questo URL. |
| `error.http.500` | Internal server error. | Errore interno del server. |
| `error.concurrencyFailure` | Another user modified this data at the same time as you. Your changes were rejected. | Un altro utente ha modificato questi dati nello stesso momento. Le tue modifiche sono state rifiutate. |
| `error.validation` | Validation error on the server. | Errore di validazione sul server. |
| `entity.validation.patternLogin` | This field can only contain letters, digits and e-mail addresses. | Questo campo può contenere solo lettere, cifre e indirizzi email. |
| `entity.filters.set` | Following filters are set | Sono attivi i seguenti filtri |
| `entity.filters.clearAll` | Clear all filters | Rimuovi tutti i filtri |
| `error.idnotfound` | ID cannot be found | ID non trovato |
| `error.file.could.not.extract` | Could not extract file | Impossibile estrarre il file |
| `error.file.not.image` | File was expected to be an image but was found to be "{{ fileType }}" | Il file doveva essere un'immagine, invece è di tipo "{{ fileType }}" |
| `metrics.cache.averageGetTime` | Average get time (µs) | Tempo medio di get (µs) |
| `metrics.cache.averagePutTime` | Average put time (µs) | Tempo medio di put (µs) |
| `metrics.cache.averageRemoveTime` | Average remove time (µs) | Tempo medio di remove (µs) |
| `register.messages.validate.login.pattern` | Your username is invalid. | Il nome utente non è valido. |

Note sul tono:

- "Rimuovi tutti i filtri" è l'etichetta di un'azione (title di un'icona), non un'istruzione: segue
  i pulsanti esistenti ("Visualizza", "Accedi", "Crea Account"). La regola contro l'imperativo
  della skill riguarda le istruzioni nei messaggi.
- In `error.file.not.image` le virgolette interne restano escapate (`\"{{ fileType }}\"`), come oggi.
- "Authority" resta in inglese e al maschile, come in `adminAuthority.json` ("Genera un nuovo
  Authority") e in `global.menu.entities.adminAuthority`.

### Testi da lasciare (R3)

| Chiave | en = it | Motivo |
|--------|---------|--------|
| `metrics.cache.hitPercent` | Cache Hit % | Termine tecnico; coerente con "Hits", "Cache Gets" lasciati in inglese nello stesso blocco |
| `metrics.cache.missPercent` | Cache Miss % | Come sopra |

### Tono (R4)

| Chiave | en | it oggi | it (proposta) |
|--------|----|---------|---------------|
| `login.messages.error.ratelimited` | *(invariato)* | `<strong>Troppi tentativi!</strong> L'accesso è stato temporaneamente bloccato. Attendi qualche minuto e riprova.` | `<strong>Troppi tentativi!</strong> L'accesso è stato temporaneamente bloccato. Si prega di attendere qualche minuto e riprovare.` |

### Imperativi e refusi del frontend (R8)

| Chiave | File `it` | en | it oggi | it (proposta) |
|--------|-----------|----|---------|---------------|
| `register.messages.success` | `register.json` | `<strong>Registration saved!</strong> Please check your email for confirmation.` | `<strong>La registrazione account è stata salvata!</strong> Controlla la tua email per confermare.` | `<strong>La registrazione account è stata salvata!</strong> Si prega di controllare la tua email per confermare.` |
| `register.messages.error.fail` | `register.json` | `<strong>Registration failed!</strong> Please try again later.` | `<strong>La registrazione dell'account è fallita!</strong> Riprova più tardi.` | `<strong>La registrazione dell'account è fallita!</strong> Si prega di riprovare più tardi.` |
| `reset.request.messages.info` | `reset.json` | Enter the email address you used to register | Inserisci l'indirizzo email utilizzato per la registrazione | Si prega di inserire l'indirizzo email utilizzato per la registrazione |
| `reset.request.messages.success` | `reset.json` | Check your email for details on how to reset your password. | Controlla la tua email per i dettagli su come reimpostare la password. | Si prega di controllare la tua email per i dettagli su come reimpostare la password. |
| `error.http.403` | `error.json` | You are not authorized to access this page. | Non si dispongono i privilegi sufficienti per accedere a qusta pagina. | Non si dispone dei privilegi sufficienti per accedere a questa pagina. |
| `userManagement.updated` | `user-management.json` | A user is updated with identifier {{ param }} | Sono stato aggiornati i dati dell'utente identificato da {{ param }} | Sono stati aggiornati i dati dell'utente identificato da {{ param }} |

"Si prega di … la tua email" unisce la forma impersonale ai possessivi in seconda persona, come
`login.messages.error.authentication` e le regole di tono della skill.

### File di eccezioni (R7)

`.claude/skills/etichette-i18n/eccezioni-i18n.json`, contenuto iniziale:

```json
{
  "it": {
    "metrics.cache.hitPercent": "Termine tecnico delle cache, coerente con Hits/Misses/Cache Gets lasciati in inglese nello stesso blocco",
    "metrics.cache.missPercent": "Termine tecnico delle cache, coerente con Hits/Misses/Cache Gets lasciati in inglese nello stesso blocco"
  }
}
```

### Backend (R6)

File: `src/main/resources/i18n/messages_it.properties`. `en` e `messages.properties` invariati.

| Chiave | en | it (proposta) |
|--------|----|---------------|
| `error.subtitle` | Sorry, an error has occurred. | È stato riscontrato un errore. |
| `email.activation.text1` | Your baseWebApp account has been created, please click on the URL below to activate it: | Il tuo account baseWebApp è stato creato. Per attivarlo, si prega di aprire il link qui sotto: |
| `email.creation.text1` | Your baseWebApp account has been created, please click on the URL below to access it: | Il tuo account baseWebApp è stato creato. Per accedere, si prega di aprire il link qui sotto: |
| `email.reset.text1` | For your baseWebApp account a password reset was requested, please click on the URL below to reset it: | È stata richiesta la reimpostazione della password del tuo account baseWebApp. Per reimpostarla, si prega di aprire il link qui sotto: |
| `email.signature` | baseWebApp Team. | Il team di baseWebApp. |

Nota: il file è già in UTF-8 e contiene "è" scritta direttamente, quindi anche la "È" si scrive
direttamente, senza escape `È`.

## Rischi e decisioni

- **Tradurre le metriche "Average … time" invece di lasciarle.** Alternativa scartata: lasciarle
  come termini tecnici. Sono frasi, non sigle, e la proposta tiene in inglese solo il nome
  dell'operazione. Le chiavi oggi non sono usate in nessun template, quindi il rischio è nullo.
- **Lasciare "Cache Hit %" e "Cache Miss %".** Alternativa scartata: "% di successi in cache".
  Avrebbe reso incoerente una tabella che usa "Hits"/"Misses" in inglese, e tradurre tutto il
  blocco metriche è fuori ambito (D4).
- **Rigenerazione JHipster.** Una futura `jhipster` rigenerazione può riscrivere i file `it`
  generati e annullare le traduzioni. Il rischio esiste già oggi per tutte le traduzioni; il
  controllo i18n lo intercetta perché l'avviso riappare. Nessuna azione in B3e.
- **Messaggi di errore 405/500 e concorrenza.** Il testo cambia solo per gli utenti con lingua `it`;
  il frontend usa la chiave e non il testo, quindi i test `alert-error.spec.ts`, che verificano la
  chiave, non cambiano.

## Decisioni dell'utente (ex domande aperte)

- [x] **D1 — Eccezioni motivate nello script: opzione A.** Un file versionato
  `.claude/skills/etichette-i18n/eccezioni-i18n.json` (`{ "<lingua>": { "<chiave>": "<motivo>" } }`).
  Lo script esclude dall'avviso le voci elencate e stampa quante ne ha escluse. Segnala in un avviso
  le eccezioni non più valide (chiave sparita o valore non più identico) e rifiuta le voci senza
  motivo. L'exit code non cambia. Il task va al `coder` (T5). Alternative scartate:
  - B, script invariato con 2 avvisi noti: chi esegue il controllo dovrebbe rivalutare ogni volta le
    stesse voci;
  - un marcatore dentro i JSON: JSON non ha commenti e la chiave finirebbe nel bundle servito al
    browser.
- [x] **D2 — Backend nello step: sì.** Le 5 correzioni di `messages_it.properties` (R6, AC7, T4).
- [x] **D3 — Imperativi e refusi del frontend: sì.** I 4 imperativi e i 2 refusi (R8, AC9, T6), con i
  testi della sezione *Imperativi e refusi del frontend*.
- [x] **D4 — Testi brevi non tradotti: step separato B3e2**, a bassa priorità e dopo B4. Fuori ambito
  qui; la roadmap la aggiorna il coordinatore.

## Domande aperte

Nessuna. La spec resta in `bozza` fino all'approvazione finale dell'utente.
