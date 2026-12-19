# B5 — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

I task presuppongono le raccomandazioni di `analisi.md` (D1-C, D2-A, D3-B, D4-A, D5-A, D6-A, D7-B,
D8-B, D9-B, D10-A). Se l'utente sceglie diversamente, l'analista rivede i task prima dell'avvio.

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | Workflow della base (D5-A): job `starter-ai-ml` e `starter-ai-ml-release` da `ci.yml` a un nuovo `.github/workflows/starter-ci.yml` con gli stessi nomi, trigger ed eventuali `needs`; condizione `if: hashFiles('starters/ai-ml-integration-starter/pom.xml') != ''` sui passi dello starter di `security.yml` (dependency-check e *Build (starter AI/ML)* di CodeQL, più i passi che ne leggono il report); commenti marcatori attorno al blocco dello starter in `dependabot.yml`. `actionlint` dall'immagine `rhysd/actionlint` | coder | AC13 | — | [ ] | Il run della PR deve mostrare i due job dello starter verdi; segnalare all'utente se il ruleset li richiede per nome |
| T2 | Starter nella base (D7-B): dipendenza `io.github.salvatorevallone.basewebapp:ai-ml-integration-starter:0.1.0` nel pom (versione in una proprietà), `platform.ai.mock.enabled: false` in `application-prod.yml`; test che nel contesto ci sia `InferenceProviderRegistry` e che con `prod` il mock non sia registrato; matrice degli accessi invariata | coder | AC12 | — | [ ] | Riga in `sicurezza.md` §5.1 o README dello starter solo se il verify mostra conflitti di versione |
| T3 | `tools/create-app/regole.json`: forme del nome (tabella dei fatti), token protetti, aree con modalità di rinomina (D6), esclusioni (R4), file con segreto JWT, file da riscrivere (R8), versione delle regole | coder | AC3, AC5, AC6 | — | [ ] | Ricavare l'elenco dei file col segreto e delle occorrenze con `git grep`, non a memoria |
| T4 | `tools/create-app/create-app.mjs` (Node, solo moduli di Node): parametri e validazione (R2), lettura del ref con `git archive` (R1), esclusioni, rinomina con mascheramento dei token protetti e spostamento delle cartelle del package (R3), file binari e permessi, segreto JWT (R5), manifest (R6), `--da-consumer` (R7), ordine e fine riga deterministici, `git init -b main` senza commit e passi successivi (R10) | coder | AC1, AC2, AC3, AC6, AC7 | T3 | [ ] | |
| T5 | Riscritture di D6 in `create-app.mjs` (R8): stub di §2 e §6 di `sviluppo-autonomo.md` con gli stessi titoli, `README.md` del consumer (nome, avvio, rimando alla base, attribuzione Apache-2.0 di D9-B, promemoria su `sicurezza.md` §7 e visibilità GHCR), sezione *Consumer* di `indice.md`, `entities.jdl` di soli commenti | coder | AC5 | T4 | [ ] | Testi in italiano nel tono di `docs/` |
| T6 | Controllo dei residui `--verifica-residui` (R9), eseguito anche alla fine di ogni creazione | coder | AC3, AC4 | T4 | [ ] | |
| T7 | `tools/create-app/update-from-base.mjs` (R11, D3-B): lettura del manifest, generazione dei due lati ciascuno con lo script del proprio ref (`git worktree` o `git archive` in cartelle temporanee), repo temporaneo con i due commit, `cherry-pick --no-commit` nel consumer, rifiuto del working tree sporco, aggiornamento del manifest, elenco dei conflitti e codice d'uscita; `--genera-vecchio-con` (D10) | coder | AC14, AC15, AC16 | T4, T5 | [ ] | Pulizia di cartelle e worktree temporanei anche in caso di errore |
| T8 | Test con `node --test` in `tools/create-app/`: validazione, residui intercettati, segreti, determinismo, aggiornamento pulito e con conflitto, esclusione dei contenuti della base, aggancio con `--genera-vecchio-con` (su un clone temporaneo della base con commit di prova); `npm run lint` verde | coder | AC2, AC4, AC6, AC7, AC14, AC15, AC16, AC17 | T4, T6, T7 | [ ] | Verificare che `eslint .` copra `tools/` |
| T9 | `tools/create-app/verifica-consumer.sh <cartella>`: sul consumer di prova esegue AC8 (verify, checkstyle), AC9 (npm ci, lint, prettier, test, build prod, i18n `--rigoroso`), AC10 (JDL di `guida-entita-jdl.md` §2 importato, verify, prova senza annotazione), AC11 (immagine Jib, Postgres, profilo `prod`, `smoke-test.sh`, titolo); shellcheck dall'immagine `koalaman/shellcheck:stable` | coder | AC8, AC9, AC10, AC11 | T4, T5 | [ ] | Riusare i comandi di `image.yml` e della skill `verifica`, non reinventarli |
| T10 | CI della base (D8-B): job leggero in `ci.yml` (creazione, residui, `node --test`, compilazione e test unitari del consumer, i18n `--rigoroso`, lint) e workflow `create-app.yml` (`workflow_dispatch`, settimanale, PR con `paths: tools/create-app/**`) che esegue `verifica-consumer.sh`; `actionlint` | coder | AC18 | T1, T8, T9 | [ ] | Proporre all'utente il job leggero fra i check richiesti di `main` |
| T11 | Documentazione: `docs/create-app.md` (R14, con checklist delle azioni dell'utente dopo la creazione e risoluzione dei conflitti ricorrenti di R-4), riga in `.claude/skills/leggi-docs/indice.md`, §*Consumer* di `.claude/README.md`, `piattaforma-base.md` §5, `guida-entita-jdl.md` (rimando a `entities.jdl` del consumer) | coder | AC19 | T4, T7 | [ ] | **Chiedere conferma all'utente prima di toccare `.claude/`** (come T10 di B7) |
| T12 | Verifica completa in sessione cloud con Docker avviato: `verifica-consumer.sh` sul consumer di prova, prova di aggiornamento di AC14–AC16, esito riportato nella nota con i numeri dei test | coder | AC1–AC16 | T2, T9, T7 | [ ] | Sulla macchina locale dell'utente AC8, AC10, AC11 solo in CI |
| T13 | Roadmap e registro: riga B5 in `sviluppo-autonomo.md` §2 e §6, punto 10 di §2.1, `piattaforma-base.md` §4 | coder | AC19 | T12 | [ ] | Dopo l'esito di T12 e del run della PR |

## Verifica finale

- [ ] Comandi della skill `verifica` per le aree toccate (backend della base per T2, lint, `node
      --test tools/create-app/`, actionlint, shellcheck), con esito riportato
- [ ] `verifica-consumer.sh` verde sul consumer di prova (T12) e job/workflow di `create-app` verdi
      nel run della PR (AC18)
- [ ] Controllo i18n `--rigoroso` verde nella base e nel consumer di prova
- [ ] Revisione del `revisore` senza punti bloccanti
