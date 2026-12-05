# B4 — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

La spec è **approvata**. Le decisioni D1–D8 sono in `analisi.md`. Per D8, la verifica reale del
cloud (T14, T15, U9–U13) è spostata nello step B4a e non fa parte di B4.

## (a) Senza account — coder, verificati in CI

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | `pom.xml`: piattaforme Jib `linux/amd64` e `linux/arm64`; nome immagine sovrascrivibile da riga di comando (`-Djib.to.image=…`), con il default locale `basewebapp:latest` invariato. Verificare sulla documentazione di Jib 3.5 come convivono multi-platform e `jib:dockerBuild` (sulle PR serve un'immagine singola per il runner) | coder | AC1, AC2 | — | [x] | Piattaforme fisse nel `pom.xml`, `-Djib.to.image` e `-Djib.from.platforms` prevalgono sul pom. Provato in locale: `jib:dockerBuild` costruisce solo la piattaforma del daemon (amd64), `jib:build` su registry locale produce il manifest list amd64+arm64 |
| T2 | `application-prod.yml`: `server.forward-headers-strategy: native`; proxy fidati di Tomcat sovrascrivibili da ambiente, con il default di Tomcat; commenti che elencano le variabili d'ambiente di R3 (datasource con parametri TLS, pool Hikari, JWT, CORS, rate limit, proxy fidati); commento del rate limit aggiornato. Nessuna configurazione SMTP (D5). Nessun valore reale | coder | AC3, AC8, AC18 | — | [x] | Proxy fidati non impostati nel file (default Spring Boot/Tomcat, CIDR), sovrascrivibili con `SERVER_TOMCAT_REMOTEIP_*`. Test `ProdForwardHeadersConfigTest` |
| T3 | Test di integrazione con server su porta casuale e `forward-headers-strategy=native`: (1) 429 per IP inoltrato, non per il proxy loopback; (2) con `X-Forwarded-Proto: https` l'header HSTS è presente; (3) con proxy fidati che escludono il loopback, `X-Forwarded-For` viene ignorato | coder | AC3 | T2 | [x] | `ForwardedHeadersIT`: contesto a fette senza DB né Testcontainers, gira anche in locale. Fallisce con `forward-headers-strategy=none` |
| T4 | `src/main/docker/prod/`: `compose.yml` (caddy, app, postgresql come da R4); `Caddyfile` (sito e CA ACME staging/produzione da variabile, redirect HTTPS, `X-Forwarded-For` sovrascritto); `.env.example` (solo segnaposto e istruzioni di generazione); `.env` in `.gitignore`. Limite di memoria e `JAVA_OPTS` provvisori, da fissare con la misura di T6 | coder | AC6, AC7, AC9 | — | [x] | Provato in locale con Docker (compose config, anche con i segreti vuoti di `.env.example`, e avvio con Caddy in TLS interno). Grep di AC6 nel rapporto. X-Forwarded-For: default di Caddy, senza `trusted_proxies` |
| T5 | `src/main/docker/prod/smoke-test.sh <url-base> [--insecure] [--no-http-redirect] [--default-accounts]`: controlli di R6, con un esito per riga ed exit code ≠ 0 al primo fallimento. La CSP attesa si legge da `application-prod.yml`, non si duplica. Nessuna password reale nello script né nei log | coder | AC4, AC10, AC12, AC13, AC14, AC19, AC20, AC22 | T4 | [x] | Lo stesso script serve a T9 e T14. Provato contro un server finto (successo + 10 guasti, tutti rilevati) e contro il compose reale: 12/12 OK. shellcheck 0.12.0 pulito |
| T6 | `.github/workflows/image.yml`, job sulle PR, **scenario server**: build `-Pprod` dell'immagine senza push; elenco di `/app/libs` (AC2); `docker compose config` (AC7); avvio del compose con Caddy su `localhost` in TLS interno e segreti generati al volo; `smoke-test.sh`; prova senza segreto JWT (AC5); nel riepilogo del job `docker stats` prima e dopo lo smoke e tempo fino a health UP (AC9). Permessi `contents: read` | coder | AC2, AC4, AC5, AC7, AC9 | T1, T4, T5 | [x] | Passi del job eseguiti in locale con Docker: tutti verdi. Esito sul runner nel run della PR |
| T12 | `.github/workflows/image.yml`, job sulle PR, **scenario cloud**: container `app` da solo, configurato con le sole variabili del target cloud, collegato a un Postgres con TLS attivo (certificato autofirmato generato nel job, se l'immagine Postgres non ne ha uno pronto) tramite `sslmode=require`; health UP; query su `pg_stat_ssl` che mostra `ssl = true` per le connessioni dell'app; tempo fino a health UP nel riepilogo | coder | AC9, AC17 | T1, T2 | [x] | Riusa l'immagine costruita in T6. Eseguito in locale: health UP, `pg_stat_ssl` 5/5 cifrate. Esito sul runner nel run della PR |
| T7 | `.github/workflows/image.yml`, job di pubblicazione: al completamento con successo di `ci` su `main`, `jib:build` multi-arch su `ghcr.io/<owner>/basewebapp` con tag `sha-<7>` e `main`; login con `GITHUB_TOKEN`; `packages: write` solo in questo job; ispezione del manifest (amd64 + arm64) | coder | AC1 | T1, T6 | [x] | Verificabile solo dopo il merge: esito da riportare nel registro dello step. Scritto; si verifica solo dopo il merge |
| T8 | `docs/deploy.md`: **parte comune** (immagine e tag, tabella unica delle variabili con una colonna per target, rilascio manuale e rollback, *Dominio e HSTS*, account di default, smoke test, assenza di SMTP) e **percorso server** (VM, firewall del provider e del sistema operativo, `.env`, CA staging → produzione, primo avvio non esposto, backup/ripristino, limiti del free tier con data di verifica). Riga nuova in `.claude/skills/leggi-docs/indice.md` | coder | AC8, AC9 | T2, T4, T5, T6 | [x] | Tabella delle variabili confrontata con `application-prod.yml` e `compose.yml`; riga in `indice.md` |
| T13 | `docs/deploy.md`, **percorso cloud** (Cloud Run + Neon): progetto e avviso di budget (e il fatto che non blocca la spesa); Neon con endpoint diretto e URL JDBC con TLS; pool Hikari; Secret Manager; origine dell'immagine (repository remoto di Artifact Registry verso GHCR, da verificare); comando di deploy con `--max-instances=1`, `--min-instances=0`, memoria motivata da AC9, porta 8080, startup probe; primo avvio con `--no-allow-unauthenticated`; limiti del target (avvio a freddo, stato del rate limit, revisioni sovrapposte, CPU fuori dalle richieste). Marcato "verificato solo in CI" (la verifica reale è in B4a, D8) | coder | AC18 | T8, T12 | [x] | Comandi e flag di `gcloud` verificati sulla documentazione ufficiale, non a memoria. Flag dall'help di Cloud SDK 570.0.0; per rendere pubblico il servizio `add-iam-policy-binding … allUsers` (`services update` non ha `--allow-unauthenticated`) |

T1–T5 toccano file diversi e possono procedere in parallelo; T6 e T12 li integrano.

## (b) Azioni dell'utente

Non sono task di un agente: senza queste azioni, il blocco (c) del target corrispondente resta
`[!]`. Il dettaglio passo per passo è in `docs/deploy.md` (T8, T13).

| Id | Azione | Serve a | Stato |
|----|--------|---------|-------|
| U1 | Approvare la spec (fatto: opzione 2, D8) | tutto | [x] |
| U2 | *(spostato in B4a, D9)* *Server* — Creare l'account Oracle Cloud (con carta) e la VM Ampere A1 (Ubuntu o Oracle Linux, in una region con capacità disponibile) | T9 | [ ] |
| U3 | *(spostato in B4a, D9)* *Server* — Aprire 80 e 443 nella security list del provider e nel firewall del sistema operativo; la 22 solo dal proprio IP. **Non** aprire 8080 né 5432 | AC13 | [ ] |
| U4 | *(spostato in B4a, D9)* *Server* — Sottodominio gratuito di un servizio DNS dinamico (verificare prima che sia nella Public Suffix List) puntato all'IP pubblico della VM | AC10 | [ ] |
| U5 | Rendere **pubblico** il pacchetto `basewebapp` su GHCR dopo la prima pubblicazione (D3) | T9, T14 | [x] |
| U6 | *(spostato in B4a, D9)* *Server* — Sulla VM creare `.env` da `.env.example`, con segreti generati (JWT, password del DB) e permessi `600` | AC5, AC10 | [ ] |
| U7 | *(spostato in B4a, D9)* *Server* — Primo avvio non esposto (D6): cambio password di `admin`, disattivazione di `user`, poi apertura delle porte | AC14 | [ ] |
| U8 | *(rimossa: deploy automatico fuori ambito, D4)* | — | — |
| U9 | *(spostata in B4a, D8)* *Cloud* — Account Google Cloud con fatturazione (carta), progetto dedicato, **avviso di budget** a una soglia bassa | T14 | — |
| U10 | *(spostata in B4a, D8)* *Cloud* — Progetto Neon free: database, utente, stringa di connessione dell'endpoint **diretto** | AC21 | — |
| U11 | *(spostata in B4a, D8)* *Cloud* — Configurare l'origine dell'immagine per Cloud Run secondo `docs/deploy.md` (repository remoto di Artifact Registry verso GHCR, o il ripiego deciso) | T14 | — |
| U12 | *(spostata in B4a, D8)* *Cloud* — Secret Manager: segreto JWT generato e password del DB | AC21 | — |
| U13 | *(spostata in B4a, D8)* *Cloud* — Deploy del servizio con i flag di `docs/deploy.md`, prima con `--no-allow-unauthenticated`; cambio password di `admin`, disattivazione di `user`; poi accesso pubblico | AC21, AC22 | — |

## (c1) Verifica su istanza reale — target server

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T9 | *(spostato in B4a, D9)* Eseguire `smoke-test.sh https://<sottodominio> --default-accounts` dall'ambiente del coder, e farlo rieseguire da un'altra rete (`workflow_dispatch` sul runner di CI, o l'utente dalla sua macchina) per AC12; sondare 8080 e 5432 dall'esterno; raccogliere dall'utente l'esito di AC11 e AC15. Riportare comandi ed esiti veri, rossi compresi | coder | AC10, AC11, AC12, AC13, AC14, AC15 | T7, T8, U2–U7 | [ ] | Dall'altra rete: workflow `smoke` (`.github/workflows/smoke.yml`, solo `workflow_dispatch`, disponibile dopo il merge). Nel log dell'app il 429 deve riportare come chiave l'IP pubblico del client, non un 172.x (avvertenza IPv6 in `deploy.md` §2.3). AC11 e AC15 li esegue l'utente (browser, accesso alla VM) e il coder li registra. Le violazioni CSP risolvibili in configurazione si correggono in `application-prod.yml`, poi si ripete la verifica |
| T10 | Aggiornare `docs/sicurezza.md` (§4 nota di verifica con data ed esito, §4.1 limite 2, §6 TLS/segreti/forward headers), `docs/piattaforma-base.md` (§1 i due target e GHCR pubblico come default modificabile, §4 stato di B4) e `docs/sviluppo-autonomo.md` (§2.1 e registro). Dichiarare **entrambi** i target come verificati solo in CI, non ancora su istanza reale (D8, D9, B4a) | coder | AC16 | T7, T8 | [x] | Scrivere cosa è stato verificato davvero e cosa no. Fatto per `sicurezza.md` (§4 nota del 2026-12-05, §4.1 limite 2, §6), `piattaforma-base.md` (§1, §4 con B4a, §5) e `deploy.md` (testa e §2: server "verificato solo in CI"). `sviluppo-autonomo.md` lasciato alla sessione principale |
| T11 | *(rimosso: deploy automatico fuori ambito, D4)* | — | — | — | — | |

## (c2) Verifica su istanza reale — target cloud: spostata in B4a (D8)

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T14 | *(spostato in B4a, D8)* Eseguire `smoke-test.sh https://<servizio>.run.app --no-http-redirect --default-accounts` da due reti; osservare indirizzo del peer e forma di `X-Forwarded-For` (log temporaneo o endpoint di diagnostica **solo** durante la prova, poi rimosso; oppure log della richiesta di Cloud Run) e, se serve, impostare i proxy fidati; controllare `max-instances`/`min-instances`, i segreti da Secret Manager e il TLS verso Neon; misurare la prima risposta dopo uno scale-to-zero. Raccogliere dall'utente l'esito nel browser (CSP) e la conferma del primo avvio non pubblico | coder | AC19, AC20, AC21, AC22 | T7, T13, U5, U9–U13 | — | Ogni strumento di diagnostica non deve loggare token né password, e va rimosso a fine prova |
| T15 | *(spostato in B4a, D8)* Aggiornare `docs/deploy.md` (percorso cloud: valori osservati, configurazione dei proxy fidati, tempi di avvio a freddo, data di verifica; togliere "verificato solo in CI") e `docs/sicurezza.md` §4, §4.1 e §6 con l'esito del target cloud | coder | AC16, AC20, AC21 | T14 | — | |

Nessun task per `etichette`: lo step non introduce testi dell'interfaccia.

## Verifica finale

- [ ] Comandi della skill `verifica` per le aree toccate (backend `verify` per T2–T3, `checkstyle:check`), con esito riportato; IT e immagine dichiarati come verificati solo in CI
- [ ] Controllo i18n senza chiavi mancanti (nessuna chiave toccata: deve restare invariato)
- [ ] Gate di sicurezza della skill `verifica`, in particolare: nessun segreto committato, valori di produzione da variabili d'ambiente
- [ ] Revisione del `revisore` senza punti bloccanti
