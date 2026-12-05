# B4 — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

La spec è in **bozza**: nessun task parte prima che l'utente l'abbia approvata e abbia risposto alle
*Domande aperte* di `analisi.md`. I task del blocco (a) dipendono solo dalle domande 1, 3 e 7; quelli
del blocco (c) anche dalle azioni dell'utente U1–U8.

## (a) Senza account — coder, verificati in CI

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | `pom.xml`: piattaforme Jib `linux/amd64` e `linux/arm64`; nome immagine sovrascrivibile da riga di comando (`-Djib.to.image=…`) con default locale `basewebapp:latest` invariato. Verificare sulla documentazione di Jib 3.5 come convivono multi-platform e `jib:dockerBuild` (sulle PR serve un'immagine singola per il runner) | coder | AC1, AC2 | — | [ ] | Non verificabile qui (niente Docker): la prova è il job di T6 |
| T2 | `application-prod.yml`: `server.forward-headers-strategy: native`; `server.tomcat.remoteip.internal-proxies` sovrascrivibile da variabile d'ambiente con il default di Tomcat; mail (`spring.mail.host/port/username/password`, `jhipster.mail.from`, `jhipster.mail.base-url`) da variabili d'ambiente con default innocui; aggiornare il commento del rate limit. Nessun valore reale | coder | AC3, AC8 | — | [ ] | |
| T3 | Test di integrazione con server su porta casuale e `forward-headers-strategy=native`: (1) 429 per IP inoltrato, non per il proxy loopback; (2) `X-Forwarded-Proto: https` → header HSTS presente; (3) con `internal-proxies` che esclude il loopback, `X-Forwarded-For` ignorato | coder | AC3 | T2 | [ ] | Usa Testcontainers: gira solo in CI (skill `verifica`) |
| T4 | `src/main/docker/prod/`: `compose.yml` (caddy, app, postgresql come da R4), `Caddyfile` (sito da variabile, redirect HTTPS, `X-Forwarded-For` sovrascritto), `.env.example` (solo segnaposto e istruzioni di generazione); `.env` in `.gitignore`. Limite di memoria e `JAVA_OPTS` provvisori, da fissare con la misura di T6 | coder | AC6, AC7, AC9 | — | [ ] | Riportare nel rapporto il grep che dimostra AC6 |
| T5 | `src/main/docker/prod/smoke-test.sh <url-base> [--insecure] [--default-accounts]`: controlli di R6 con esito per riga e exit code ≠ 0 al primo fallimento; la CSP attesa si legge da `application-prod.yml`, non si duplica. Nessuna password reale nello script né nei log | coder | AC4, AC10, AC12, AC13, AC14 | T4 | [ ] | Lo stesso script serve a T9 |
| T6 | `.github/workflows/image.yml`, job sulle PR: build `-Pprod` dell'immagine senza push, elenco di `/app/libs` (AC2), `docker compose config` (AC7), avvio del compose con Caddy su `localhost` in TLS interno e segreti generati al volo, `smoke-test.sh`, prova senza segreto JWT (AC5), `docker stats` prima e dopo lo smoke nel riepilogo del job (AC9). Permessi `contents: read` | coder | AC2, AC4, AC5, AC7, AC9 | T1, T4, T5 | [ ] | Esito letto dal run della PR |
| T7 | `.github/workflows/image.yml`, job di pubblicazione: su completamento con successo di `ci` su `main`, `jib:build` multi-arch su `ghcr.io/<owner>/basewebapp` con tag `sha-<7>` e `main`, login con `GITHUB_TOKEN`, `packages: write` solo in questo job; ispezione del manifest (amd64 + arm64) | coder | AC1 | T1, T6 | [ ] | Verificabile solo dopo il merge: esito da riportare nel registro dello step |
| T8 | `docs/deploy.md` con le sezioni di R8 (inclusi firewall del provider e del sistema operativo, primo avvio non esposto, backup/ripristino con `pg_dump`/`pg_restore`, rollback a un tag `sha-…`, limiti del free tier con la data di verifica); riga nuova in `.claude/skills/leggi-docs/indice.md` | coder | AC8, AC9 | T2, T4, T5, T6 | [ ] | Tabella delle variabili confrontata con `application-prod.yml` e `compose.yml` |

## (b) Azioni dell'utente

Non sono task di un agente: senza queste il blocco (c) resta `[!]`. Il dettaglio passo per passo è
in `docs/deploy.md` (T8).

| Id | Azione | Serve a | Stato |
|----|--------|---------|-------|
| U1 | Rispondere alle domande aperte 1–7 di `analisi.md` e approvare la spec | tutto | [ ] |
| U2 | Creare l'account del provider scelto (con carta, se richiesta) e la VM (Ampere A1, Ubuntu o Oracle Linux, region con capacità disponibile) | T9 | [ ] |
| U3 | Aprire 80 e 443 nella security list/firewall del provider e nel firewall del sistema operativo; 22 solo dal proprio IP. **Non** aprire 8080 né 5432 | AC13 | [ ] |
| U4 | Dominio: record DNS `A` (ed eventualmente `AAAA`) verso l'IP pubblico della VM | AC10 | [ ] |
| U5 | GHCR: rendere pubblico il pacchetto `basewebapp`, oppure creare un token `read:packages` e fare `docker login ghcr.io` sulla VM (domanda 3) | T9 | [ ] |
| U6 | Sulla VM: creare `.env` da `.env.example` con segreti generati (JWT, password del DB, SMTP se domanda 6 = sì), permessi `600` | AC5, AC10 | [ ] |
| U7 | Primo avvio non esposto (domanda 7): cambio password di `admin`, disattivazione di `user`; poi apertura delle porte | AC14 | [ ] |
| U8 | Solo se domanda 4 = automatico: chiave SSH dedicata, utente di deploy sulla VM, secret nel repository GitHub | T11 | [ ] |

## (c) Verifica su istanza reale

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T9 | Eseguire `smoke-test.sh https://<dominio> --default-accounts` dall'ambiente del coder e farlo rieseguire da un'altra rete (`workflow_dispatch` sul runner di CI, o l'utente dalla sua macchina) per AC12; sondare 8080 e 5432 dall'esterno; raccogliere l'esito di AC11 e AC15 dall'utente. Riportare comandi ed esiti veri, rossi compresi | coder | AC10, AC11, AC12, AC13, AC14, AC15 | T7, T8, U2–U7 | [ ] | AC11 e AC15 li esegue l'utente (browser, accesso alla VM): il coder li registra. Violazioni CSP risolvibili in configurazione → correzione in `application-prod.yml` e nuova verifica |
| T10 | Aggiornare `docs/sicurezza.md` (§4 nota di verifica con data ed esito, §4.1 limite 2, §6 TLS/segreti/forward headers), `docs/piattaforma-base.md` (§1 decisione di deploy e registry, §4 stato di B4), `docs/sviluppo-autonomo.md` (§2.1 e registro) | coder | AC16 | T9 | [ ] | Scrivere cosa è stato verificato davvero e cosa no |
| T11 | *Condizionale (domanda 4 = automatico):* job di deploy via SSH dopo T7, con chiave nei secret, `docker compose pull && up -d` del tag `sha-…` e smoke test a valle | coder | AC1, AC10 | T7, U8 | [ ] | Da cancellare se il deploy resta manuale |

Nessun task per `etichette`: lo step non introduce testi dell'interfaccia.

T1–T5 toccano file diversi e possono procedere in parallelo; T6 li integra.

## Verifica finale

- [ ] Comandi della skill `verifica` per le aree toccate (backend `verify` per T2–T3, `checkstyle:check`), con esito riportato; IT e immagine dichiarati come verificati solo in CI
- [ ] Controllo i18n senza chiavi mancanti (nessuna chiave toccata: deve restare invariato)
- [ ] Gate di sicurezza della skill `verifica`, in particolare: nessun segreto committato, valori di produzione da variabili d'ambiente
- [ ] Revisione del `revisore` senza punti bloccanti
