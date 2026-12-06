# B2d — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

La spec è in **bozza**: il coder non parte finché l'utente non la approva (U5). Le decisioni
D1–D7 sono in `analisi.md`.

## (a) Task degli agenti

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | `pom.xml`, profilo `security`: `dependency-check-maven` da 12.1.9 a 13.0.0 o 12.2.2 dopo averne verificato la compatibilità; se le note della 13 non sono leggibili, 12.2.2 (D6). Scelta motivata nella PR. Versione in **una proprietà** (`dependency-check-maven.version`) | coder | AC1, AC2 | — | [ ] | 12.2.2 corregge `Value too long for column "URL"` (#8467) e il parsing dei timestamp NVD (#8427): CHANGELOG ufficiale |
| T2 | `security.yml`, job dependency-check: passo dello starter con la **stessa** versione di T1 (letta dal pom o da una variabile unica del workflow, non un secondo letterale); cache dedicata della directory dati NVD con `actions/cache` (ultima v6.1.0), chiave con suffisso per run e `restore-keys` sul prefisso, separata dalla cache Maven di `setup-java` (condivisa con `ci.yml`, che oggi la salva senza DB); `timeout-minutes` esplicito; artefatto dei report anche in caso di fallimento. Chiave NVD (D1): passata come variabile d'ambiente dal segreto, solo se presente (niente `-DnvdApiKey=` vuoto né valore sulla riga di comando); senza chiave il job gira comunque e scrive un avviso nel riepilogo | coder | AC1, AC2, AC3, AC4b | T1 | [ ] | Confermare nel log del run attuale l'ipotesi della cache (ripristino senza salvataggio) e riportarla nella PR |
| T3 | `security.yml`, job dependency-check: esito leggibile nel riepilogo del job — "errore tecnico" (exit del plugin senza report o con errore di aggiornamento DB) distinto da "vulnerabilità sopra soglia" (dal report JSON: dipendenza, CVE, CVSS). Job informativo (D3), `failBuildOnCVSS` 7 (D4) | coder | AC4 | T2 | [ ] | Prova dell'errore tecnico (es. URL NVD volutamente errato su un branch) riportata nella PR |
| T4 | `package-lock.json`: `cross-spawn` a ≥ 7.1.1 con modifica mirata (`npm update cross-spawn` con npm 11, o equivalente), diff limitato a quella voce. Poi `npm audit --omit=dev --audit-level=high`, prettier, eslint, test frontend, build di produzione | coder | AC5, AC6 | — | [ ] | Misurato su copia del lockfile: cambia solo `cross-spawn` 7.0.6 → 7.1.2, audit 38 → 37. Con npm 10.9.9 `npm audit fix` fallisce (bug di arborist) |
| T5 | `tar`: provare `overrides` `"tar": "^8.1.3"` in `package.json`; verificare che il generatore JHipster funzioni (es. `npx jhipster info` e una generazione a vuoto in una copia del repo, senza modificare il lavoro) e che AC6 resti verde. Se funziona, tenerlo (D7); altrimenti nessun override e motivazione in T10 | coder | AC5, AC6 | T4 | [ ] | Su copia del lockfile l'override porta l'audit a 36 (2 high, 2 critical) |
| T6 | `image.yml`, job `pr-scenarios`: passo Trivy su `basewebapp:ci` subito dopo la build (`aquasecurity/trivy-action` v0.36.0 fissata per SHA `ed142fd0673e97e23eac54620cfb913e5ce36c25`, da riverificare sui tag al momento del lavoro), `severity: CRITICAL,HIGH`, `ignore-unfixed: true`, tabella nel riepilogo del job; job **bloccante** con exit code 1 (D3); cache del DB di Trivy; SARIF caricato nella scheda *Security* con `github/codeql-action/upload-sarif` (`security-events: write` solo in quel job) se funziona con i permessi del repository, altrimenti solo riepilogo e nota nella PR (D5) | coder | AC7, AC10 | — | [ ] | |
| T7 | Prova della soglia **in CI**: stessa configurazione di T6 su un'immagine nota vulnerabile (es. vecchio tag `eclipse-temurin`), con un run manuale o un passo temporaneo su un branch, poi rimosso; riportare run, immagine, conteggi ed exit code nella PR | coder | AC8 | T6 | [ ] | In locale Trivy col socket Docker montato è stato negato |
| T8 | `image.yml`, job `publish`: scansione di `$IMAGE:$SHA_TAG` dopo la verifica del manifest (login GHCR già presente). `security.yml` (o workflow dedicato): scansione settimanale di `:main` sulla cron esistente, con `workflow_dispatch` per l'esecuzione manuale e `packages: read`. Entrambe informative (D3), SARIF come in T6 (D5) | coder | AC9, AC10 | T6 | [ ] | Verificabile solo dopo il merge: esito nel registro dello step |
| T9 | `pom.xml`: `jib-maven-plugin.version` 3.5.2 → 3.5.3; `commons-text` 1.15.0 in `dependencyManagement`. `./mvnw -Dskip.installnodenpm -Dskip.npm verify` senza avviso dell'enforcer su `commons-text`; `dependency:tree -Dincludes=org.apache.commons:commons-text` ancora 1.15.0 | coder | AC11 | — | [ ] | 3.5.3: "do not send OAuth2 refresh tokens over plain HTTP" (#4542), CHANGELOG ufficiale |
| T10 | `docs/sicurezza.md`: §5 riscritta (data, strumenti, comandi, numeri per severità prima/dopo, regola per ogni scansione); §5.1 con gli aggiornamenti di B2d; §6 aggiornata (`simple-git`: verificato `generator-jhipster` 9.5.0, pin invariato; `tar` se non risolto da T5; data); §8 se cambiano i gate. `docs/sviluppo-autonomo.md`: DoD §4 se cambiano comandi, riga B2d in §2, registro §6. Skill `verifica` e `leggi-docs/indice.md` se cambiano comandi o sezioni | coder | AC12, AC5 | T1–T9 | [ ] | Numeri da misurare sul run della PR, non copiare quelli di `analisi.md` |
| T11 | `.github/dependabot.yml` (D2): `maven` (`/` e `/starters/ai-ml-integration-starter`), `npm` (`/`), `github-actions` (`/`); cadenza settimanale; `open-pull-requests-limit` esplicito e contenuto; un gruppo per ecosistema con gli aggiornamenti `minor` e `patch`, le major in PR singole | coder | AC13 | — | [ ] | Validità verificata dopo il merge (U2) |

T1, T4, T6, T9 e T11 toccano file o sezioni diverse e possono procedere in parallelo; T2–T3 dipendono da
T1, T7–T8 da T6, T10 chiude.

## (b) Azioni dell'utente

Non sono task di un agente: richiedono l'interfaccia di GitHub o un account.

| Id | Azione | Serve a | Stato |
|----|--------|---------|-------|
| U1 | Richiedere la chiave API NVD (gratuita, <https://nvd.nist.gov/developers/request-an-api-key>) e salvarla come segreto del repository `NVD_API_KEY` (*Settings → Secrets and variables → Actions*). Non blocca il merge: il job funziona anche senza (D1) | AC4b | [ ] |
| U2 | Attivare *Dependabot alerts* (*Settings → Code security*); a scelta anche *Dependabot security updates*. Dopo il merge, controllare che `dependabot.yml` non dia errori | D2, AC13 | [ ] |
| U3 | Chiudere a mano i 15 alert CodeQL "da chiudere" con le motivazioni pronte di `docs/sicurezza.md` §5.2 (12 *Log Injection* → *Won't fix*; 1 *Disabled Spring CSRF* → *False positive*; 2 *Empty password* → *Used in tests*) e riferire quanti alert restano aperti e quali | AC12 (numeri in §5.2) | [ ] |
| U4 | Dopo U2: riferire gli alert Dependabot aperti (pacchetto, severità), così il coder li riporta in §5 o li tratta nello step | AC12 | [ ] |
| U5 | Approvare la spec (decisioni D1–D7 già date il 2026-12-06) | Avvio dello step | [ ] |

## Verifica finale

- [ ] Comandi della skill `verifica` per le aree toccate, con esito riportato (`verify` backend;
      prettier, eslint, test e build frontend; `npm audit` di produzione e completo con i numeri)
- [ ] Run di `security` e `image` della PR verdi secondo le regole decise; report di dependency-check
      e tabella di Trivy allegati o citati nella PR
- [ ] Controllo i18n: non applicabile (nessuna chiave)
- [ ] Revisione del `revisore` senza punti bloccanti
