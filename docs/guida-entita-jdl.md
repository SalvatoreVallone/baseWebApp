# Guida — aggiungere un'entità via JDL

> Come si aggiunge un'entità di dominio alla piattaforma (o a un consumer) usando **JDL**, il
> single source of truth di JHipster. Prodotta nello step **B1**.

---

## 1. Principio

Le entità **non si scrivono a mano**: si descrivono in un file `.jdl` e si generano con JHipster
(entità JPA, repository, service, DTO/mapper, REST, changelog Liquibase, schermate Angular, test).
Modificare a mano i file generati è contro le convenzioni: si cambia il JDL e si **rigenera**.

Prerequisiti ambiente (già presenti su questa macchina, vedi log di sessione):
`node` (via nvm), `generator-jhipster` globale, Java 21.

```bash
export NVM_DIR="$HOME/.nvm"; . "$NVM_DIR/nvm.sh"; nvm use --lts
jhipster --version   # 9.x
```

---

## 2. Scrivere il JDL

Le entità stanno in `entities.jdl`, separato da `app.jdl` (che descrive l'applicazione). In un
consumer creato con `create-app` il file c'è già, con soli commenti che rimandano qui (`create-app.md`
§3.2 della base); nella base non esiste, perché la base non ha entità. Esempio:

```jdl
@EntityAuthority(ROLE_ADMIN)
entity Customer {
  firstName String required
  lastName String required
  email String
}

@EntityAuthority(ROLE_ADMIN)
entity Invoice {
  issuedAt Instant required
  amount BigDecimal required
  notes TextBlob
}

relationship ManyToOne {
  Invoice{customer(lastName)} to Customer
}

// opzioni: DTO, service layer, paginazione
dto Customer, Invoice with mapstruct
service Customer, Invoice with serviceClass
paginate Invoice with infinite-scroll
```

Riferimento sintassi: <https://www.jhipster.tech/jdl/>.

> **`@EntityAuthority(ROLE_ADMIN)` su ogni entità (B7, obbligatoria).** Il default di `/api/**` è
> `ROLE_ADMIN` (§4). Con l'annotazione JHipster genera il controller con `@PreAuthorize` admin, le
> rotte Angular con `authorities: ['ROLE_ADMIN']` e `<Entità>ResourceIT` già autenticato come admin;
> senza, `<Entità>ResourceIT` usa `@WithMockUser` (`ROLE_USER`), riceve `403` su ogni chiamata e la CI
> diventa rossa. `JdlEntityAuthorityTest` legge `.jhipster/*.json` e fallisce, con il nome
> dell'entità, se l'annotazione manca.

---

## 3. Generare

Dalla root del progetto:

```bash
# importa SOLO le entità (non ri-scaffolda l'app)
jhipster jdl entities.jdl

# in CI / rigenerazioni non interattive
jhipster jdl entities.jdl --force --skip-install --no-insight

# dopo OGNI generazione: completa il codice Java generato, poi lo formatta (B12)
node tools/regole-java/completa-generato.mjs | xargs -r npx prettier --write

# e formatta le pagine generate (B11)
npx prettier --write 'src/main/webapp/app/entities/**/*.html'
```

> **Pagine HTML (B11).** Con una relazione molti-a-molti JHipster genera pagine che non rispettano il Prettier del
> progetto: senza il secondo comando la CI fallisce su `npm run prettier:check`.

> **`completa-generato.mjs` (B12).** Porta il codice generato alle regole del progetto: importa le classi
> che JHipster scrive col nome qualificato, scrive i Javadoc dei metodi che genera sempre uguali, mette su
> `GET /api/<entità>/count` (opzione `filter`) il `@PreAuthorize` dell'elenco, che nasce senza. Tocca solo i
> file generati delle entità, `EntityMapper` e `CacheConfiguration`, ed è ripetibile: dopo una
> rigenerazione `git diff` non mostra cambi. I metodi che non riconosce si completano a mano. Senza lo
> script la CI fallisce sui Javadoc e sui nomi qualificati (`checkstyle:check@regole-java`) e, con
> `filter`, su `SecurityRulesTest`.

Genera/aggiorna: `domain/`, `repository/`, `service/` (+`dto`,`mapper`), `web/rest/`, i changelog
Liquibase in `src/main/resources/config/liquibase/changelog/` (con i dati finti in `fake-data/`), le
pagine Angular e i test. Le annotazioni del JDL (`@EntityAuthority`, §2) finiscono in
`.jhipster/<Entità>.json` e valgono anche nelle rigenerazioni successive.

> **Vincolo Liquibase — append-only.** Un changelog già in `main` non si modifica, non si cancella e
> non si rinomina, e da `master.xml` non si tolgono righe: su un DB che l'ha già applicato il
> checksum cambia e in `prod` l'app non parte. Ogni modifica allo schema è un changelog **nuovo**.
> Lo controllano lo script `tools/liquibase/controlla-append-only.mjs` (job *Backend* della CI, §5)
> e, per lo schema che ne risulta, `SchemaEntitaCoerenzaIT`.
>
> Lo script protegge tutto ciò che sta sotto `config/liquibase/`, in qualunque sottocartella; ignora un cambio dei
> soli permessi del file (B11). Un changelog incluso da un'altra cartella non è controllato: vanno tenuti lì.
>
> Vale anche per i CSV di `config/liquibase/data/` (`authority.csv`, `user.csv`,
> `user_authority.csv`): li carica con `loadData` il changelog iniziale, quindi entrano nel suo
> checksum. Un ruolo o un utente nuovo va in un changelog nuovo (`insert` o `loadData` di un CSV
> nuovo), non nei CSV esistenti.

### 3.1 Changelog incrementali (`incrementalChangelog`)

Il `.yo-rc.json` ha `"incrementalChangelog": true` (B8; arriva ai consumer da `create-app` e
`update-from-base`). Con questa opzione JHipster:

- per un'entità nuova scrive `<timestamp>_added_entity_<Entità>.xml` e lo include in `master.xml`;
- per un'entità già generata **non riscrive** il changelog originale né il suo CSV: confronta il JDL
  con `.jhipster/<Entità>.json` e scrive solo i changelog delle differenze che sa rilevare
  (`<timestamp>_updated_entity_<Entità>.xml`, più `…_migrate_…` per i dati finti e `…_constraints_…`
  per i vincoli);
- non sovrascrive più `master.xml` e `00000000000000_initial_schema.xml`: aggiunge le righe alle
  needle.

Rileva campi aggiunti o tolti, relazioni e valori di default. **Non rileva** lunghezza, tipo e
obbligatorietà di un campo esistente, e una rinomina la vede come un campo tolto più uno aggiunto:
questi casi si completano a mano (§3.2).

Per un'entità generata prima dell'opzione, la prima rigenerazione scrive
`"incrementalChangelog": false` nel suo `.jhipster/<Entità>.json` (così JHipster conserva la forma
dei changelog esistenti), cambia solo quel file e lascia intatti changelog e CSV: va committato così
(`create-app.md` §5 della base).

> **Vietato `--recreate-initial-changelog` su un DB esistente.** Riscrive il changelog originale di
> ogni entità con lo schema corrente, e il suo CSV: è lo stesso guasto di un changelog modificato
> (checksum diverso, l'app non parte in `prod`). Serve solo a un progetto mai andato in produzione,
> che ricrea il DB da zero.

### 3.2 Cambiare un'entità esistente: i casi

Si cambia il JDL, si rigenera come sopra, poi si guarda `git status` sotto `config/liquibase/`: i file
già presenti non devono risultare modificati. Cosa resta da fare, caso per caso (provato su
PostgreSQL con dati, B8):

| Caso | Cosa genera JHipster | Cosa si fa a mano |
|------|----------------------|-------------------|
| Allungare un campo (`maxlength` più grande) | niente | changelog nuovo con `modifyDataType` |
| Accorciare un campo con dati più lunghi | niente | `modifyDataType` preceduto da una precondizione che ferma l'avvio **o** da un `update` che decide cosa fare dei dati; **mai** il solo `modifyDataType` |
| Cambiare tipo (`Integer` → `Long`) | niente | changelog nuovo con `modifyDataType`; per conversioni non banali uno `sql` esplicito |
| Rinominare un campo | `addColumn` del nuovo più `dropColumn` del vecchio: **perde i dati** | sostituire, prima del merge, i changeset generati con `renameColumn` |
| Aggiungere un campo obbligatorio (`required`) | `addColumn` più `addNotNullConstraint` in `…_constraints_…`: **fallisce** su una tabella con dati | aggiungere `defaultNullValue` (o un `update` prima) al changeset generato, prima del merge |
| Aggiungere o togliere un campo, nuova entità | il changelog giusto | niente (togliere un campo cancella i dati della colonna: è una scelta) |

I changelog generati da JHipster nello stesso ramo sono file nuovi, non ancora in `main`: si possono
correggere finché la PR non è unita. Gli esempi seguono le regole di §3.3 (nome del file, `author`);
`Prodotto` sta per la tabella dell'entità, `20261220090000` per il timestamp.

**Allungare** (`nome` da `maxlength(10)` a `maxlength(30)`),
`20261220090000_updated_entity_Prodotto_nome.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<databaseChangeLog
    xmlns="http://www.liquibase.org/xml/ns/dbchangelog"
    xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
    xsi:schemaLocation="http://www.liquibase.org/xml/ns/dbchangelog http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog-latest.xsd">

    <!-- Prodotto.nome: maxlength 10 -> 30 (entities.jdl) -->
    <changeSet id="20261220090000-1" author="baseWebApp">
        <modifyDataType tableName="prodotto" columnName="nome" newDataType="varchar(30)"/>
    </changeSet>
</databaseChangeLog>
```

Gli esempi successivi mostrano solo i `changeSet`: intestazione e `databaseChangeLog` sono gli stessi.

**Accorciare** (`codice` da `maxlength(20)` a `maxlength(5)`). In PostgreSQL `modifyDataType` diventa
`ALTER COLUMN … TYPE VARCHAR(5) USING (codice::VARCHAR(5))`, e il cast **tronca in silenzio** i valori
più lunghi. Si sceglie esplicitamente:

- *fermarsi*: una precondizione `HALT` blocca l'avvio finché i dati non sono corretti a mano.
  Attenzione: blocca anche un DB `dev` nuovo se i dati finti del CSV originale sono più lunghi;
- *decidere nel changelog*: un `update` prima del cambio di tipo (qui un troncamento voluto e scritto).

```xml
    <!-- Prodotto.codice: maxlength 20 -> 5 (entities.jdl) -->
    <changeSet id="20261220090100-1" author="baseWebApp">
        <comment>Decisione: i codici oltre 5 caratteri si troncano</comment>
        <update tableName="prodotto">
            <column name="codice" valueComputed="left(codice, 5)"/>
            <where>length(codice) &gt; 5</where>
        </update>
    </changeSet>
    <changeSet id="20261220090100-2" author="baseWebApp">
        <preConditions onFail="HALT" onFailMessage="prodotto.codice: valori oltre 5 caratteri, correggerli prima di accorciare la colonna">
            <sqlCheck expectedResult="0">select count(*) from prodotto where length(codice) &gt; 5</sqlCheck>
        </preConditions>
        <modifyDataType tableName="prodotto" columnName="codice" newDataType="varchar(5)"/>
    </changeSet>
```

Per *fermarsi* si tiene solo il secondo changeset.

**Cambiare tipo** (`prezzo` da `Integer` a `Long`):

```xml
    <!-- Prodotto.prezzo: Integer -> Long (entities.jdl) -->
    <changeSet id="20261220090200-1" author="baseWebApp">
        <modifyDataType tableName="prodotto" columnName="prezzo" newDataType="bigint"/>
    </changeSet>
```

Se PostgreSQL non sa convertire i valori (es. `String` → `Integer` con testi non numerici) l'avvio si
ferma: serve un changeset `sql` con la conversione voluta (`ALTER TABLE … TYPE … USING …`).

**Rinominare** (`descrizione` → `note`). JHipster scrive in `20261220090300_updated_entity_Prodotto.xml`
un `addColumn note` e un `dropColumn descrizione`: avviato così, i valori di `descrizione` sono persi.
Prima del merge si sostituiscono i due changeset, nello stesso file, con:

```xml
    <!-- Prodotto.descrizione rinominato in note (entities.jdl): renameColumn, non drop + add -->
    <changeSet id="20261220090300-1-rename-columns" author="baseWebApp">
        <renameColumn tableName="prodotto" oldColumnName="descrizione" newColumnName="note" columnDataType="varchar(255)"/>
    </changeSet>
```

Il changeset è **sostituito**: il contenuto è nostro, quindi segue §3.3 anche se sta nel file di
JHipster (`author` è il `baseName`, `id` è `<timestamp del file>-<n>-<cosa>`). Il `…_migrate_…`
generato (dati finti nel contesto `faker`) resta com'è.

**Aggiungere un campo obbligatorio** (`categoria String required maxlength(40)`). Su una tabella con
righe l'`addNotNullConstraint` generato fallisce (`column "categoria" … contains null values`) e il
DB resta a metà: la colonna è aggiunta, il vincolo no. Prima del merge si aggiunge `defaultNullValue`,
il valore che ricevono le righe esistenti, nel changeset di `20261220090400_updated_entity_constraints_Prodotto.xml`:

```xml
    <changeSet id="20261220090400-fields-constraints" author="jhipster">
        <addNotNullConstraint tableName="prodotto"
            columnName="categoria"
            columnDataType="varchar(40)"
            defaultNullValue="da definire"/>
    </changeSet>
```

Il changeset è **corretto**, non sostituito: resta di JHipster e tiene `id` e `author="jhipster"`
originali; cambia solo l'attributo aggiunto, prima del merge.

### 3.3 Changelog scritti a mano: nome, autore, posizione

- **Nome:** `<timestamp>_updated_entity_<Entità>_<cosa>.xml` in `config/liquibase/changelog/`, con il
  timestamp UTC di `date -u +%Y%m%d%H%M%S` e `<cosa>` il campo o la modifica (`nome`, `codice`,
  `prezzo`). Somiglia ai nomi di JHipster ma si distingue.
- **Autore e id:** `author` è il `baseName` dell'app (`baseWebApp`), mai `jhipster`; `id` è
  `<timestamp>-<n>`, con un suffisso descrittivo facoltativo (`-rename-columns`). Valgono anche per
  un changeset che ne sostituisce uno generato (rinomina, §3.2); uno generato e solo corretto tiene i
  suoi (`NOT NULL`, §3.2).
- **Posizione:** in `master.xml`, subito **prima** di
  `<!-- jhipster-needle-liquibase-add-incremental-changelog … -->`, dove JHipster mette i suoi
  changelog incrementali. Liquibase applica i changelog nell'ordine delle `include`, non dei
  timestamp. Le righe esistenti di `master.xml` non si toccano; JHipster aggiunge quelle delle
  entità nuove più in alto, alla needle `add-changelog`, e va bene così.

```xml
    <include file="config/liquibase/changelog/20261220090000_updated_entity_Prodotto_nome.xml" relativeToChangelogFile="false"/>
    <!-- jhipster-needle-liquibase-add-incremental-changelog - JHipster will add incremental liquibase changelogs here -->
```

### 3.4 Verificare un cambio di schema

- `./mvnw verify`: `SchemaEntitaCoerenzaIT` fallisce se una colonna manca, se una `varchar` ha una
  lunghezza diversa dalla `length` dell'entità (`prodotto.nome: varchar(10) nel DB, length = 30
  nell'entità`) o se manca un `NOT NULL`; con `hbm2ddl.auto: validate` nei profili di test gli IT
  falliscono su un tipo diverso (`Schema validation: wrong column type …`). Gli IT generati delle
  entità da soli **non** se ne accorgono: i loro valori di prova sono corti.
- `node tools/liquibase/controlla-append-only.mjs --base origin/main`: nessun file già in `main`
  modificato.
- Per i casi che toccano dati (accorciare, tipo, rinomina, obbligatorio) un avvio su un DB con dati:
  una copia di quello di produzione, o almeno il DB `dev` con i dati finti.
- **In `dev` Liquibase è asincrono:** se un changelog fallisce l'app risulta avviata lo stesso, e il
  log scrive solo `Liquibase could not start correctly, your database is NOT ready`. Dopo un cambio
  di schema si cerca quella riga; in `prod`, negli IT e in CI Liquibase è sincrono e l'avvio si ferma.

---

## 4. Esporre l'entità sotto `/api/v1` (contratto di dominio)

I controller generati nascono su `/api/<entità>` (non versionati). Per includerli nel contratto di
dominio `/api/v1` (vedi [`convenzioni-api.md`](convenzioni-api.md) §1) **senza editare il generato**,
scrivi una facciata a mano in `com.basewebapp.web.rest.api` annotata `@ApiV1` che riusa il service
generato:

```java
package com.basewebapp.web.rest.api;

@ApiV1
@RequestMapping("/invoices")
public class InvoiceApi {

    private final InvoiceService invoiceService;   // generato da JHipster

    public InvoiceApi(InvoiceService invoiceService) { this.invoiceService = invoiceService; }

    @GetMapping
    public List<InvoiceDTO> list() { return invoiceService.findAll(); }   // → GET /api/v1/invoices
}
```

In alternativa, per CRUD interni/admin si può lasciare l'endpoint generato su `/api/<entità>`
ed esporre via `/api/v1` solo l'API pubblica curata.

**Accesso (B7).** L'endpoint generato `/api/<entità>` è **riservato a `ROLE_ADMIN`** per tutti i
metodi, e così la sua pagina Angular e la voce nel menu *Entities*. Le chiavi sono due:

1. la regola di `SecurityConfiguration` su `/api/**` (`ROLE_ADMIN`), che vale per ogni entità;
2. il `@PreAuthorize("hasAnyAuthority('ROLE_ADMIN')")` che JHipster genera sui metodi del controller
   grazie a `@EntityAuthority(ROLE_ADMIN)` (§2).

Aprire le letture (es. a `ROLE_USER`) richiede quindi **entrambe** le aperture, senza modificare il
generato né `SecurityConfiguration`:

```jdl
@EntityAuthority(ROLE_ADMIN)
@EntityReadAuthority(ROLE_USER)
entity Customer { ... }
```

```java
@Bean
@Order(10)
ApiAuthorizationCustomizer customerReads() {
    return authz -> authz.requestMatchers(HttpMethod.GET, "/api/customers/**").hasAuthority(AuthoritiesConstants.USER);
}
```

`@EntityReadAuthority` apre i `@PreAuthorize` dei metodi di lettura (le scritture restano admin), il
customizer apre la regola URL ([`convenzioni-api.md`](convenzioni-api.md) §7); con una sola delle due
`ROLE_USER` riceve ancora `403`. L'apertura va dichiarata anche fra le eccezioni del test della matrice
(§5). Una pagina generata da mostrare ai non admin va esposta con una rotta propria, fuori dal ramo
delle entità di `app.routes.ts` (che resta admin-only).

---

## 5. Verifica (Definition of Done)

Come da [`sviluppo-autonomo.md`](sviluppo-autonomo.md) §4:

```bash
./mvnw checkstyle:check@regole-java # regole Java, dopo completa-generato.mjs (§3)
./mvnw -DskipTests compile          # backend compila
./npmw run build                    # frontend builda (se toccato)
./mvnw test                         # test backend (richiedono DB/Testcontainers)
```

- Verifica che i nuovi changelog Liquibase siano **append** e applichino puliti su un DB vuoto:
  `node tools/liquibase/controlla-append-only.mjs --base origin/main` esce con 0 (lo esegue anche il
  job *Backend* della CI, su ogni PR e push verso `main`). Una deroga, solo se inevitabile, va in
  `tools/liquibase/eccezioni-append-only.json` e si vede nella PR:
  `{ "file": "<percorso>", "blob": "<hash>", "motivo": "<perché>" }`, con `blob` uguale a
  `git rev-parse HEAD:<percorso>` dopo la modifica (`"cancellato"` per un file cancellato o
  rinominato). Vale solo per quella versione del file: una modifica successiva torna a essere una
  violazione. Una voce che non deroga più niente (di norma, dopo il merge) dà solo un avviso in CI:
  è innocua, perché legata al blob, e si toglie quando capita.
- `SchemaEntitaCoerenzaIT` è verde: lo schema prodotto dai changelog corrisponde alle entità
  (colonne, lunghezze delle `varchar`, `NOT NULL`); i tipi li verifica `hbm2ddl.auto: validate` negli
  IT. Gli scostamenti accettati stanno nell'elenco del test, con il motivo (§3.4).
- Per un cambio di un'entità esistente, seguiti i casi di §3.2 (changelog scritto o corretto a mano).
- `SecurityRulesTest` è verde: corpi validati, `@PreAuthorize` su tutti gli endpoint di un controller o su
  nessuno, niente SQL grezzo, niente cookie (B12, [`sicurezza.md`](sicurezza.md) §3).
- I CRUD generati ordinano per qualunque proprietà, anche di entità collegate: se le letture si aprono a
  non admin (§4) serve un elenco ammesso delle proprietà di ordinamento ([`sicurezza.md`](sicurezza.md) §3.1).
- Verifica le nuove rotte (`/api/<entità>` o la facciata `/api/v1/...`).
- Ogni entità del JDL ha `@EntityAuthority(ROLE_ADMIN)` (§2): `JdlEntityAuthorityTest` è verde e
  `<Entità>ResourceIT` gira come admin.
- Il test della matrice degli accessi (`ApiAuthorizationMatrixIT` o la sottoclasse del consumer di
  `AbstractApiAuthorizationMatrixIT`) verifica il nuovo `/api/<entità>` come admin-only senza scrivere
  test, **a condizione** che nessuno lo apra: ogni apertura (customizer più `@EntityReadAuthority`,
  §4) va dichiarata in `exceptions()` della sottoclasse, altrimenti il test fallisce
  ([`convenzioni-api.md`](convenzioni-api.md) §7).
- Aggiorna la documentazione se l'entità introduce convenzioni nuove.

> Limite noto su questa macchina: i test JHipster usano **Testcontainers** (Docker) e potrebbero non
> girare in locale; dichiararlo onestamente nella PR (vedi log Fase 0/0b).
