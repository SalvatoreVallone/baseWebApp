# B11 — Correzioni dell'audit

**Stato:** approvata · **Ambito:** framework · **Autore:** analista · **Data:** 2026-12-27

## Contesto e obiettivo

L'audit del 2026-12-20 (`docs/sviluppo-autonomo.md` §2.1, punto 13) e la scrittura dei Javadoc (B12) hanno
trovato difetti nella base, che ogni consumer eredita. Questa spec corregge quelli confermati da una prova e
scarta gli altri, con il motivo. Il ramo parte da B12b.

## Problemi e prove

*Provato* = riprodotto il 2026-12-27 su una copia dell'app, con PostgreSQL in Testcontainers e tre entità
generate, oppure con un test o uno script isolato. *Letto* = solo dal codice.

| # | Problema | Prova | Gravità | Esito |
|---|----------|-------|---------|-------|
| P1 | Email non inviate con `langKey` nullo | Provato: `POST /api/register` e reset → 500 nei test, dove l'invio è sincrono; l'utente resta salvato. In prod `@Async` nasconde l'errore (letto) | Alta | R1 |
| P2 | `langKey` non limitato alle lingue presenti | Provato: `zz` salvato, 201. `POST /api/account` senza `langKey` cancella la lingua salvata | Media | R1 |
| P3 | `ROLE_USER` eliminabile se non assegnato | Provato: 204; chi si registra dopo non ha ruoli. `ROLE_ADMIN` è già protetto (409) | Media | R2 |
| P4 | Nome dell'authority non validato | Provato: `""` e `A/B` si creano (201) e non si cancellano più (404 e 400); `A B` → 500 | Media | R3 |
| P5 | `PUT /api/admin/users` senza `authorities`, e `[null]` in PUT e POST | Provato: 500 in tutti e tre i casi | Bassa | R4 |
| P6 | `PUT /api/admin/users` senza `id` → 500 | Provato: risponde **404** | — | Scartato: già corretto |
| P7 | Password: 50 caratteri nei form, 72 byte nel backend | Provato: 72 caratteri ASCII accettati, e il login funziona; 40 lettere accentate (80 byte) → 400, mentre il form le accetta e mostra un errore generico | Media | R5 |
| P8 | `toLowerCase()` senza `Locale` | Provato: con lingua di sistema turca, registrare `TITI` → 500. 10 punti in `UserService` e `UserResource` | Bassa | R6 |
| P9 | Dettagli interni negli errori in prod | Provato: passano ancora host e porta del database, URL del servizio di inferenza, testo delle `NullPointerException`. I nomi di classe sono già coperti | Media | R7 |
| P10 | `ConcurrencyFailureException` come causa | Provato: chiave `error.concurrencyFailure` ma stato 500 | Bassa | R7 |
| P11 | `?sort=nonEsiste` nei CRUD generati | Provato: 500, con **due** eccezioni diverse: `PropertyReferenceException` e, per le entità con relazioni, `UnknownPathException` di Hibernate, che mostra anche la query | Media | R8 |
| P12 | Nessun limite su registrazione, reset e cambio password | Provato: 20 richieste → 20 email allo stesso indirizzo; 8 cambi password errati di fila senza blocco | Alta | R9, D1 |
| P13 | Il consiglio di `sicurezza.md` §4.1 (aggiungere `reset-password/init` a `login-rate-limit.paths`) **toglie** la protezione del login | Provato: il reset risponde sempre 200 e azzera il contatore. Alternandolo al login, 8 password errate senza blocco con soglia 3. Trovato in questa analisi | Alta per chi lo ha seguito | R9 |
| P14 | Percorso senza `/` iniziale in `login-rate-limit.paths` | Provato: ogni POST fallisce con `IllegalArgumentException` | Bassa | R10 |
| P15 | Segreti nei log `DEBUG` | Provato: chiave di attivazione da `User.toString()`, link di attivazione e reset da `MailService`. In dev `LoggingAspect` scrive anche password in chiaro, chiavi e token | Media; prod è a `INFO` | R11 |
| P16 | Cache `usersByEmail` mai letta; `/api/account` può mostrare dati vecchi | Provato: dopo una modifica fatta fuori da questa istanza, `/api/account` e il dettaglio utente mostrano i dati vecchi (la cache dura un'ora) | Bassa | R12 |
| P17 | Corsa in `removeNotActivatedUsers` | Provato: l'attivazione riesce durante la pulizia e l'account viene cancellato lo stesso | Media, rara | R13 |
| P18 | `trackTokenUnsupported` mai chiamato | Provato: token con `alg` `none`, `HS256` o `RS256` → metrica a 0 e una riga `ERROR` scritta a comando dal client | Bassa | R14 |
| P19 | `controlla-append-only.mjs`: due casi limite | Provato: un changelog modificato fuori da `changelog/`, `data/`, `fake-data/` passa; un cambio dei soli permessi è segnalato come modifica | Media / bassa | R15 |
| P20 | Starter: timeout ignorati | Provato: `read-timeout` 1 s, risposta dopo 4 s accettata | Media | R16, D2 |
| P21 | Starter: campo null nella risposta | Provato: `{"predictions":[],"model_version":null}` → `NullPointerException` | Media | R16, D2 |
| P22 | HTML generato con relazioni molti-a-molti non formattato | Provato: `prettier --check`, lo stesso comando della CI, fallisce su 2 file | Bassa | R17 |

## Requisiti

- **R1 Lingua.** Una lingua non presente nell'app non si salva: si usa la lingua base (`it-IT` → `it`), altrimenti
  `Constants.DEFAULT_LANGUAGE`. Nullo in creazione = default; nullo in modifica = resta quella salvata, come
  l'email. `MailService` applica la stessa regola, così ricevono le email anche gli utenti già salvati con
  lingua nulla o sconosciuta. Le lingue si ricavano dai file `i18n/messages_<lingua>.properties` nel classpath.
- **R2** `DELETE /api/authorities/ROLE_USER` risponde 400 con chiave `error.builtinauthority`, anche se il ruolo è
  assegnato. `ROLE_ADMIN` resta 409 `error.lastAdmin`.
- **R3** Il nome di una authority rispetta `^[_.-]*[A-Za-z0-9][A-Za-z0-9_.-]*$` (almeno una lettera o cifra: `.` e `..`
  si creerebbero ma non si potrebbero cancellare), massimo 50 caratteri, nell'entità e nel form. Il prefisso `ROLE_`
  non è obbligatorio.
- **R4** `authorities` con un elemento null → 400 di validazione. `PUT` senza `authorities` lascia i ruoli attuali,
  come l'email; il controllo dell'ultimo admin resta valido.
- **R5** I form della password accettano fino a 72 **byte** UTF-8, come il backend; il messaggio lo spiega.
- **R6** `toLowerCase(Locale.ENGLISH)` ovunque, come già in `User` e `DomainUserDetailsService`.
- **R7** In prod ogni errore con stato 500 o superiore ha il `detail` generico `Unexpected runtime exception`; restano
  i testi specifici già presenti e i `detail` scritti di proposito in un `ProblemDetailWithCause`. Il messaggio vero è nel
  log: `ERROR` con l'eccezione. Una causa `ConcurrencyFailureException` dà 409.
- **R8** Ordinare per una proprietà inesistente dà 400 con `detail` `Invalid sort property` in ogni profilo e una riga `WARN`
  senza la query. Un'eccezione che ha già scelto un altro stato lo mantiene.
- **R9** Nuovo limite `application.security.account-rate-limit` su `POST` di `/api/register`,
  `/api/account/reset-password/init`, `/api/account/reset-password/finish`, `/api/account/change-password`. Conta
  **ogni** richiesta, anche riuscita, per indirizzo del client e con contatore separato dal login. Oltre la
  soglia: 429 con `Retry-After`. Un percorso presente in entrambi gli elenchi segue solo questo limite, quindi
  non azzera più il contatore del login. Soglia: 10 richieste ogni 10 minuti (D1).
- **R9a** Una sola email di reset per account ogni 2 minuti (D1 = C), con durata configurabile
  (`application.security.password-reset-interval`, `0` per disattivarla). Entro l'intervallo `requestPasswordReset` non cambia
  chiave né data e non invia nulla: il link già inviato resta valido. Si legge da `resetKey` e `resetDate`, senza cambi allo
  schema, quindi vale con più istanze; dopo un reset completato (`resetKey` nulla) o con una `resetDate` nel futuro non
  c'è attesa. Riga bloccata durante il controllo, così due richieste insieme mandano una sola email. La risposta resta 200 in ogni caso, per non rivelare se
  l'account esiste; il messaggio della pagina dice di aspettare due minuti prima di riprovare.
- **R10** Un percorso non valido negli elenchi ferma l'avvio con un messaggio che nomina la proprietà.
- **R11** Nessuna chiave, password o token nei log scritti dal codice dell'app (`com.basewebapp`) a nessun livello, con i
  limiti del riconoscimento per nome (`sicurezza.md` §5.2); i log di Spring a `DEBUG` e `TRACE` sono esclusi.
  `User.toString()` senza chiave di attivazione, `MailService` senza contenuto, `LoggingAspect` con i valori sensibili sostituiti da `***`.
- **R12** Via le cache `usersByLogin` e `usersByEmail`, con lo svuotamento relativo, e il metodo mai usato
  `findOneWithAuthoritiesByEmailIgnoreCase`. `/api/account` legge dal database. Restano la cache di stato e
  ruoli (B9a) e quella di secondo livello di Hibernate.
- **R13** La pulizia notturna rilegge ogni utente con lock e cancella solo chi è ancora in attesa.
- **R14** Un token con algoritmo non ammesso incrementa `unsupported` e non scrive righe `ERROR`.
- **R15** Il controllo append-only protegge ogni file sotto `config/liquibase/` (`master.xml` mantiene le sue regole) e
  ignora un cambio dei soli permessi.
- **R16** Lo starter applica `connect-timeout` e `read-timeout`, e usa solo HTTP/1.1 (con `Upgrade: h2c` uvicorn perde il
  corpo della richiesta); un campo null fuori contratto resta in `raw()` come null.
- **R17** La guida fa formattare con Prettier anche l'HTML generato.

## Fuori ambito

- `admin`/`admin` in produzione (B10); permessi e ruoli configurabili (B9b, B9c).
- `GET /api/activate` nel rate limit: la chiave ha 20 caratteri casuali e la richiesta non calcola BCrypt né invia email.
- Email e login nei log `DEBUG`: resta la raccomandazione aperta di `sicurezza.md` §6.
- Lunghezza minima della password (4): cambiarla è una scelta di prodotto, non una correzione.
- Ordinamento con una funzione (`?sort=lower(id)`): resta 500; il caso riguarda solo gli admin.
- Righe già salvate (lingua `zz`, authority `""` o `A/B`): nessun changelog. La lingua si corregge al primo
  salvataggio; un'authority con un nome simile si toglie con una `DELETE` SQL.

## Criteri di accettazione

- **AC1** — Dato un utente con `langKey` nullo o `zz`, quando chiede il reset, allora l'email parte nella lingua di
  default. Lo stesso per la registrazione senza `langKey`.
- **AC2** — Quando si salva `it-IT`, `zz` o nessuna lingua in creazione, allora il database contiene `it`, `en`, `en`;
  in `POST /api/account` e `PUT /api/admin/users` senza `langKey` resta la lingua precedente.
- **AC3** — Dato `ROLE_USER` non assegnato, quando un admin lo elimina, allora riceve 400 `error.builtinauthority` e il
  ruolo esiste ancora.
- **AC4** — Quando un admin crea un'authority `""`, `A B`, `A/B`, `.` o `..`, allora riceve 400 e il form mostra il messaggio;
  `ROLE_EDITOR` e `invoices.read` si creano.
- **AC5** — Quando `authorities` contiene null, allora POST e PUT rispondono 400; un PUT senza `authorities` risponde
  200 e i ruoli non cambiano. Disattivare così l'unico admin resta 409.
- **AC6** — Data una password di 72 caratteri ASCII, allora i tre form la accettano; con 40 lettere accentate mostrano
  l'errore di lunghezza senza chiamare il server. Chi ha una password lunga entra e la cambia come prima.
- **AC7** — Data la lingua di sistema turca, quando si registra `TITI`, allora nasce l'utente `titi`.
- **AC8** — Dato il profilo prod, quando un 500 ha una causa con un host o un URL interno, allora il `detail` è
  `Unexpected runtime exception`; in dev resta il messaggio.
- **AC9** — Quando la causa è una `ConcurrencyFailureException`, allora lo stato è 409 con `error.concurrencyFailure`.
- **AC10** — Dato un CRUD generato con e senza relazioni, quando si ordina per `nonEsiste`, allora la risposta è 400 con
  `Invalid sort property`, senza nomi di classi né query, anche in dev.
- **AC11** — Quando lo stesso client supera la soglia sui percorsi di R9, anche con richieste tutte riuscite, allora
  riceve 429 con `Retry-After` e `message` `error.http.429`, e non parte nessuna email. Il login dello stesso client
  funziona ancora.
- **AC11a** — Quando si chiede due volte il reset per lo stesso account entro 2 minuti, anche insieme e da indirizzi diversi, allora
  parte una sola email, il suo link funziona ed entrambe le risposte sono 200. Passati i 2 minuti, o completato il reset, ne
  parte un'altra.
- **AC12** — Dato `reset-password/init` anche in `login-rate-limit.paths`, quando lo si alterna a login errati, allora il
  login si blocca alla soglia.
- **AC13** — Quando si supera la soglia nei form di registrazione, richiesta reset, nuova password e cambio password, allora si legge
  il messaggio sulle troppe richieste.
- **AC14** — Dato `api/authenticate` senza `/`, o `/api/{a` con la graffa non chiusa, allora l'app non parte e l'errore nomina la proprietà.
- **AC15** — Dati i log a `DEBUG` con `LoggingAspect` attivo, quando si eseguono registrazione, attivazione, login, reset e
  cambio password, allora nessuna riga contiene password, chiavi o token.
- **AC16** — Quando un utente cambia nel database senza passare dall'app, allora `GET /api/account` lo mostra subito.
- **AC17** — Quando un utente si attiva durante la pulizia notturna, allora il suo account resta.
- **AC18** — Quando arriva un token `none` o `HS256`, allora 401, metrica `unsupported` +1, nessuna riga `ERROR`.
- **AC19** — Il controllo append-only segnala una modifica a `config/liquibase/extra/x.xml` e accetta un cambio dei soli
  permessi.
- **AC20** — Dato `read-timeout` 1 s e un servizio che risponde dopo 4 s, allora arriva `InferenceException` prima dei 4 s;
  `model_version` null non dà errore ed è presente in `raw()`.
- **AC21** — Date entità con relazione molti-a-molti, seguendo la guida, `npm run prettier:check` passa.

## Impatti

| Area | Impatto | Riferimento |
|------|---------|-------------|
| API | 500 → 400, 409 o 200 nei casi di R2–R4, R7, R8; nuovo 429 su quattro percorsi. Nessun endpoint nuovo | `docs/convenzioni-api.md` §2, §3 |
| Modello dati / JDL | nessuno: niente changelog, niente JDL | — |
| Sicurezza | rate limit, log, dettagli degli errori, lettura di `/api/account` | `docs/sicurezza.md` §4.1, §4.2, §5.2 |
| Frontend | validatore dei byte in tre form; messaggio 429 in tre pagine; errore di pagina tolto dove il server rifiuta una modifica (utenti e ruoli); pattern nel form authority | — |
| Starter AI/ML | `0.1.1`; **serve una nuova release** per portare R16 ai consumer | README e CHANGELOG dello starter |
| Configurazione | `application.security.account-rate-limit.*` e variabili `ACCOUNT_RATE_LIMIT_*` in prod | `docs/deploy.md` §1 |

**Consumer (ristoWebApp).** Riceve tutto con `update-from-base`, starter escluso. Non usa fuori dai file della base i metodi e
le cache tolti; i suoi file della base sono precedenti a B9a e B12, quindi va aggiornata in ordine. Tre attenzioni:

- i test che chiamano molte volte registrazione e reset riceverebbero 429: il limite è spento in
  `src/test/resources/config/application.yml`, che arriva con l'aggiornamento;
- un consumer che mostra all'utente il messaggio di un'eccezione generica in prod vedrà il testo generico: per un
  messaggio voluto serve un errore proprio (`BadRequestAlertException` o simile);
- un consumer può aggiungere ai percorsi di R9 i propri `POST` pubblici.

## Testi e chiavi i18n

Tutte in `src/main/webapp/i18n/<lingua>/`. Nessuna chiave backend.

| Chiave | en | it | Dove |
|--------|----|----|------|
| `error.http.429` (nuova) | Too many requests. Please wait a few minutes and try again. | Troppe richieste. Si prega di attendere qualche minuto e riprovare. | `error.json`; registrazione, richiesta reset (avviso), nuova password, cambio password |
| `reset.request.messages.success` (testo cambiato) | Check your email for details on how to reset your password. If it does not arrive, wait two minutes before trying again. | Si prega di controllare la tua email per i dettagli su come reimpostare la password. Se non arriva, attendere due minuti prima di riprovare. | `reset.json`; richiesta reset |
| `error.builtinauthority` (nuova) | This authority is required by the application and cannot be deleted. | Questo ruolo è necessario all'applicazione e non può essere eliminato. | `error.json`; elenco delle authority |
| `entity.validation.patternAuthority` (nuova) | This field can only contain letters, digits, dots, hyphens and underscores, without spaces, and needs at least one letter or digit. | Questo campo può contenere solo lettere non accentate, cifre, punti, trattini e trattini bassi, senza spazi, con almeno una lettera o una cifra. | `global.json`, accanto a `patternLogin`; form authority |
| `global.messages.validate.newpassword.maxlength` (testo cambiato) | Your password is too long: at most 72 characters, fewer with accented letters or symbols. | La password è troppo lunga: al massimo 72 caratteri, meno se contiene lettere accentate o simboli. | `global.json`; tre form |
| `global.messages.validate.confirmpassword.maxlength` (testo cambiato) | Your confirmation password is too long: at most 72 characters, fewer with accented letters or symbols. | La password di conferma è troppo lunga: al massimo 72 caratteri, meno se contiene lettere accentate o simboli. | `global.json`; tre form |

## Rischi e decisioni

- **Lingua sconosciuta: si corregge, non si rifiuta.** Un 400 bloccherebbe la registrazione da un'app mobile con telefono in
  francese. Scartato anche un elenco in configurazione: andrebbe aggiornato a mano a ogni lingua nuova.
- **Password: si alzano i form, non si abbassa il backend.** Portare il backend a 50 rifiuterebbe password oggi valide,
  create via API. Il login accetta fino a 100 caratteri e non cambia.
- **Ordinamento: un punto solo, `ExceptionTranslator`.** Scartato un elenco di campi in ogni controller generato: andrebbe
  rifatto a ogni rigenerazione. Prototipo provato: 400 su tutte e tre le entità.
- **Cache degli utenti: si tolgono.** Correggere chiave e svuotamento lascerebbe comunque i dati vecchi con più istanze. Il costo
  è una query per ogni `GET /api/account` e dettaglio utente. Prototipo provato, anche con `jhipster jdl`: non le rimette.
- **Pulizia notturna.** Si riusa `lockUserByActivationKey`: la condizione è rivalutata dopo l'attesa. Prototipo provato: l'account
  attivato resta.
- **Limite separato dal login.** Aggiungere i percorsi all'elenco del login non funziona: le riuscite non si contano e azzerano
  il contatore (P13). La logica delle finestre si condivide, l'API di `LoginRateLimiter` non cambia. Valgono i limiti noti di
  `sicurezza.md` §4.1: memoria per istanza, stesso indirizzo dietro un NAT.
- **Timeout dello starter nell'auto-configuration, non nel costruttore dell'adapter**, che sovrascriverebbe il client finto dei
  test (`MockRestServiceServer`). Effetto: per gli adapter `platform.ai.rest` una request factory messa dall'applicazione sul
  `RestClient.Builder` non vale più; chi ne ha bisogno definisce un proprio `InferenceProvider`. Un'inferenza oltre 30 secondi,
  oggi accettata, fallisce finché non si alza `read-timeout`: va scritto nel CHANGELOG.
- **Rigenerazione.** `UserRepository`, `MailService`, `LoggingAspect`, `SecurityMetersService`, `Authority`, `AdminUserDTO` e i form
  sono di JHipster: si aggiungono all'elenco dei file modificati a mano in `sicurezza.md` §4.2.

## Domande aperte

Decise dall'utente il 2026-12-28: **D1 = C**, **D2 = A**.

- [x] **D1 — Soglia per registrazione, reset e cambio password.** Chi la supera non può registrarsi, chiedere il reset o
  cambiare la password fino alla fine della finestra; chi condivide la stessa rete condivide la soglia.
  - **A (raccomandata)** — 10 richieste ogni 10 minuti per indirizzo, modificabili con variabili d'ambiente. Basta a più persone
    sulla stessa rete e riduce un attacco da un solo indirizzo a 60 email l'ora.
  - **B** — 5 ogni 10 minuti: dimezza le email, ma pochi clienti sullo stesso Wi-Fi possono bloccarsi a vicenda.
  - **C** — A, più una sola email di reset ogni 2 minuti per account: protegge anche da attacchi con molti indirizzi, ma chi non
    riceve l'email e riprova subito non ne riceve un'altra: la pagina ora lo dice (R9a).
- [x] **D2 — Release dello starter.** Le correzioni P20 e P21 arrivano ai consumer solo con una nuova versione su Maven Central, che
  una volta pubblicata non si può ritirare. Oggi né la base né ristoWebApp configurano un servizio di inferenza reale.
  - **A (raccomandata)** — pubblicare `0.1.1` dopo il merge, poi una piccola PR che aggiorna la versione nella base: la versione
    pubblicata promette timeout che non applica.
  - **B** — correggere ora e pubblicare alla prima necessità: nessun lavoro in più, ma chi usa `0.1.0` resta senza timeout.
