# B6 — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

Prerequisito: spec approvata con D1–D7. I task sono scritti per **D1-B**; se l'utente sceglie un'altra
strategia, T2–T3 vanno riscritti dall'analista.

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | **Linea di base su `main`**, prima di toccare file: numero di test di `verify` (unitari + IT) e di `npm test`; istantanea delle versioni (parent, proprietà del pom, dipendenze di `package.json`, versioni dirette risolte nel lockfile) in un file dello scratchpad, da allegare alla PR | coder | AC5, AC6, AC7 | — | [ ] | Docker avviato (`dockerd`) per gli IT |
| T2 | **Due generazioni pulite** in cartelle temporanee fuori dal repo, con la sola `.yo-rc.json` del repo (più `.jhipster/` se presente): una con `generator-jhipster@9.4.0`, una con `9.5.0`, senza installare dipendenze né creare repository git (opzioni verificate con `jhipster app --help` della versione usata, R-5). Confronto della generazione 9.4.0 con l'albero di `8a5ed99` (B0) | coder | AC2 | T1 | [ ] | Se il confronto con B0 mostra differenze non spiegabili, fermarsi e segnalarlo: la base del merge non sarebbe valida |
| T3 | **Applicazione del delta 9.4 → 9.5**: ramo orfano solo locale con commit "9.4.0" e poi "9.5.0" (le due generazioni di T2), `git cherry-pick --no-commit` del commit 9.5.0 sul branch dello step; conflitti risolti con le regole P1–P29 di `analisi.md` e le decisioni D2–D7; nessun file i18n modificato (se il delta ne contiene, si scartano e si apre T11). Poi `npm run prettier:format` col prettier del repo (P29). Cancellazione del ramo orfano, mai pushato | coder | AC3, AC4, AC15 | T2 | [ ] | Nella PR: elenco dei file con conflitto e regola applicata |
| T4 | **Versioni**: `.yo-rc.json`, `generator-jhipster` e `jhipster-framework` a 9.5.0; parent Spring Boot secondo D2 (con D2-B: 4.2.1, proprietà `tomcat.version` rimossa, commento B6 al posto di quello B2d); node/npm del pom come il generatore; nessun downgrade (confronto con l'istantanea di T1); `package-lock.json` rigenerato con `npm install` e coerente con `npm ci` | coder | AC1, AC5 | T3 | [ ] | Verificare `tomcat.version` effettiva con `help:evaluate` |
| T5 | **Backend**: compilazione e adattamento ai cambiamenti di 9.5 (`ExceptionTranslator` e relativi test, `AccountResource`/`ManagedUserVM` a 72 byte, `liquibase-hibernate7`); IT per sort non valido → 400 problem+json e password di 73 byte → 400 su registrazione e cambio password, se gli IT generati non li coprono già; i test propri (rate limit, forward headers, esposizione e info del management) restano invariati e verdi | coder | AC6, AC9 | T4 | [ ] | Se un test proprio va cambiato, motivarlo nella PR |
| T6 | **Frontend**: riga `serviceWorker` in `angular.json` secondo D4 accanto all'`optimization` di P8; regola `no-unsafe-class-instance-assignment` presa dal generatore senza il commento di B2d1; `faTrash`; script `try-it` secondo D6; lint, prettier, test e build di produzione | coder | AC7 | T4 | [ ] | |
| T7 | **File non generati**: `postgres:18.7` in `src/main/docker/prod/compose.yml` e in `.github/workflows/image.yml` (D7); `entrypoint.sh` col flag `-XX:-UseBASE64Intrinsics` arrivato dal generatore, controllato nel container | coder | AC11, AC13 | T3 | [ ] | |
| T8 | **Starter** (D3-A): parent di `starters/ai-ml-integration-starter/pom.xml` e `starters/consumer-check/pom.xml` alla versione di D2; voce nella sezione `Unreleased` del CHANGELOG; tabella "Spring Boot" del README dello starter; `verify` dello starter e prova di release | coder | AC14 | T4 | [ ] | Nessun tag né release |
| T9 | **Verifica nel browser** sull'immagine di produzione col compose di produzione (Playwright o browser reale): pagine di AC10, console senza violazioni CSP né errori nuovi, nessun service worker registrato | coder | AC10 | T5, T6, T7 | [ ] | Riportare il conteggio degli errori in console prima/dopo |
| T10 | **Documentazione**: `sicurezza.md` §5.1 (tabella B6 con le versioni e lo scostamento di patch se D2-B, frase "9.4 → 4.1.x, 9.5 → 4.2.x" ancora vera) e §6 (vulnerabilità accettate del generatore ricontrollate con 9.5.0); `convenzioni-api.md` §3 (sort non valido → 400); `sviluppo-autonomo.md` (riga B6, §2.1 punto 9, registro, nota su R-2 e R-9); `README.md` (link a 9.5.0); commento di `dependabot.yml` che cita B6 | coder | AC16 | T4–T9 | [ ] | |
| T11 | *(Condizionale, non atteso)* Se T3 trova differenze nei file `i18n/**` portate da 9.5: l'analista aggiunge le chiavi alla sezione *Testi* di `analisi.md`, poi l'agente le installa preservando le correzioni di B3e e B3e2 | etichette | AC4, AC8 | T3 | [ ] | Da chiudere come "non necessario" se il delta non tocca i18n |
| T12 | **Verifica finale** con la skill `verifica`: `verify` completo con Docker, lint, prettier, `npm test`, build di produzione, controllo i18n `--rigoroso`, `npm audit --omit=dev --audit-level=high`, starter; nel run della PR: job immagine (smoke, scenari server e cloud con tempi e memoria confrontati con AC11), Trivy (AC12), dependency-check | coder | AC6, AC7, AC8, AC11, AC12 | T5–T10 | [ ] | Trivy può restare rosso solo per B2d2 (R-3) |

## Verifica finale

- [ ] Comandi della skill `verifica` per le aree toccate, con esito riportato
- [ ] Controllo i18n senza chiavi mancanti (`--rigoroso`, exit 0)
- [ ] Confronto con la rigenerazione 9.5.0 pulita allegato alla PR (AC3)
- [ ] Revisione del `revisore` senza punti bloccanti
