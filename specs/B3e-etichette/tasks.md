# B3e — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

I testi da installare sono nella sezione *Testi e chiavi i18n* di `analisi.md`. Le decisioni D1–D4
sono già prese (sezione *Decisioni dell'utente*).

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | `src/main/webapp/i18n/it/user-management.json`: aggiungere `home.notFound`, `id` e `imageUrl` nella stessa posizione di `en/user-management.json` | etichette | AC1, AC2, AC5 | — | [x] | Chiavi aggiunte nelle posizioni di `en` (verificato dal revisore) |
| T2 | Tradurre le 15 voci di *Testi da tradurre* in `it/adminAuthority.json`, `it/error.json`, `it/global.json`, `it/metrics.json` e `it/register.json`. Lasciare invariate `metrics.cache.hitPercent` e `metrics.cache.missPercent` | etichette | AC3, AC5 | — | [x] | 15 voci tradotte; le 2 metriche invariate |
| T3 | `it/login.json`: riscrivere `login.messages.error.ratelimited` in forma impersonale (sezione *Tono*) | etichette | AC4, AC5 | — | [x] | Forma impersonale, `<strong>` preservato |
| T4 | `src/main/resources/i18n/messages_it.properties`: applicare le 5 correzioni della sezione *Backend* | etichette | AC7, AC5 | — | [x] | 5 correzioni, file UTF-8, chiavi allineate a `en` |
| T5 | `controlla-i18n.mjs`: leggere `.claude/skills/etichette-i18n/eccezioni-i18n.json`, escludere dall'avviso le voci elencate, stampare il numero di eccezioni applicate, segnalare le eccezioni non più valide e rifiutare le voci senza motivo. Exit code invariato. Creare il file con il contenuto della sezione *File di eccezioni*. Documentare il file in `.claude/skills/etichette-i18n/SKILL.md` (sezione *Controllo*). Prova manuale di AC8 con una voce fittizia, poi rimossa | coder | AC3, AC6, AC8 | — | [x] | Script, `eccezioni-i18n.json` e nota in `SKILL.md`. Provati a mano: eccezioni applicate (2), voce senza motivo rifiutata, chiave sparita e valore non più identico segnalati, JSON non valido segnalato; exit code invariato. Voci fittizie rimosse |
| T6 | Correggere i 4 imperativi e i 2 refusi della sezione *Imperativi e refusi del frontend* in `it/register.json`, `it/reset.json`, `it/error.json` e `it/user-management.json` | etichette | AC9, AC5 | — | [x] | `user-management.json` è toccato anche da T1: stesso proprietario, nessun conflitto. 4 imperativi e 2 refusi corretti |
| T7 | Verifica: eseguire `node .claude/skills/etichette-i18n/controlla-i18n.mjs`, `npm run prettier:check` e `npm run lint`, e riportare l'output nel rapporto | etichette | AC1, AC3, AC6 | T1, T2, T3, T4, T5, T6 | [x] | AC3 è verificabile solo dopo T5. Controllo i18n exit 0 con 2 eccezioni; `prettier:check` e `lint` exit 0 |

T1–T4 e T6 toccano solo `src/main/webapp/i18n/it/**` e `src/main/resources/i18n/**`; T5 tocca solo
`.claude/skills/etichette-i18n/`. Etichette e coder possono quindi lavorare in parallelo.

## Verifica finale

- [x] Comandi della skill `verifica` per le aree toccate, con esito riportato (`prettier:check`, `lint`)
- [x] Controllo i18n senza chiavi mancanti (exit 0), senza avviso "valori identici" e con 2 eccezioni motivate dichiarate
- [x] Revisione del `revisore` senza punti bloccanti
- [x] A chiusura (non è compito di questi agenti): togliere la nota "Eccezione da correggere" dalla skill `etichette-i18n`, aggiornare il registro in `docs/sviluppo-autonomo.md` e aggiungere B3e2 alla roadmap
