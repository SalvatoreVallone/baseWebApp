# B10 — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

I task seguono le decisioni D1 = A, D2 = A, D3 = A. T6 è emerso durante lo sviluppo.

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | Proprietà `initialAdminPassword` in `ApplicationProperties.Security`; `initial-admin-password: ${INITIAL_ADMIN_PASSWORD:}` in `application-prod.yml`, blocco commentato in `application.yml`; `file_env 'INITIAL_ADMIN_PASSWORD'` in `entrypoint.sh`; `${INITIAL_ADMIN_PASSWORD:-}` in `prod/compose.yml`; voce vuota con comando `openssl rand -hex 16` in `.env.example`; `${INITIAL_ADMIN_PASSWORD:?…}` in `app.yml` | coder | AC1, AC2 | — | [x] | In `compose.yml` è facoltativa: dopo il primo avvio si toglie |
| T2 | Classe `DefaultAccountsGuard` in `service`: `@Profile` di produzione, `SmartInitializingSingleton`, `@Transactional`, R2–R8. Query per gli admin attivi con `RESET` in `UserAccessRepository`. IT su PostgreSQL per ogni caso | coder | AC1–AC12 | T1 | [x] | Nei test il profilo `prod` è spento: l'IT crea la classe con i bean veri. AC9 ha bisogno di commit, `maximum-pool-size=5` e del ripristino degli utenti 1 e 2, perché il database è condiviso |
| T3 | `image.yml`: variabile casuale e mascherata negli scenari server e cloud; avvio senza variabile su un database nuovo (codice, messaggio, porta chiusa); password assente dai log; smoke test con `--default-accounts`. Stessa variabile e opzione in `verifica-consumer.sh`; `default-accounts` attivo di default in `smoke.yml` | coder | AC1, AC2, AC12, AC13 | T2 | [x] | Il fail-fast esistente senza segreto JWT deve continuare a nominare il segreto JWT |
| T4 | `deploy.md` §1.2, §1.5, §2.4, §2.6, §3.4–§3.6: primo avvio, aggiornamento, app già esposta, recupero (Allegato). `sicurezza.md` §4.2 e §8, `create-app.md` §4 e §5, README (`app.yml`), roadmap | coder | AC14 | T2 | [x] | Il primo avvio non esposto diventa facoltativo |
| T5 | Prova con l'immagine e il compose di produzione: database nuovo, riavvio senza variabile, database creato con la versione precedente, recupero; `verifica-consumer.sh` | coder | AC1, AC2, AC4, AC5, AC10, AC13 | T3, T4 | [x] | Esiti del 2026-12-28 sotto, *Esiti di T5* |
| T6 | *Emerso durante lo sviluppo.* `home` e `register`: suggerimento degli account predefiniti solo fuori produzione, con `ProfileService` come `navbar.ts` (R12) | coder | AC15 | — | [x] | Nessuna chiave nuova: in produzione resta il link `login.title`. Provato in Chromium con l'immagine `-Pprod`, profili `prod` e `dev`, in it e en, anche con la risposta di `/management/info` ritardata di 2,5 s |

Nessun task per `etichette`: non ci sono chiavi nuove. Un commit per task.

## Esiti di T5

Immagine Jib `-Pprod` e compose di produzione; il vecchio database è stato creato dal jar del backend precedente a B10.

| Caso | Esito |
|------|-------|
| Database nuovo, senza variabile | Non parte, nomina la variabile, Tomcat non apre la porta, account invariati |
| Variabile valida | `admin`/`admin` e `user`/`user` → 401, `admin` con la nuova password → 200, `user` disattivato |
| Riavvio senza variabile | Parte, la password in uso resta |
| Database della versione precedente | Come sopra, con `id`, `created_by` e ruoli invariati. Il vecchio token vale ancora (200) finché non si cambia il segreto JWT (401) |
| Recupero con `RESET` | 401 ad app accesa; senza variabile non riparte; con la variabile vale la nuova password |
| Password da file | Entra. Assente dai log e da `/management/env` e `/management/configprops`, esposti apposta |
| Passi di `image.yml` eseguiti in locale | Verdi (smoke test 20 controlli); senza `DefaultAccountsGuard` il passo nuovo fallisce |
| `verifica-consumer.sh` su un consumer nuovo | Verde: ac8, ac9, ac11, ac10 |
| `SPRING_PROFILES_ACTIVE` vuota o assente | L'immagine usa `prod` e il controllo ferma l'avvio; con l'entrypoint di prima partiva senza controllo |
| Password da un file CRLF | Il fine riga non entra nella password (passo di `image.yml`) |
| Due istanze insieme, schema presente | 10 volte su 10 partono entrambe e vale una sola password |
| Due istanze insieme, database vuoto | Una esce 3 volte su 15 con B10 e **2 su 15 senza**: sempre `relation "databasechangelog" already exists` di Liquibase, prima del controllo. Non dipende da B10 |

## Allegato — Procedure per `deploy.md`

**Recupero della password di un amministratore** (server; sul cloud la stessa query si esegue dalla console del database):

1. `docker compose exec postgresql psql -U baseWebApp -d baseWebApp -c "update jhi_user set password_hash = 'RESET' where login = '<login>'"`:
   deve rispondere `UPDATE 1`. Da qui il login con password è chiuso. L'account deve essere attivo e avere `ROLE_ADMIN`.
2. Impostare in `.env` un nuovo `INITIAL_ADMIN_PASSWORD`, poi `docker compose up -d`.
3. Accedere, cambiare la password, svuotare la variabile e ripetere `docker compose up -d`.

**App già raggiungibile da internet con `admin`/`admin`**: oltre alla variabile, cambiare
`JHIPSTER_SECURITY_AUTHENTICATION_JWT_BASE64_SECRET` (tutti rifanno il login) e cercare amministratori sconosciuti in *Gestione utenti*.

## Verifica finale

- [x] Comandi della skill `verifica` per le aree toccate: `verify` 144 unitari e 304 IT, frontend 380 test, lint, prettier, i18n, shellcheck e actionlint verdi, dopo l'unione delle correzioni di B11 e quelle della revisione (frontend non più toccato)
- [x] `controlla-append-only.mjs` verde, senza eccezioni nuove
- [x] Checkstyle e `SecurityRulesTest` senza violazioni (regole di B12)
- [x] Revisione del `revisore` senza punti bloccanti; corretti i punti minori (compose vecchio e comandi del cloud nella guida, file CRLF, profilo vuoto, WARN senza admin attivi)
