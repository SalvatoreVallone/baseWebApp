# B10 — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

I task seguono le raccomandazioni (D1 = A, D2 = A, D3 = A). Con scelte diverse vanno rivisti T2, T3 e T4.

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | Proprietà `initialAdminPassword` in `ApplicationProperties.Security`; `initial-admin-password: ${INITIAL_ADMIN_PASSWORD:}` in `application-prod.yml`, blocco commentato in `application.yml`; `file_env 'INITIAL_ADMIN_PASSWORD'` in `entrypoint.sh`; `${INITIAL_ADMIN_PASSWORD:-}` in `prod/compose.yml`; voce vuota con comando `openssl rand -hex 16` in `.env.example`; `${INITIAL_ADMIN_PASSWORD:?…}` in `app.yml` | coder | AC1, AC2 | — | [ ] | In `compose.yml` è facoltativa: dopo il primo avvio si toglie |
| T2 | Classe `DefaultAccountsGuard` in `service`: `@Profile` di produzione, `SmartInitializingSingleton`, `@Transactional`, R2–R8. Query per gli admin attivi con `RESET` in `UserAccessRepository`. IT su PostgreSQL per ogni caso | coder | AC1–AC12 | T1 | [ ] | Nei test il profilo `prod` è spento: l'IT crea la classe con i bean veri. AC9 ha bisogno di commit, `maximum-pool-size=5` e del ripristino degli utenti 1 e 2, perché il database è condiviso |
| T3 | `image.yml`: variabile casuale e mascherata negli scenari server e cloud; avvio senza variabile su un database nuovo (codice, messaggio, porta chiusa); password assente dai log; smoke test con `--default-accounts`. Stessa variabile e opzione in `verifica-consumer.sh`; `default-accounts` attivo di default in `smoke.yml` | coder | AC1, AC2, AC12, AC13 | T2 | [ ] | Il fail-fast esistente senza segreto JWT deve continuare a nominare il segreto JWT |
| T4 | `deploy.md` §1.2, §1.5, §2.4, §2.6, §3.4–§3.6: primo avvio, aggiornamento, app già esposta, recupero (Allegato). `sicurezza.md` §4.2 e §8, `create-app.md` §4 e §5, README (`app.yml`), roadmap | coder | AC14 | T2 | [ ] | Il primo avvio non esposto diventa facoltativo |
| T5 | Prova con l'immagine e il compose di produzione: database nuovo, riavvio senza variabile, database creato con la versione precedente, recupero; `verifica-consumer.sh` | coder | AC1, AC2, AC4, AC5, AC10, AC13 | T3, T4 | [ ] | Riportare gli esiti qui |

Nessun task per `etichette`: non ci sono chiavi nuove. Un commit per task.

## Allegato — Procedure per `deploy.md`

**Recupero della password di un amministratore** (server; sul cloud la stessa query si esegue dalla console del database):

1. `docker compose exec postgresql psql -U baseWebApp -d baseWebApp -c "update jhi_user set password_hash = 'RESET' where login = '<login>'"`:
   deve rispondere `UPDATE 1`. Da qui il login con password è chiuso. L'account deve essere attivo e avere `ROLE_ADMIN`.
2. Impostare in `.env` un nuovo `INITIAL_ADMIN_PASSWORD`, poi `docker compose up -d`.
3. Accedere, cambiare la password, svuotare la variabile e ripetere `docker compose up -d`.

**App già raggiungibile da internet con `admin`/`admin`**: oltre alla variabile, cambiare
`JHIPSTER_SECURITY_AUTHENTICATION_JWT_BASE64_SECRET` (tutti rifanno il login) e cercare amministratori sconosciuti in *Gestione utenti*.

## Verifica finale

- [ ] Comandi della skill `verifica` per le aree toccate, con esito riportato
- [ ] `controlla-append-only.mjs` verde, senza eccezioni nuove
- [ ] Checkstyle e `SecurityRulesTest` senza violazioni (regole di B12)
- [ ] Revisione del `revisore` senza punti bloccanti
