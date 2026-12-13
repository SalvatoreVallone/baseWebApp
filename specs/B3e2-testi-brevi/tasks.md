# B3e2 — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

I testi e le eccezioni sono in `analisi.md` (*Esito dei 71 valori*, *Motivi standard*, *Testi e
chiavi i18n*). I task sono scritti per le opzioni **raccomandate** di D1–D5: se l'utente ne sceglie
altre, l'analista li aggiorna prima che si parta. Nessun task parte finché la spec è in `bozza`.

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | Tradurre le 21 voci di *Da tradurre* in `it/adminAuthority.json`, `it/error.json`, `it/global.json`, `it/health.json`, `it/metrics.json`, `it/user-management.json`. Preservare `{{otherEntity}}` | etichette | AC3, AC10 | — | [x] | |
| T2 | Tradurre i dubbi secondo D2 (raccomandazione: le 4 voci di *Dubbi* in `it/health.json`, `it/metrics.json`, `it/user-management.json`) | etichette | AC3, AC10 | D2 | [x] | |
| T3 | `it/settings.json`: spostare `settings.form.language` prima di `settings.form.button`, come in `en/settings.json`. Valori invariati | etichette | AC4, AC10 | — | [x] | |
| T4 | Creare `src/main/webapp/i18n/eccezioni-i18n.json` con le 2 voci di `.claude/skills/etichette-i18n/eccezioni-i18n.json` (motivo invariato) e tutte le voci "lascia" finali (46 con D2 raccomandata), ciascuna con il testo del suo codice in *Motivi standard*, nell'ordine dei file `it` | etichette | AC2, AC5, AC10 | D1, D2, D4 | [x] | Il file vecchio lo rimuove il coder in T5 |
| T5 | `controlla-i18n.mjs`: (a) togliere la soglia di 3 parole dall'avviso "valori identici" (D1-A) e aggiornare il commento; (b) leggere le eccezioni da `<radice>/src/main/webapp/i18n/eccezioni-i18n.json` invece che dalla cartella dello script (D4-B); (c) opzione `--rigoroso`: exit 1 se l'avviso "valori identici", le eccezioni rifiutate o quelle non più valide non sono vuoti, con una riga finale che dice quale regola ha fallito; senza l'opzione exit code invariato (D3-C); (d) rimuovere `.claude/skills/etichette-i18n/eccezioni-i18n.json` | coder | AC5, AC6, AC7, AC11 | D1, D3, D4 | [x] | Fatto. Prove su copie in cartella temporanea: progetto sintetico senza file → nessuna eccezione, "ID" nell'avviso, exit 0 / 1 con `--rigoroso` (AC5); valore fittizio "Health" → avviso, exit 0 / 1; eccezione breve → applicate 49, `--rigoroso` exit 0; valore non più identico → "non più valide", exit 0 / 1; motivo vuoto → "rifiutate", exit 0 / 1 (AC6, AC7). Disparità: exit 1 con e senza opzione |
| T6 | Aggiornare `.claude/skills/etichette-i18n/SKILL.md` (sezione *Controllo*: niente soglia, percorso del file di eccezioni, motivi standard, `--rigoroso` e il suo uso in CI) e la riga i18n di `.claude/skills/verifica/SKILL.md` | coder | AC10 | T5 | [x] | Fatto. Anche i motivi standard elencati nella skill |
| T7 | `.github/workflows/ci.yml`, job `frontend`: passo "Controllo i18n" con `node .claude/skills/etichette-i18n/controlla-i18n.mjs --rigoroso`, dopo `actions/setup-node` e prima di `npm ci` | coder | AC8, AC10 | T5 | [x] | Fatto. Esito della CI da leggere nella PR |
| T8 | Correggere i 4 testi di *Testi non identici* in `it/metrics.json` (D5) | etichette | AC12, AC10 | D5 | [x] | Stesso file di T1/T2: stesso proprietario, nessun conflitto |
| T9 | Verifica finale: eseguire lo script senza e con `--rigoroso` (AC1, AC2, exit 0), `npm run prettier:check`, `npm run lint`, `npm run webapp:build:prod` e cercare un testo di motivo nell'output del build (AC9); controllare che il diff tocchi solo i percorsi di AC10 | coder | AC1, AC2, AC3, AC9, AC10, AC11 | T1–T8 | [x] | Fatto. Script exit 0, 48 eccezioni applicate, nessun avviso; `--rigoroso` exit 0. `prettier:check`, `lint`, `webapp:build:prod` verdi; motivo "Percentile, notazione statistica" assente da `target/classes/static`. Diff nei percorsi di AC10, nessun file `en` toccato |

T1–T4 e T8 toccano solo `src/main/webapp/i18n/**`; T5–T7 solo `.claude/skills/**` e
`.github/workflows/ci.yml`. Etichette e coder possono lavorare in parallelo; T9 aspetta entrambi.

## Verifica finale

- [x] Comandi della skill `verifica` per le aree toccate, con esito riportato (`prettier:check`, `lint`, build di produzione)
- [x] Controllo i18n senza chiavi mancanti e, con `--rigoroso`, exit 0
- [ ] CI della PR verde, compreso il passo "Controllo i18n"
- [ ] Revisione del `revisore` senza punti bloccanti
- [ ] A chiusura (non è compito di questi agenti): registro e tabella di `docs/sviluppo-autonomo.md`
