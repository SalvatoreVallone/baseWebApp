# B10 — Utenti predefiniti in produzione

**Stato:** approvata · **Ambito:** framework · **Autore:** analista · **Data:** 2026-12-28

## Contesto e obiettivo

Il changelog iniziale carica `data/user.csv` in ogni ambiente: anche in produzione nascono `admin`/`admin`
(amministratore) e `user`/`user`. Oggi li ferma solo una procedura manuale (`docs/deploy.md` §1.5): chi la salta mette
online un'app che chiunque può amministrare. Ogni consumer eredita il problema. Voce B10 di
`docs/sviluppo-autonomo.md` §2.1; il ramo parte da B11.

Obiettivo: in produzione l'app non accetta mai richieste finché esiste un account attivo con una di queste password.

## Prove

*Provato* il 2026-12-28 con il jar `-Pprod` (backend, senza frontend) e PostgreSQL 18.7 in Docker, su una copia. Il prototipo è una
classe eseguita all'avvio (R1). *Letto* = solo dal codice.

| # | Caso | Esito |
|---|------|-------|
| P1 | Oggi, database nuovo, profilo `prod` | Login `admin`/`admin` e `user`/`user` → 200; con il token di `admin`, `GET /api/admin/users` → 200 |
| P2 | Prototipo, database nuovo, variabile assente, vuota o corta | L'app esce con codice 1 e un messaggio che nomina la variabile. Tomcat non apre la porta, gli account non cambiano, il valore non è nel log |
| P3 | Prototipo, variabile valida | `admin`/`admin` e `user`/`user` → 401, `admin` con la nuova password → 200. `id`, `created_by` e ruoli invariati; password assente dal log |
| P4 | Riavvio senza variabile, o con un altro valore | Parte; la password in uso non cambia |
| P5 | Database già installato con `admin`/`admin` | Come P2 e P3 |
| P6 | Token di `admin` emesso **prima** del cambio password | Resta valido: 200. Cambiare la password non basta su un'app già esposta |
| P7 | Un altro admin attivo, nessuna variabile | Parte; `admin` e `user` disattivati |
| P8 | `admin` rinominato, con password ancora `admin` | Riconosciuto dall'id 1 e trattato come P2 e P3 |
| P9 | Due istanze insieme con password diverse, schema già presente, 3 volte | Entrambe partono; una sola scrive e la sua password vale per tutte |
| P10 | Due istanze insieme su un database **vuoto** | A volte una esce: Liquibase non crea due volte `databasechangelog`. L'errore arriva prima del nuovo controllo, quindi non dipende da B10. Con più ripetizioni succede anche senza B10: 2 volte su 15, contro 3 su 15 con B10 |
| P11 | Recupero: `RESET` al posto dell'hash, con l'app accesa | Nessuno entra (401); al riavvio con la variabile vale la nuova password |
| P12 | Password con `$` | `ab$cd` arriva intera se passata direttamente. `${…}` viene sostituito da Spring; nel file `.env` Compose sostituisce anche `$cd` |
| P13 | Profilo `dev` | `admin`/`admin` e `user`/`user` → 200, come oggi |
| P14 | Tempo di avvio | Nessuna differenza misurabile (circa 7–9 s con e senza) |

In produzione non c'è un server di posta (`deploy.md` §1.7): un link di reset per email non può creare il primo accesso.

## Requisiti

- **R1 Controllo all'avvio.** Solo con il profilo `prod`, dopo Liquibase e **prima** che il server web apra la porta
  (`SmartInitializingSingleton`; un `ApplicationRunner` girerebbe a porta già aperta). Si ripete a ogni avvio, quindi copre anche
  il ripristino di un vecchio backup. *Dalla revisione:* con `SPRING_PROFILES_ACTIVE` vuota l'immagine partiva in `dev`, senza
  il controllo: l'entrypoint usa `prod`. Se non resta nessun admin attivo l'app parte e scrive un WARN con il rimando alla guida.
- **R2 Password predefinita.** L'account ha id 1 o 2, oppure login `admin` o `user`, e la sua password è `admin` o `user`,
  verificata con `PasswordEncoder`. Nessun hash copiato nel codice.
- **R3 Amministratore attivo con password predefinita.**
  - Con `INITIAL_ADMIN_PASSWORD`: riceve quella password e resta attivo. Se sono più d'uno, vale per quello con id più basso;
    gli altri seguono R4.
  - Senza variabile, ma con un altro admin attivo che ha una password propria: segue R4.
  - Senza variabile e senza altri admin: **l'app non parte** e il messaggio dice quale variabile impostare (D1, D2).
- **R4 Ogni altro account con password predefinita**, anche già disattivato: password casuale mai mostrata e account
  disattivato. Riattivarlo non riapre `user`/`user` (D3).
- **R5 Valore della variabile.** Da 12 caratteri a 72 byte, senza caratteri di controllo; da file si toglie il fine riga finale, LF o CRLF. Se serve e non è valido, l'app non parte. Se non serve viene
  ignorato: la variabile si può togliere dopo il primo avvio.
- **R6 Recupero.** Se un admin attivo ha `RESET` al posto dell'hash, riceve `INITIAL_ADMIN_PASSWORD`; senza variabile l'app non
  parte. `RESET` non è un hash valido, quindi nel frattempo nessuno entra e l'app può restare accesa.
- **R7 Istanze insieme.** Una transazione unica, con il lock di `lockAuthority(ROLE_ADMIN)` usato per l'ultimo admin (B9a), poi
  ogni account letto con `lockUser` prima di controllarlo. R3 e R4 cancellano anche una richiesta di reset in corso.
- **R8 Log.** Solo id dell'utente e azione: mai password, login o email.
- **R9 Dati.** Nessun changelog nuovo o modificato: `user.csv` resta com'è e sviluppo e test continuano con `admin`/`admin`.
- **R10 Configurazione.** La variabile arriva all'app con entrambi i target di `deploy.md`, anche da file
  (`INITIAL_ADMIN_PASSWORD_FILE`). Nel compose di produzione è facoltativa: serve solo al primo avvio.
- **R11 Documentazione.** Il primo avvio non richiede più tunnel SSH o proxy per cambiare la password.
- **R12 Suggerimento nelle pagine pubbliche** *(aggiunto durante lo sviluppo, 2026-12-28)*. Home e registrazione mostravano a
  chiunque, anche in produzione, di provare `admin`/`admin` e `user`/`user`. In produzione resta solo il link per accedere; vale
  "produzione" anche finché `/management/info` non ha risposto o se non dice il profilo. In sviluppo e test non cambia nulla.

## Fuori ambito

- Password deboli in generale: il minimo resta 4 caratteri. Se un admin sceglie di nuovo `admin`, il controllo lo trova al
  riavvio successivo.
- Revoca dei token al cambio password (`sicurezza.md` §6) e server di posta in produzione.
- Login ed email iniziali diversi da `admin` e `admin@localhost`: si cambiano dall'app.
- Corsa di Liquibase su un database vuoto (P10): al primo avvio si usa una sola istanza.

## Criteri di accettazione

- **AC1** — Dato `prod` e un database nuovo, quando manca `INITIAL_ADMIN_PASSWORD` o è vuota, allora l'app termina con codice
  diverso da 0, nomina la variabile e non apre la porta; gli account non cambiano.
- **AC2** — Dato lo stesso database, quando la variabile è valida, allora `admin`/`admin` e `user`/`user` rispondono 401,
  `admin` entra con la nuova password e ha `ROLE_ADMIN`, `user` risulta disattivato.
- **AC3** — Data una variabile di 11 caratteri o di 73 byte, quando serve, allora l'app non parte; il valore non è nel log.
- **AC4** — Dato un admin con password propria, quando l'app riparte senza variabile o con un valore diverso o non valido,
  allora parte e nessun account cambia.
- **AC5** — Dato un database già installato con `admin`/`admin` attivo, allora valgono AC1 e AC2 senza cambiare `id`,
  `created_by` e ruoli.
- **AC6** — Dato un altro admin attivo con password propria, quando manca la variabile, allora l'app parte, `admin` è
  disattivato e la sua password non è più `admin`.
- **AC7** — Dato l'account 1 rinominato con password `admin`, allora è trattato come in AC1 e AC2.
- **AC8** — Dato `user` già disattivato con password `user`, quando l'app parte e un admin lo riattiva, allora `user`/`user`
  risponde 401.
- **AC9** — Dati due avvii concorrenti con password diverse, allora entrambi terminano senza errore e vale una sola password.
- **AC10** — Dato un admin attivo con `password_hash = 'RESET'`, quando l'app parte con la variabile, allora entra con quella
  password; senza variabile l'app non parte.
- **AC11** — Dati i profili di sviluppo e test, allora `admin`/`admin` e `user`/`user` funzionano come oggi.
- **AC12** — Dati i log di un avvio riuscito e di uno fallito, allora non contengono la password iniziale.
- **AC13** — Data una PR, allora il job `image` verifica AC1 su un database nuovo e lancia lo smoke test con
  `--default-accounts` nello scenario server; `verifica-consumer.sh` lo lancia sul consumer creato.
- **AC14** — Data `docs/deploy.md`, allora descrive primo avvio, aggiornamento di un'app già installata e recupero, e
  `INITIAL_ADMIN_PASSWORD` è nella tabella delle variabili; `controlla-append-only.mjs` è verde.
- **AC15** *(aggiunto durante lo sviluppo)* — Data la build di produzione, quando si aprono home e registrazione in `it` e `en`,
  allora non compaiono gli account predefiniti e c'è il link per accedere, senza frasi a metà; con il profilo `dev` il
  suggerimento c'è ancora.

## Impatti

| Area | Impatto | Riferimento |
|------|---------|-------------|
| API (`/api/v1`, errori RFC 7807) | Nessuno | — |
| Modello dati / JDL | Nessuno: cambiano solo valori di `jhi_user`, all'avvio | `docs/guida-entita-jdl.md` §3 |
| Sicurezza (accessi, log, dati sensibili) | Chiude l'accesso con credenziali note. Nuovo segreto, usato una sola volta | `docs/sicurezza.md` §4, §6, §8 |
| Configurazione e deploy | `application.security.initial-admin-password`, letta in `application-prod.yml` da `INITIAL_ADMIN_PASSWORD`; `compose.yml`, `.env.example`, `entrypoint.sh`, `app.yml`, workflow `image` e `smoke` | `docs/deploy.md` §1.2, §1.5, §2.4, §2.6, §3.4–§3.6 |
| Frontend | `home` e `register`: suggerimento degli account predefiniti solo fuori produzione (R12) | `ProfileService`, come `navbar.ts` |
| Starter AI/ML | Nessuno | — |
| Consumer | Ricevono tutto con `update-from-base`. Prima di aggiornare un'app installata va impostata la variabile, se `admin` ha ancora la password predefinita | `docs/create-app.md` §4, §5 |

### ristoWebApp

Letto dalla copia locale: stesso `user.csv`, più un changelog che mette in italiano i due account; non va cambiato nulla. La sua
base è precedente a B9a, da cui il controllo dipende: deve ricevere anche B9a e B11. Non è in produzione, quindi al primo deploy
basta la variabile, in ognuno dei due ambienti previsti (sito e anteprima). Da ricordare nella sua spec F6.

## Testi e chiavi i18n

Nessuna chiave nuova: per R12 il link usa `login.title` ("Accedi", "Sign in"), già presente. Gli unici testi nuovi sono messaggi di avvio, in inglese come tutti i log.

| Caso | Testo |
|------|-------|
| Variabile mancante | `The administrator still has the default password: set INITIAL_ADMIN_PASSWORD, check that it reaches the application and start again. See docs/deploy.md` |
| Recupero senza variabile | `An administrator is waiting for a new password: set INITIAL_ADMIN_PASSWORD, check that it reaches the application and start again. See docs/deploy.md` |
| Valore non valido | `INITIAL_ADMIN_PASSWORD must have at least 12 characters, at most 72 bytes and no control characters such as line endings` |
| Nessun admin attivo (WARN) | `There is no active administrator: nobody can manage the users. See docs/deploy.md` |

## Rischi e decisioni

- **Controllo in Java, non solo un changelog `context="prod"`.** Un changelog può disattivare i due account, ma non calcolare
  l'hash di una password ricevuta: resterebbe da creare il primo admin.
- **Modificare `user.csv` o caricarlo solo in sviluppo: scartato.** Viola append-only e non corregge i database esistenti.
- **Rifiutare solo il login con password predefinite: scartato.** Su un database nuovo nessuno potrebbe entrare.
- **La variabile è leggibile da chi amministra il server** (`docker inspect`, `.env`). Vale solo finché la password non cambia:
  la guida chiede di cambiarla dopo il primo accesso e di togliere la variabile. Chi legge `.env` ha già la password del database.
- **Caratteri speciali (P12).** La guida genera il valore con `openssl rand -hex 16`, che non contiene `$`.
- **App già esposta con `admin`/`admin`.** I token emessi restano validi fino a 30 giorni (P6). La guida aggiunge: cambiare il
  segreto JWT, che chiude tutte le sessioni, e controllare l'elenco degli amministratori.
- **`src/main/docker/app.yml` usa `prod`** e smetterebbe di partire: richiede `INITIAL_ADMIN_PASSWORD` a chi lo lancia. Un valore di
  esempio nel file sarebbe un'altra password nota.
- **Script `ci:e2e:*` di `package.json`.** Usano `prod`, ma nel repo non ci sono test e2e e nessun workflow li chiama. Chi li
  aggiunge imposta la variabile e la password dei test. Nessuna eccezione per il profilo `e2e`: riaprirebbe il problema.
- **Compose riavvia di continuo** un'app che non parte (`restart: unless-stopped`): il motivo si legge con
  `docker compose logs app`, da scrivere nella guida.
- **Rigenerazione di JHipster.** `app.yml`, `entrypoint.sh` e `application-prod.yml` sono generati e modificati a mano: si
  aggiungono all'elenco di `sicurezza.md` §4.2.

## Domande aperte

Decise dall'utente il 2026-12-28: opzione **A** per D1, D2 e D3.

- [x] **D1 — Come si sceglie la prima password dell'amministratore?**
  - **A (raccomandata)** — La scrivi tu nella configurazione del server prima del primo avvio. Se manca, l'app non parte e
    spiega cosa fare. È un passo in più, uguale a quello già richiesto per la password del database.
  - **B** — La inventa l'app e la scrive una volta nei log. Nessun passo prima dell'avvio, ma chi può leggere i log entra come
    amministratore e, se la riga si perde, serve la procedura di recupero.
- [x] **D2 — Un'app già installata ha ancora `admin`/`admin`: cosa succede quando la aggiorni?**
  - **A (raccomandata)** — La nuova versione non parte finché non imposti la password. Te ne accorgi subito, ma il sito resta
    fermo finché non la imposti o non torni alla versione precedente.
  - **B** — Il sito parte e l'account `admin` viene bloccato, con un avviso nei log. Nessuna interruzione, ma puoi scoprire solo
    più tardi di non poter più entrare come amministratore.
- [x] **D3 — Cosa fare dell'account di prova `user`, se ha ancora la password `user`?**
  - **A (raccomandata)** — Disattivarlo. Resta nell'elenco utenti e puoi eliminarlo da lì.
  - **B** — Eliminarlo. L'elenco è pulito, ma se ha dati collegati (per esempio un profilo cliente) l'eliminazione può fallire e
    impedire l'avvio.
