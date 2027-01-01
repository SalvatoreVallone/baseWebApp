# Indice della documentazione

Cosa contiene ogni documento e quando aprirlo. I titoli si citano per sottostringa (stabili), non per
numero di riga: righe e dimensioni aggiornate le dà `sezione.sh <file>`.

## Framework (baseWebApp)

| Documento | Contiene | Aprilo quando | Sezioni chiave |
|-----------|----------|---------------|----------------|
| `docs/piattaforma-base.md` | Architettura e roadmap della base: decisioni, cosa dà JHipster e cosa è custom, artefatti condivisi, rapporto con i consumer | Serve capire **perché** una cosa è fatta così, o a che punto è la roadmap | `1. Decisioni`, `2. Cosa dà JHipster`, `3. Artefatti`, `4. Roadmap — Traccia BASE`, `5. Consumer della base`, `6. Valutazione dello stack` |
| `docs/sviluppo-autonomo.md` | Processo: step, branch, PR, commit, Definition of Done, registro degli step | Inizio e fine di ogni step; prima di una PR | `2. Stato della roadmap`, `2.1 Prossimi passi`, `2.2 Decisioni aperte`, `2.3 Ripresa`, `3.1 Branch`, `3.2 Commit`, `4. Definition of Done`, `5. Procedura operativa`, `Template descrizione PR`, `6. Registro`, `7. Vincoli tecnici` |
| `docs/convenzioni-api.md` | Contratto API: `/api/v1` e `@ApiV1`, errori RFC 7807 (incluso il 429), paginazione, CORS, OpenAPI | Si aggiunge o modifica un endpoint | `1.1 Come si espone`, `2. Formato degli errori`, `3. Paginazione`, `4. CORS`, `6. Checklist per un nuovo endpoint` |
| `docs/guida-entita-jdl.md` | Entità definite in JDL, rigenerazione, changelog incrementali e cambi di schema su un DB con dati (casi, changeset d'esempio, nome e posizione dei changelog a mano), esposizione sotto `/api/v1` | Si aggiunge o modifica un'entità di dominio, o si scrive un changelog Liquibase | `2. Scrivere il JDL`, `3. Generare`, `3.1 Changelog incrementali`, `3.2 Cambiare un'entità esistente`, `3.3 Changelog scritti a mano`, `3.4 Verificare`, `4. Esporre l'entità`, `5. Verifica` |
| `docs/guida-permessi-ruoli.md` | Dichiarare permessi e ruoli iniziali: esempio completo (configurazione, regole, testi, matrice, frontend), far gestire gli utenti a un responsabile, cambiare o togliere un permesso, sintomi e cause | Una funzione va aperta solo ad alcuni utenti | `1. In breve`, `2. Esempio completo`, `3. Ruoli iniziali`, `4. Far gestire gli utenti`, `5. Cambiare i permessi`, `6. Se qualcosa non va` |
| `docs/sicurezza.md` | Postura di sicurezza: OWASP, CSRF, hardening, rate limit, scansioni di dipendenze e immagine (regola bloccante/informativa, comandi locali), triage CodeQL, vulnerabilità accettate, dati sensibili, checklist | Qualsiasi modifica a auth, endpoint, log, dati sensibili, dipendenze, immagine o workflow di sicurezza | `3.3 CSRF`, `4.1 Rate limit`, `4.2 Ruoli e stato dell'account`, `4.3 Permessi e ruoli configurabili`, `4.4 Gestione delegata degli utenti`, `4.5 Accesso con Google`, `5. Scansione`, `5.1 Aggiornamenti`, `5.2 Triage`, `6. Raccomandazioni aperte`, `7. Dati sensibili`, `8. Checklist` |
| `docs/deploy.md` | Deploy: immagine GHCR multi-arch e tag, tabella delle variabili d'ambiente per target, rilascio e rollback, dominio e HSTS, account di default e prima password dell'admin, smoke test; percorso server (VM Oracle, compose con Caddy, backup) e percorso cloud (Cloud Run + Neon, verificato solo in CI) | Si prepara o si verifica un deploy, si aggiunge una variabile d'ambiente o si tocca `src/main/docker/prod/` | `1.2 Variabili`, `1.4 Dominio e HSTS`, `1.5 Account di default`, `1.6 Smoke test`, `1.8 Memoria`, `1.9 Accesso con Google`, `2.4 .env e certificati`, `2.6 Primo avvio`, `2.7 Backup`, `3.5 Deploy`, `3.7 Limiti` |
| [`docs/create-app.md`](https://github.com/SalvatoreVallone/baseWebApp/blob/main/docs/create-app.md) (solo nella base) | Creare un consumer con `create-app` (parametri, rinomina, esclusioni, segreto JWT, manifest), azioni dell'utente dopo la creazione, aggiornarlo con `update-from-base` e risolvere i conflitti ricorrenti, agganciare un consumer copiato a mano | Si crea o si aggiorna un consumer, o si aggiunge alla base un file o un identificatore col nome della base | `2. Creare`, `3. Cosa si rinomina`, `4. Dopo la creazione`, `5. Aggiornare`, `5.1 Conflitti ricorrenti`, `6. Agganciare`, `7. Verifica` |
| [`starters/ai-ml-integration-starter/README.md`](https://github.com/SalvatoreVallone/baseWebApp/blob/main/starters/ai-ml-integration-starter/README.md) | Starter AI/ML: uso, configurazione `platform.ai.*`, contratto HTTP, provider propri, build, release su Maven Central (job, comandi locali, preparazione dell'utente, fallimenti, rotazione, SemVer) | Si integra un modello, si modifica lo starter o se ne prepara una release | `Uso`, `Configurazione`, `Contratto HTTP`, `Provider propri`, `Build, release e publishing`, `Procedura di una release`, `Se la release fallisce`, `Rotazione` |
| `.claude/README.md` | Questo setup: flusso SDD, agenti, skill, proprietà dei file | Si inizia a usare gli agenti o si cambia il flusso | — |
| `.claude/skills/spec-sdd/template/analisi.md` (forma di ogni `specs/<id>/analisi.md`) | Specifica di una feature: requisiti, criteri di accettazione, impatti, chiavi i18n | Si lavora su una feature | `Criteri di accettazione`, `Impatti`, `Testi e chiavi i18n`, `Domande aperte` |

## Consumer (webapp che usano la base)

Ogni consumer ha i **suoi** documenti di dominio nel proprio repository e li indicizza in una copia
di questo file. Le regole del framework restano quelle di questo repo: un consumer non le ridefinisce,
le estende. I documenti di dominio lunghi vanno letti **solo** per sezioni.

## Mappa rapida: domanda → sezione

| Domanda | Dove |
|---------|------|
| Come chiamo un branch / scrivo un commit? | `sviluppo-autonomo.md` → `3.1 Branch`, `3.2 Commit` |
| Cosa deve essere vero prima di una PR? | `sviluppo-autonomo.md` → `4. Definition of Done` |
| Come cambio un campo di un'entità già in produzione (lunghezza, tipo, nome, obbligatorio)? | `guida-entita-jdl.md` → `3.2 Cambiare un'entità esistente`, `3.3 Changelog scritti a mano` |
| Come espongo un endpoint di dominio? | `convenzioni-api.md` → `1.1`, poi `6. Checklist` |
| Come apro una pagina o un'API solo ad alcuni utenti? | `guida-permessi-ruoli.md` → `2. Esempio completo` |
| Che forma ha un errore? | `convenzioni-api.md` → `2. Formato degli errori` |
| Cosa non deve finire nei log? | `sicurezza.md` → `5.2 Triage`, `7. Dati sensibili` |
| Come configuro un provider AI? | README dello starter → `Configurazione` |
| Come rilascio lo starter su Maven Central? | README dello starter → `Procedura di una release`, `Se la release fallisce` |
| Come rilascio o faccio rollback? Che variabili servono in prod? | `deploy.md` → `1.3 Rilascio`, `1.2 Variabili` |
| Come accendo l'accesso con Google, e chi può entrare? | `deploy.md` → `1.9 Accesso con Google`; regole in `sicurezza.md` → `4.5 Accesso con Google` |
| A che punto è la roadmap? | `sviluppo-autonomo.md` → `2. Stato della roadmap` |
| Cosa si fa adesso, e in che ordine? | `sviluppo-autonomo.md` → `2.1 Prossimi passi` |
| Riprendo in una sessione nuova: da dove? | `sviluppo-autonomo.md` → `2.3 Ripresa` |
