# B8 — Modifiche allo schema delle entità

**Stato:** approvata · **Ambito:** framework · **Autore:** analista · **Data:** 2026-12-20

## Contesto e obiettivo

Un consumer creato con `tools/create-app` ha entità JDL in produzione, con un PostgreSQL popolato.
Quando cambia un campo (lunghezza, tipo, nome, obbligatorietà) e rigenera con `jhipster jdl`, i
controlli del CRUD si aggiornano da soli (`@Size` e `@Column(length)` nell'entità, `Validators.maxLength`
in Angular, dati di test), ma lo schema del database esistente no:

- senza `incrementalChangelog` nel `.yo-rc.json` (com'è oggi nella base) JHipster **riscrive il
  changelog originale** dell'entità e il suo CSV dei dati finti. Il checksum Liquibase cambia e in
  `prod` l'app non parte;
- anche con `incrementalChangelog` JHipster 9.5 rileva solo campi aggiunti o rimossi, relazioni e
  valori di default (`base-entity-changes/generator.js`), non lunghezza e tipo;
- `docs/guida-entita-jdl.md` §3 dice che "per cambiare un'entità esistente si rigenera: JHipster crea
  un changelog incrementale". Senza configurazione non è vero, e anche con la configurazione vale solo
  in parte.

Obiettivo: una procedura documentata e verificata per i casi tipici, la tecnica di generazione attiva
di default nella base e nei consumer, e controlli automatici che arrivano ai consumer e fermano la CI
quando un changelog già in `main` viene modificato, o quando lo schema prodotto dai changelog non
corrisponde più alle entità.

## Esito delle prove (2026-12-20)

Le prove sono state fatte su un consumer reale, non solo leggendo il codice.

- **Ambiente:** consumer `provaSchemaApp` creato con
  `node tools/create-app/create-app.mjs --base-name provaSchemaApp --package it.example.prova --repo acme/prova-schema`
  dal commit `387b781` della base, in `/tmp/claude-0/s/077002590318/scratchpad/b8/prova`, con un
  ramo git per scenario.
- **Generatore e database:** generator-jhipster 9.5.0 della base; PostgreSQL `postgres:18.7` in
  Docker.
- **Entità:** `Prodotto { nome String required maxlength(10), codice String maxlength(20), descrizione String, prezzo Integer }`.
- **Dati:** 30 righe caricate dal contesto `faker` al primo avvio `dev`. Il database è stato
  fotografato (`create database … template`) per ripartire dallo stesso stato a ogni scenario.
- **Avvio:** il jar si avvia con `--spring.profiles.active=prod`, con l'utente del DB e il segreto JWT
  passati come argomenti.
- **Test su DB nuovo:** `ProdottoResourceIT` con Testcontainers.

| # | Scenario | Esito osservato |
|---|----------|-----------------|
| P0 | **Com'è oggi** (niente `incrementalChangelog`), `nome` da 10 a 30, `jhipster jdl … --force` | Riscritti `…_added_entity_Prodotto.xml` (`varchar(10)` → `varchar(30)`) e `fake-data/prodotto.csv`. In `prod` l'app **non parte**: `ValidationFailedException: 1 changesets check sum … 20261220074728-1 was: 9:feecb… but is now: 9:d8502…`. In `dev` i changeset con checksum diverso sono 2 (anche il `-data` del CSV), ma l'app **risulta avviata**: Liquibase è asincrono in `dev` e scrive solo `Liquibase could not start correctly, your database is NOT ready`. |
| A0 | `incrementalChangelog: true` aggiunto al `.yo-rc.json` di un consumer con l'entità già generata, `jhipster jdl` senza cambiare il JDL | Cambiano solo `.yo-rc.json` e `.jhipster/Prodotto.json`, dove compare `"incrementalChangelog": false`: JHipster lo scrive per un'entità che ha già il changelog `added_entity` e così ne conserva la forma. Changelog e CSV originali identici. **`--recreate-initial-changelog` non serve, ed è dannoso:** provato, riscrive il changelog originale con lo schema corrente (5 colonne cambiate) e il CSV, cioè lo stesso guasto di P0. |
| A1 | A0 + `nome` da 10 a 30 | JHipster aggiorna entità, frontend e test, ma **non scrive changelog** (lunghezza non rilevata). Changelog originale intatto. Con un changelog nuovo scritto a mano (`modifyDataType` `varchar(30)`), incluso in `master.xml` prima di `jhipster-needle-liquibase-add-incremental-changelog`, l'app riparte in `prod` sul DB esistente e la colonna è `character varying(30)`. |
| A2 | A1 + `codice` da 20 a 5, con 24 righe più lunghe di 5 | Con il solo `modifyDataType` l'app **parte** e i dati sono **troncati senza errori**: Liquibase genera `ALTER TABLE prodotto ALTER COLUMN codice TYPE VARCHAR(5) USING (codice::VARCHAR(5))` e in PostgreSQL il cast esplicito tronca (`colonialism judgemen` → `colon`). Con una `preConditions onFail="HALT"` + `sqlCheck` (conteggio delle righe più lunghe) l'avvio si **ferma** con il messaggio della precondizione. Con un changeset `update … valueComputed="left(codice, 5)"` che lo precede (troncamento deciso esplicitamente) l'avvio va a buon fine. |
| A3 | A2 + `prezzo` da `Integer` a `Long` | JHipster non scrive changelog. `modifyDataType` `bigint` a mano: avvio `prod` OK, colonna `bigint`. |
| A4 | A3 + `descrizione` rinominato `note` | JHipster genera un changelog incrementale con **`addColumn note` + `dropColumn descrizione`**: provato così com'è, avvio OK ma **30 valori su 30 persi**. Sostituito, prima del merge, con `renameColumn`: avvio OK, 30 valori su 30 conservati. |
| A5 | A4 + `categoria String required maxlength(40)` | JHipster genera `addColumn` e, in un changelog `…_constraints_…`, `addNotNullConstraint`. Sul DB con dati l'avvio **fallisce** (`column "categoria" … contains null values`) e il DB resta a metà: la colonna è aggiunta e registrata in `databasechangelog`. Con `defaultNullValue="da definire"` sull'`addNotNullConstraint` l'avvio va a buon fine, sia sul DB rimasto a metà sia su quello pulito. |
| A6 | A5 + nuova entità `Cliente` | Changelog `added_entity_Cliente` incluso **in mezzo** a `master.xml`, alla needle `add-changelog`, sopra le include incrementali esistenti. Nessuna riga esistente cambiata né tolta. |
| A-nuovo | DB nuovo con i changelog di A5 | `dev` su DB vuoto, con i dati `faker`: avvio OK, schema finale corretto. `ProdottoResourceIT` + `ProdottoTest` + `JdlEntityAuthorityTest` su Testcontainers: 17 + 4 verdi. |
| B1 | **`.yo-resolve`** con glob (`…/changelog/*_added_entity_*.xml skip`, `…/fake-data/*.csv skip`), `nome` a 30 + nuova entità `Cliente` | Il glob salta anche il changelog **della nuova entità**, ma JHipster la include in `master.xml`: l'app non parte (`ChangeLogParseException: The file config/liquibase/changelog/20261220080053_added_entity_Cliente.xml …`). |
| B2 | `.yo-resolve` con il **percorso esatto** del changelog e del CSV di `Prodotto` | Changelog originale intatto, quello di `Cliente` generato. `modifyDataType` a mano: avvio `prod` OK, colonna 30. Su DB nuovo, `ProdottoResourceIT` e `ClienteResourceIT` verdi. Per rinomina e campo obbligatorio **non si genera niente**: tutto il changelog va scritto a mano e, se si dimentica, la deriva è silenziosa. |
| T1 | Cosa vedono i test se ci si **dimentica** il changelog (A5 senza la `modifyDataType` di `nome` né quella di `prezzo`) | `ProdottoResourceIT` **verde**: i valori di test sono lunghi `min(10, maxlength)` (`"AAAAAAAAAA"`). Con `hibernate.hbm2ddl.auto: validate` nei profili di test i 17 test falliscono: `wrong column type encountered in column [prezzo] … found [int4], but expecting [bigint]`. Ma senza la sola modifica di lunghezza restano **verdi**: Hibernate non confronta le lunghezze. |
| T2 | Prototipo di IT che confronta `information_schema.columns` con `@Column` (presenza, lunghezza `varchar`, `nullable=false`) delle entità del metamodel JPA | Senza la `modifyDataType` di `nome` **fallisce**: `prodotto.nome: varchar(10) nel DB, length=30 nell'entità`. Ha trovato anche uno scostamento **già presente nella base**, che viene da JHipster: `jhi_user.email` è `varchar(191)` nel changelog iniziale e `length = 254` in `User` (`@Size(max = 254)`). Con i changelog giusti resta solo questo. Codice: `/tmp/claude-0/s/077002590318/scratchpad/b8/SchemaPrototipoIT.java`. |
| G | Controllo git: `git diff --name-status main...<ramo> -- src/main/resources/config/liquibase/` | Sul ramo `--recreate-initial-changelog` mostra `M` sul changelog originale e sul CSV, sui rami A e B2 solo `A` più `M master.xml`, sempre senza righe tolte da `master.xml`. |

**Non provato:**

- un rollback;
- i cambi di tipo che richiedono una conversione non banale (es. `String` → `Integer` con valori non
  numerici): PostgreSQL rifiuta il cast e l'avvio si ferma, ma non è stato eseguito;
- le relazioni (aggiunta o rimozione di una `ManyToOne` con dati);
- la sintassi JDL dei valori di default come alternativa a `defaultNullValue`;
- la suite completa della base con `hbm2ddl.auto: validate`;
- ristoWebApp.

H2 non c'entra: i test e il profilo `dev` usano PostgreSQL (Testcontainers e compose).

## Requisiti

- R1 — Nella base `.yo-rc.json` ha `incrementalChangelog: true`, e così ogni consumer creato o
  aggiornato dalla base (D1, D2).
- R2 — `guida-entita-jdl.md` §3 dice il vero e dà la procedura per i casi tipici: allungare,
  accorciare con dati più lunghi, cambiare tipo, rinominare, aggiungere un campo obbligatorio,
  aggiungere o togliere un campo, nuova entità. Per ognuno dice cosa genera JHipster, cosa si scrive o
  si corregge a mano, con un esempio di changeset, e come si verifica.
- R3 — Uno script senza dipendenze npm fallisce se il ramo, rispetto al ref di confronto, modifica,
  cancella o rinomina un file già presente in `config/liquibase/changelog/` o in
  `config/liquibase/fake-data/`, o se toglie o cambia righe di `config/liquibase/master.xml`. I file
  nuovi e le righe aggiunte a `master.xml`, in qualunque punto, sono ammessi (D3).
  *Modifica dopo la revisione (2026-12-20):* protetta anche `config/liquibase/data/` (`authority.csv`,
  `user.csv`, `user_authority.csv`, caricati con `loadData` dal changelog iniziale e quindi nel suo
  checksum); un `--base` che inizia con `-` è rifiutato con uscita 2.
- R4 — La CI della base e dei consumer esegue lo script a ogni PR verso `main` e a ogni push su
  `main`, in un job che è già fra i check richiesti (D3).
- R5 — Un test di integrazione verifica che lo schema prodotto dai changelog corrisponda alle entità
  JPA: ogni colonna di `@Column` esiste, le `varchar` hanno la `length` dell'entità, le colonne
  `nullable = false` sono `NOT NULL`. I tipi li verifica Hibernate con `validate` nei profili di test.
  Gli scostamenti accettati si dichiarano, con il motivo (D4, D5).
- R6 — `create-app.md` spiega cosa succede in un consumer esistente quando arriva
  `incrementalChangelog`: la prima rigenerazione cambia solo i `.jhipster/*.json`. Spiega anche come
  si risolve il conflitto su `.yo-rc.json`.

## Fuori ambito

- Generare in automatico i changeset di lunghezza o tipo (blueprint o template JHipster):
  costerebbe un adattamento a ogni aggiornamento del generatore.
- Il diff Liquibase contro il modello Hibernate (`liquibase:diff` con `liquibase-hibernate6`) come
  strumento di generazione: è un'alternativa, citata in D4.
- Rollback e migrazioni di dati applicative, oltre agli esempi della guida.
- La correzione di changelog già riscritti nei consumer esistenti: se ce ne sono, è un lavoro del
  consumer (Domande aperte).

## Criteri di accettazione

- **AC1** — Dato `docs/guida-entita-jdl.md`, quando si legge §3, allora la frase sul "changelog
  incrementale" non c'è più. Al suo posto, per ciascun caso di R2, ci sono quello che JHipster genera
  con `incrementalChangelog` e il changeset da scrivere o correggere. Ci sono anche il nome e la
  posizione del file in `master.xml` e i rischi verificati nelle prove: troncamento silenzioso con
  `modifyDataType`, `drop + add` sulla rinomina, `NOT NULL` su una tabella con dati, Liquibase
  asincrono in `dev` che nasconde l'errore. C'è infine il divieto di `--recreate-initial-changelog`
  su un DB esistente.
- **AC2** — Dato un consumer creato con `create-app` dal ramo di B8, con un'entità già generata e
  committata, quando si cambia `maxlength` di un campo nel JDL e si esegue
  `jhipster jdl entities.jdl --force --skip-install --no-insight`, allora `git status` non mostra
  modifiche ai file già presenti in `config/liquibase/changelog/` e `config/liquibase/fake-data/`.
  Allora anche `.yo-rc.json` contiene `"incrementalChangelog": true`.
- **AC3** — Dato lo script di R3 e un repository di prova, quando il ramo modifica un changelog o un
  CSV presente nel ref di confronto, lo cancella o lo rinomina, oppure toglie o cambia una riga di
  `master.xml`, allora esce con codice 1 ed elenca ogni file con il motivo. Se aggiunge solo file
  nuovi o righe nuove di `master.xml`, anche in mezzo, oppure modifica un changelog aggiunto nello
  stesso ramo, esce con 0. Se il ref di confronto non esiste esce con 2. Lo coprono test `node --test`.
- **AC4** — Dato `ci.yml`, quando parte una PR verso `main` o un push su `main`, allora il job
  *Backend (unit + integration)* esegue lo script contro la base della PR (`github.base_ref`) o contro
  `github.event.before`. Dato un consumer creato con `create-app`, il suo `ci.yml` contiene lo stesso
  passo e lo script c'è (`create-app.test.mjs` o il job *Create-app (consumer di prova)* lo
  verificano).
- **AC5** — Dato un consumer con un'entità a cui si è allungato un campo nel JDL senza aggiungere il
  changelog, quando gira `./mvnw verify`, allora il test di R5 fallisce. Il messaggio nomina
  `tabella.colonna` e le due lunghezze. Con il changelog il test passa. Nella base il test passa, con
  gli scostamenti dichiarati secondo D5.
- **AC6** — Dato un consumer con un campo passato da `Integer` a `Long` senza changelog, quando gira
  `./mvnw verify`, allora gli IT falliscono con `Schema validation: wrong column type`. Nella base
  `./mvnw -Dskip.installnodenpm -Dskip.npm verify` resta verde con `validate`.
- **AC7** — Dato un consumer di prova con PostgreSQL popolato, avviato in `prod`, quando si applicano
  in sequenza i casi di R2 seguendo la guida, allora l'app riparte in `prod` dopo ogni caso. Allora
  anche le colonne hanno lunghezza, tipo, nome e `NOT NULL` del JDL, e nessun dato si perde se non
  per una scelta scritta nel changelog. La verifica è manuale (task T8), con l'esito nella nota.
- **AC8** — Dato `create-app.md`, quando si legge §5.1 e la procedura per un consumer esistente,
  allora risulta che su `.yo-rc.json` si tengono `entities` e `lastLiquibaseTimestamp` del consumer e
  `incrementalChangelog` della base. Risulta anche che la prima rigenerazione dopo l'aggiornamento
  cambia solo i `.jhipster/*.json`, da committare.
- **AC9** — Dato `docs/sviluppo-autonomo.md`, quando si legge §2, allora B8 compare in tabella e in
  §2.1. Il registro (§6) e l'indice di `leggi-docs`, se i titoli cambiano, sono aggiornati, e la skill
  `verifica` cita lo script.

## Design proposto

### Tecnica di generazione (D1)

Nel `.yo-rc.json` della base va `"incrementalChangelog": true`. La base non ha entità, quindi per
lei non cambia niente. I consumer lo ricevono in due modi:

- `create-app` copia `.yo-rc.json`;
- `update-from-base` lo porta come delta: la riga di §5.1 *tieni `entities` del consumer e il resto
  della base* già lo fa, e va solo esplicitata.

Con `incrementalChangelog` JHipster non sovrascrive più `master.xml` e `00000000000000_initial_schema.xml`
(`liquibase/files.js`, `override: !incrementalChangelog`), e scrive i CSV dei dati finti con il
timestamp. Restano a mano:

| Caso | Cosa genera JHipster (provato) | Cosa si fa a mano |
|------|-------------------------------|-------------------|
| Allungare | niente | `modifyDataType` in un changelog nuovo |
| Accorciare | niente | `modifyDataType` preceduto da una `preConditions onFail="HALT"` con `sqlCheck` sulle righe più lunghe, **oppure** da un `update` che decide cosa fare dei dati; mai il solo `modifyDataType`, che in PostgreSQL tronca in silenzio |
| Cambiare tipo | niente | `modifyDataType` (cast `USING` di Liquibase); per conversioni non banali uno `sql` esplicito |
| Rinominare | `addColumn` + `dropColumn` (perdita dei dati) | sostituire, **prima del merge**, il changelog generato con `renameColumn` (è un file nuovo, non ancora in `main`) |
| Campo obbligatorio nuovo | `addColumn` + `addNotNullConstraint` (fallisce su tabella con dati) | aggiungere `defaultNullValue` (o un `update`) nel changelog generato, prima del merge |
| Campo aggiunto o tolto, nuova entità | changelog corretto | niente (per un campo tolto: è una scelta di cancellare i dati) |

Il changelog scritto a mano:

- si chiama `<timestamp UTC>_updated_entity_<Entità>_<cosa>.xml`, col timestamp da
  `date -u +%Y%m%d%H%M%S` (D6);
- si include in `master.xml` subito prima di `jhipster-needle-liquibase-add-incremental-changelog`,
  dove JHipster mette i suoi changelog incrementali (provato: l'ordine resta quello dell'inclusione).

### Controllo append-only (D3)

Lo script è `tools/liquibase/controlla-append-only.mjs` (nome indicativo; non va sotto
`tools/create-app/`, che ai consumer non arriva) e prende `--base <ref>`:

- `git diff --name-status --diff-filter=MDRT <base>...HEAD` sui due percorsi: ogni riga è un errore;
- `git diff <base>...HEAD -- master.xml`: ogni riga tolta (`-`) è un errore.

Il diff a tre punti confronta con il merge-base, quindi i file aggiunti nello stesso ramo e corretti
dopo (A4, A5) sono ammessi. Le eccezioni vanno in un file versionato con il motivo, così la deroga si
vede nella PR. *Modifica dopo la revisione (2026-12-20):* la deroga è legata alla versione del file.
`tools/liquibase/eccezioni-append-only.json` ha la forma
`{ "eccezioni": [{ "file": "<percorso>", "blob": "<hash>", "motivo": "<perché>" }] }`, con `blob`
uguale a `git rev-parse HEAD:<percorso>` (o `"cancellato"` se in HEAD il file non c'è più, per
cancellazione o rinomina). Una violazione è derogata solo se il blob coincide: una modifica
successiva dello stesso file torna a essere una violazione. Una voce con blob diverso su un file
toccato dal ramo è una violazione (uscita 1); una voce su un file non toccato dal ramo (di norma
dopo il merge) dà solo un avviso (`::warning::`), come deciso dall'utente dopo la revisione
(2026-12-20). Voce senza `motivo` o con `blob` malformato: uscita 2. In `ci.yml`:

- è un passo del job *Backend*, già richiesto dal ruleset, con `actions/checkout` a
  `fetch-depth: 0` e `actions/setup-node` (Node 24);
- su `pull_request` il ref è `origin/${{ github.base_ref }}`, su `push` è
  `${{ github.event.before }}`; su `workflow_dispatch` il passo si salta;
- i test `node --test tools/liquibase/*.test.mjs` girano nello stesso passo.

### Coerenza schema/entità (D4, D5)

Un IT generico in `src/test/java/com/basewebapp/config/` (nome indicativo `SchemaEntitaCoerenzaIT`,
sul modello del prototipo T2) usa `@IntegrationTest`, quindi Testcontainers con i changelog
applicati. Scorre `EntityManagerFactory.getMetamodel().getEntities()` e, per ogni campo con
`@Column`, interroga `information_schema.columns`. Le regole:

- la colonna deve esistere;
- per un `String` mappato su `character varying` la lunghezza deve essere uguale a `length`;
- se `nullable = false`, la colonna deve essere `NOT NULL`.

Gli scostamenti accettati stanno in un elenco nel test, con il motivo. Si salta solo ciò che non ha
`@Column` (relazioni, campi `@Transient`). Per i tipi: `ddl-auto` e `hibernate.hbm2ddl.auto` a
`validate` in `application-testdev.yml` e `application-testprod.yml`. Il file oggi ha `none` con un
`TODO` di JHipster; la prova T1 mostra che `validate` coglie i tipi. L'IT arriva ai consumer con la
rinomina del package e copre anche le loro entità senza scrivere test.

## Impatti

| Area | Impatto | Riferimento |
|------|---------|-------------|
| API (`/api/v1`, errori RFC 7807) | Nessuno. Il test T2 segnala però che oggi un'email di 192–254 caratteri passa `@Size` e fallisce sul DB (errore 500), da decidere in D5 | `docs/convenzioni-api.md` |
| Modello dati / JDL | `incrementalChangelog` nella base e nei consumer; procedura per i cambi di schema; nessun changelog nuovo nella base, salvo D5 opzione b | `docs/guida-entita-jdl.md` §3, §5 |
| Sicurezza (accessi, log, dati sensibili) | Nessun accesso nuovo. Integrità dei dati: troncamento silenzioso e perdita sulla rinomina diventano rischi documentati, la deriva fra schema ed entità diventa un test rosso | `docs/sicurezza.md` §8 |
| CI | Passo nuovo nel job *Backend* (`fetch-depth: 0`, Node); profili di test con `validate`; IT nuovo. Arrivano ai consumer con `ci.yml` | `.github/workflows/ci.yml` |
| create-app / update-from-base | Nessuna modifica agli script prevista: `.yo-rc.json`, `tools/liquibase/` e `ci.yml` si copiano già. Da verificare che `create-app.test.mjs` non confronti `.yo-rc.json` chiave per chiave. Documentazione §4, §5.1 | `docs/create-app.md` |
| Consumer esistenti (ristoWebApp) | All'aggancio o al primo aggiornamento ricevono `incrementalChangelog`, lo script e l'IT. La prima rigenerazione cambia solo `.jhipster/*.json`. Se in passato un changelog è stato riscritto, lo script non lo vede (confronta solo il ramo), ma l'IT di coerenza rivela la deriva | `docs/create-app.md` §5, §6 |
| Frontend | Nessuno | |
| Starter AI/ML | Nessuno | |

## Testi e chiavi i18n

Nessun testo visibile all'utente: i messaggi dello script e dei test sono per lo sviluppatore, in
italiano, come quelli di `create-app`. Nessun task per `etichette`.

## Rischi e decisioni

- **Rischio — Liquibase asincrono in `dev`.** Con un checksum rotto l'app `dev` sembra avviata (P0).
  Va scritto nella guida: in `dev` si cerca `Liquibase could not start correctly` nel log. La CI lo
  copre con lo script e con gli IT, dove Liquibase è sincrono.
- **Rischio — precondizione su DB nuovo con dati finti.** Una `preConditions onFail="HALT"` per
  l'accorciamento ferma anche un DB `dev` nuovo, se il CSV `faker` originale ha valori più lunghi.
  Nella prova A2 l'ha evitato l'`update` messo prima. La guida deve dire di scegliere esplicitamente
  per i dati.
- **Rischio — falsi positivi dell'IT** su mappature non generate da JHipster (es. `@Column` senza
  `length` su un tipo non stringa, `columnDefinition`). Mitigazione: si controllano solo i `String` su
  `character varying`, più l'elenco degli scostamenti.
- **Rischio — `validate` nei profili di test** può far fallire IT della base oggi verdi per
  scostamenti di tipo non ancora visti. Si scopre col primo `verify` (T5).
- **Rischio — `lastLiquibaseTimestamp`** in `.yo-rc.json` cambia a ogni changelog incrementale: è un
  conflitto in più in `update-from-base`, e si tiene quello del consumer (AC8).

## Decisioni (approvate dall'utente il 2026-12-20)

L'utente ha approvato tutte le raccomandazioni: D1 a), D2 a), D3 a) con file di eccezioni
versionato e vuoto, D4 a), D5 a), D6 come raccomandato.

- **D1 — Tecnica di generazione.**
  - *a)* `incrementalChangelog: true`. Changelog e CSV originali mai riscritti (A0–A6); JHipster
    genera da solo campi aggiunti e tolti, relazioni e nuove entità; restano a mano lunghezza e tipo,
    e vanno corretti la rinomina e il `NOT NULL`.
  - *b)* `.yo-resolve` con l'elenco dei changelog esistenti. Il glob rompe le entità nuove (B1);
    l'elenco per file va aggiornato a ogni entità; per rinomina e campi nuovi non genera niente e la
    deriva è silenziosa (B2).
  - *c)* Status quo: dopo ogni rigenerazione si ripristina a mano il changelog originale
    (`git restore`). Si dimentica facilmente, e lo script lo imporrebbe comunque.
  - *Raccomandata a)*: è l'unica che genera da sola una parte delle modifiche e non richiede di
    mantenere elenchi. È anche la scelta prevista da JHipster.
- **D2 — Dove si imposta.**
  - *a)* Nel `.yo-rc.json` della base: arriva ai consumer da `create-app` e `update-from-base` senza
    codice nuovo.
  - *b)* Solo `create-app` la aggiunge al consumer: serve codice nello script e la base resta diversa
    dai consumer.
  - *Raccomandata a).*
- **D3 — Controllo append-only.**
  - *a)* Script git sul diff del ramo, passo del job *Backend*. Nessun check nuovo da aggiungere al
    ruleset; vede ogni modifica dei file in `main`; non vede le riscritture già entrate in `main`.
  - *b)* Elenco dei checksum versionato e confrontato da un test: funziona anche senza storia git, ma
    va aggiornato a ogni changelog e chi riscrive un changelog può aggiornarlo nella stessa PR.
  - *c)* Job che applica a un PostgreSQL i changelog di `main` e poi quelli del ramo: è la prova più
    fedele (vede anche le migrazioni che falliscono), ma è più lenta e non ha dati reali.
  - *Raccomandata a)*, con un file di eccezioni versionato e vuoto: la deroga resta visibile nella
    PR. Va deciso anche se ammettere le eccezioni (es. un aggiornamento di JHipster che tocca
    `00000000000000_initial_schema.xml`, che romperebbe comunque i DB esistenti dei consumer).
- **D4 — Test di coerenza schema/entità.**
  - *a)* IT generico (R5) più `validate` nei profili di test.
  - *b)* Solo `validate`: coglie i tipi ma non le lunghezze (T1), quindi non il caso più comune.
  - *c)* Nessun test, solo la guida.
  - *Raccomandata a)*: il prototipo T2 ha colto il caso che `ProdottoResourceIT` lascia passare, più
    uno scostamento reale nella base.
- **D5 — `jhi_user.email`, `varchar(191)` nel DB contro `length = 254` nell'entità (da JHipster).**
  - *a)* Scostamento dichiarato nell'elenco dell'IT, con il motivo (eredità di JHipster, pensata per
    gli indici MySQL): nessuna divergenza di schema da JHipster.
  - *b)* Changelog nuovo nella base, `modifyDataType` `varchar(254)`: toglie l'errore 500 sulle email
    lunghe, ma tocca `jhi_user` nei DB di tutti i consumer al primo aggiornamento.
  - *Raccomandata a)* per B8, che resta sullo scopo, con b) come fix piccolo successivo se l'utente
    lo vuole.
  - *Esito:* a) in B8; b) fatta dopo il merge come fix piccolo (2026-12-20,
    `20261220231023_updated_entity_User_email.xml`): lo scostamento non è più dichiarato.
- **D6 — Nome e autore dei changelog scritti a mano.**
  - *Raccomandato:* `<timestamp>_updated_entity_<Entità>_<cosa>.xml`, simile ai nomi di JHipster ma
    distinguibile.
  - L'attributo `author` è il `baseName` del consumer: mai `jhipster`, così si distinguono da quelli
    generati.
  - *Alternativa:* nessuna regola.

## Domande aperte

- [x] D1–D6: approvate le raccomandazioni (sopra).
- [x] ristoWebApp non è ancora in produzione (risposta dell'utente, 2026-12-20): nessun recupero
  dedicato; riceve `incrementalChangelog`, script e IT all'aggancio.
