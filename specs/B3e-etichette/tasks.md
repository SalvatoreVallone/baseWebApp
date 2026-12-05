# B3e — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

I testi da installare sono nella sezione *Testi e chiavi i18n* di `analisi.md`. I task T4, T5 e T6
dipendono dalle risposte dell'utente a D1–D3: se la risposta è "no", il task si marca `[x]` con nota
"escluso da Dn".

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | `src/main/webapp/i18n/it/user-management.json`: aggiungere `home.notFound`, `id` e `imageUrl` nella stessa posizione di `en/user-management.json` | etichette | AC1, AC2, AC5 | — | [ ] | |
| T2 | Tradurre le 15 voci di *Testi da tradurre* in `it/adminAuthority.json`, `it/error.json`, `it/global.json`, `it/metrics.json` e `it/register.json`. Lasciare invariate `metrics.cache.hitPercent` e `metrics.cache.missPercent` | etichette | AC3, AC5 | — | [ ] | |
| T3 | `it/login.json`: riscrivere `login.messages.error.ratelimited` in forma impersonale (sezione *Tono*) | etichette | AC4, AC5 | — | [ ] | |
| T4 | *(Se D2 = sì.)* `src/main/resources/i18n/messages_it.properties`: applicare le 5 correzioni della sezione *Backend* | etichette | AC7, AC5 | D2 | [ ] | |
| T5 | *(Se D1 = A.)* `controlla-i18n.mjs`: leggere `.claude/skills/etichette-i18n/eccezioni-i18n.json`, escludere dall'avviso le voci elencate, stampare il numero di eccezioni applicate, segnalare le eccezioni non più valide e rifiutare le voci senza motivo. Exit code invariato. Creare il file con le 2 voci di *Testi da lasciare* e i loro motivi. Documentare il file in `.claude/skills/etichette-i18n/SKILL.md` (sezione *Controllo*). Prova manuale di AC8 con una voce fittizia, poi rimossa | coder | AC3, AC8, AC6 | D1 | [ ] | |
| T6 | *(Se D3 = sì.)* Correggere gli imperativi e i refusi del frontend `it` elencati in *Fuori ambito*, con i testi che l'analista aggiungerà alla spec | etichette | AC5 | D3 | [ ] | |
| T7 | Verifica: eseguire `node .claude/skills/etichette-i18n/controlla-i18n.mjs` e `npm run prettier:check` (più `npm run lint` se T5 è stato fatto) e riportare l'output nel rapporto | etichette | AC1, AC3, AC6 | T1, T2, T3, T4, T5, T6 | [ ] | |

T1–T4 e T6 toccano solo `src/main/webapp/i18n/it/**` e `src/main/resources/i18n/**`; T5 tocca solo
`.claude/skills/etichette-i18n/`. Etichette e coder possono quindi lavorare in parallelo.

## Verifica finale

- [ ] Comandi della skill `verifica` per le aree toccate, con esito riportato (`prettier:check`; `lint` se T5)
- [ ] Controllo i18n senza chiavi mancanti (exit 0), avviso "valori identici" ridotto alle 2 voci motivate o vuoto con D1 = A
- [ ] Revisione del `revisore` senza punti bloccanti
- [ ] A chiusura (non è compito di questi agenti): togliere la nota "Eccezione da correggere" dalla skill `etichette-i18n` e aggiornare il registro in `docs/sviluppo-autonomo.md`
