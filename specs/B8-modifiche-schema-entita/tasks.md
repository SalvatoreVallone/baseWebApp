# B8 — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

Spec in **bozza**: i task valgono per le raccomandazioni di D1–D6 e vanno rivisti dopo le decisioni
dell'utente. Nessun task per `etichette`: non ci sono testi visibili.

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | `.yo-rc.json` della base: `"incrementalChangelog": true` (ordine alfabetico delle chiavi, Prettier). Controllare che `create-app.test.mjs` e `update-from-base` non dipendano dall'insieme esatto delle chiavi | coder | AC2 | — | [ ] | |
| T2 | Script `tools/liquibase/controlla-append-only.mjs` (solo moduli di Node, `--base <ref>`, uscite 0/1/2, messaggi in italiano con file e motivo) secondo il *Design* di `analisi.md`, con l'eventuale file delle eccezioni di D3. Test `node --test` su un repository git temporaneo: modifica, cancellazione, rinomina di changelog e CSV, riga tolta o cambiata in `master.xml` → 1; file nuovi, righe aggiunte in mezzo a `master.xml`, changelog aggiunto e poi corretto nello stesso ramo → 0; ref inesistente → 2 | coder | AC3 | — | [ ] | |
| T3 | `ci.yml`, job *Backend*: `fetch-depth: 0`, `actions/setup-node` (Node 24), passo che esegue i test dello script e lo script, contro `origin/${{ github.base_ref }}` su `pull_request` e `${{ github.event.before }}` su `push` (saltato su `workflow_dispatch` e sul primo push, quando `before` è tutto zeri). Controllare che il passo arrivi al consumer di prova del job *Create-app* (fuori dai marcatori `create-app:*-solo-base`) e aggiungere a `create-app.test.mjs` la verifica che script e passo ci sono | coder | AC4 | T2 | [ ] | |
| T4 | IT generico di coerenza schema/entità in `src/test/java/com/basewebapp/config/` (modello: `/tmp/claude-0/s/077002590318/scratchpad/b8/SchemaPrototipoIT.java`, da ripulire: stile del repo, Javadoc, elenco degli scostamenti con motivo, messaggio `tabella.colonna: …`). `jhi_user.email` secondo D5. Prova: su una copia con un'entità, allungare un campo senza changelog → rosso con il messaggio atteso, con il changelog → verde | coder | AC5 | — | [ ] | |
| T5 | `application-testdev.yml` e `application-testprod.yml`: `ddl-auto` e `hibernate.hbm2ddl.auto` a `validate` (commento in stile `B8 — vedi docs/guida-entita-jdl.md §3`). `./mvnw -Dskip.installnodenpm -Dskip.npm verify` completo verde nella base. Prova: `Integer` → `Long` senza changelog → `Schema validation: wrong column type` | coder | AC6 | — | [ ] | Se compaiono scostamenti di tipo nella base, fermarsi e riportarli: scelta da fare con l'utente |
| T6 | `docs/guida-entita-jdl.md` §3: togliere "JHipster crea un changelog incrementale". Aggiungere `incrementalChangelog` (cosa fa, `--recreate-initial-changelog` vietato su DB esistenti) e la tabella dei casi di `analisi.md` con un changeset d'esempio per ciascuno: `modifyDataType`, precondizione o `update` per accorciare, `renameColumn` al posto di `drop + add`, `defaultNullValue`. Spiegare anche nome e posizione in `master.xml` (D6), Liquibase asincrono in `dev`. In §5 (DoD): lo script append-only e l'IT di coerenza. Gli esempi vanno provati in T8 | coder | AC1 | — | [ ] | |
| T7 | `docs/create-app.md`: §5.1 riga `.yo-rc.json` (`entities` e `lastLiquibaseTimestamp` del consumer, il resto della base, compreso `incrementalChangelog`); in §5 o §6 il passo per un consumer con entità già generate (una rigenerazione, commit dei soli `.jhipster/*.json`); §7 se cambia la verifica | coder | AC8 | T1, T3 | [ ] | |
| T8 | Prova end-to-end, non in CI. Consumer creato con `create-app` dal ramo, entità con dati su PostgreSQL in `prod`; poi i casi di R2 in sequenza seguendo la guida di T6, riavviando in `prod` dopo ciascuno. Controllare `information_schema.columns` e i conteggi dei dati; aggiungere un DB nuovo (`dev` con `faker`, IT dell'entità). Riportare comandi ed esiti nella nota | coder | AC2, AC7 | T1, T4, T5, T6 | [ ] | Rifà le prove A0–A6 di `analisi.md`, ma con la guida scritta |
| T9 | Documentazione di processo: `sviluppo-autonomo.md` §2 (riga B8, §2.1) e §6 (registro); indice di `leggi-docs` se cambiano i titoli di `guida-entita-jdl.md`; skill `verifica` (comando dello script in locale: `node tools/liquibase/controlla-append-only.mjs --base origin/main`); *Convenzioni aggiunte* di `stile-codice` (changelog a mano: nome e autore) | coder | AC9 | T2, T6 | [ ] | |
| T10 | Verifica finale (skill `verifica`): `./mvnw -Dskip.installnodenpm -Dskip.npm verify`, `node --test tools/liquibase/*.test.mjs tools/create-app/*.test.mjs`, `npm run lint`, `npm run prettier:check`, script append-only sul ramo contro `origin/main` | coder | AC1–AC9 | T1–T9 | [ ] | |

## Verifica finale

- [ ] Comandi della skill `verifica` per le aree toccate, con esito riportato
- [ ] Controllo i18n senza chiavi mancanti (nessuna chiave nuova attesa)
- [ ] Revisione del `revisore` senza punti bloccanti
