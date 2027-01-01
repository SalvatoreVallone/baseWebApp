# create-app — creare e aggiornare un consumer della base

> Deliverable dello step **B5 — Archetype/create-app** (`specs/B5-create-app/`). Due comandi Node,
> senza dipendenze npm proprie, che girano da un checkout della base dopo `npm ci` (per la
> formattazione usano il Prettier della base, §1):
>
> - `create-app.mjs` crea in una cartella nuova una webapp **consumer** con nome, package e immagine
>   propri, che compila e passa le verifiche della base senza ritocchi;
> - `update-from-base.mjs` porta nel consumer le modifiche della base fra due versioni, con un merge a
>   3 vie (come l'aggiornamento di JHipster in B6).
>
> Gli script restano in `tools/create-app/` della base e non vengono copiati nel consumer. Regole di
> rinomina, esclusioni e token protetti: [`tools/create-app/regole.json`](../tools/create-app/regole.json).

---

## 1. Prerequisiti

- Un checkout della base con la storia dei commit che servono (`git fetch` prima di aggiornare).
- Node 24 (`engines` di `package.json`), `git` e `tar` nel PATH. Gli script non hanno dipendenze npm
  proprie: importano solo moduli di Node.
- **`npm ci` eseguito nella base, prima di create-app e di update-from-base** (D2 rivista della spec):
  create-app riformatta con il **Prettier della base** i file che la rinomina ha cambiato (un nome più
  lungo può portare una riga oltre i 140 caratteri di `printWidth`, e il consumer non passerebbe
  `npm run prettier:check` né `npm run lint`). Senza `node_modules/prettier` lo script esce con codice
  2 prima di creare la cartella; se la versione installata differisce da quella del `package-lock.json`
  del ref stampa un avviso (rieseguire `npm ci`). Si formattano solo i file coperti da
  `prettier:check` (radice, `src/**`, `build-plugins/**`); `node_modules` della base viene collegato
  alla cartella del consumer solo per la durata del comando. Un'altra cartella si indica con
  `--node-modules <cartella>`.
- Per verificare il consumer creato: Java 21, Docker (IT con Testcontainers, compose), come per la
  base (skill `verifica`).

## 2. Creare un consumer

```bash
node tools/create-app/create-app.mjs --base-name shopOnlineApp --package it.example.shop \
  --repo acme/shop-online [--ref <ref della base>] ../shop-online
```

| Parametro     | Regola                                                                                                                     |
| ------------- | -------------------------------------------------------------------------------------------------------------------------- |
| `--base-name` | camelCase, solo lettere e cifre, con il suffisso `App` (es. `ristoWebApp`, `shopOnlineApp`); diverso da `baseWebApp`        |
| `--package`   | package Java con segmenti minuscoli (es. `it.example.shop`), diverso da `com.basewebapp` e non sotto di esso                 |
| `--repo`      | `owner/nome` del repository GitHub del consumer: entra nei documenti (URL di compare delle PR) e nel manifest              |
| `--ref`       | commit, branch o tag della base da cui partire; default `HEAD`. Entrano solo i **file committati** di quel ref             |
| `<cartella>`  | nuova o vuota                                                                                                              |

Il suffisso `App` è obbligatorio (D4 della spec): così ogni forma del nome che JHipster usa
(`frontendAppName`, `mainClass`, `capitalizedBaseName`, …) corrisponde a una sola stringa e la
rinomina non ha ambiguità. Il titolo visibile si cambia dopo, in `global.json`.

Lo script valida i parametri e la presenza di Prettier prima di scrivere (un errore nomina il
parametro ed esce con codice 2, senza creare file; `--base-name` e i segmenti di `--package` non
possono contenere il nome della base, un ref non può iniziare con `-`), poi:

1. legge i file tracciati del ref dagli oggetti git;
2. toglie le parti della sola base (§3), rinomina contenuti e percorsi, sposta il codice Java nella
   cartella del package nuovo, conserva i permessi di esecuzione e copia i file binari senza toccarli;
   poi riformatta con Prettier i file cambiati (§1);
3. genera un segreto JWT nuovo (64 byte casuali in base64) al posto di quello della base, in
   `.yo-rc.json` e in tutti i file di sviluppo e test che lo ripetono;
4. scrive il manifest `.basewebapp.json` (repository e commit della base, versione delle regole,
   `baseName`, `packageName`, `repo`; nessun segreto);
5. esegue il controllo dei residui (§3.3) ed esce con codice 1 se ne trova (la cartella resta, per
   leggere i file segnalati; per ogni altro errore dopo la scrittura la cartella torna com'era);
6. esegue `git init -b main` **senza commit** e stampa i passi successivi (§4).

Stessi parametri, stesso ref e stesso segreto producono gli stessi file, byte per byte:
`--da-consumer <consumer>` rilegge parametri e segreto di un consumer esistente (è quello che usa
`update-from-base`).

## 3. Cosa si rinomina e cosa si esclude

### 3.1 Rinomina

| Area                                                                                    | Rinomina                                                                                                                 |
| --------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------ |
| Codice, configurazione, workflow, i18n, `docs/` del framework (`convenzioni-api`, `sicurezza`, `guida-entita-jdl`, `deploy`, `sviluppo-autonomo`) | Completa: `baseWebApp`, `BaseWebApp`, `base-web-app`, `Base Web App`, `basewebapp`, `BASEWEBAPP`, `com.basewebapp` e `com/basewebapp` |
| `.claude/**`, `docs/piattaforma-base.md`                                                 | Solo package e percorso Java: la parola *baseWebApp* lì indica il framework                                              |
| Token protetti, ovunque                                                                 | Mai: coordinate dello starter `io.github.salvatorevallone.basewebapp`, suo package `com.basewebapp.platform.ai`, URL del repository della base, nome del manifest |

Esempi sul consumer `shopOnlineApp`: classe `ShopOnlineApp`, `artifactId` `shop-online-app`,
immagine `ghcr.io/<owner>/shoponlineapp`, database `shopOnlineApp`, chiavi i18n delle entità
`shopOnlineApp.*`.

### 3.2 Esclusioni e riscritture

Non arrivano nel consumer: `starters/`, `tools/create-app/`, `specs/` (tranne `specs/README.md`),
i workflow `starter-ci.yml`, `starter-release.yml` e `create-app.yml`, questo documento (i comandi
girano dal checkout della base: il README del consumer lo cita con il link alla base), `LICENSE`, e i blocchi fra i
marcatori `create-app:inizio-solo-base` e `create-app:fine-solo-base` (il blocco dello starter in
`dependabot.yml`, il job leggero di create-app in `ci.yml`). In `security.yml` i passi dello starter
hanno la condizione `hashFiles` sul suo pom e nel consumer si saltano da soli.

Riscritti per il consumer:

- `README.md`: intestazione del consumer (con l'attribuzione alla base, licenza Apache-2.0) seguita
  dalle sezioni generate da JHipster;
- `docs/sviluppo-autonomo.md`: §2 (tabella, §2.1, §2.2) e §6 vuoti con gli stessi titoli; il resto del
  processo resta, rinominato;
- `.claude/skills/leggi-docs/indice.md`: sezione *Consumer* pronta da compilare;
- `entities.jdl`: solo commenti, con il rimando a `guida-entita-jdl.md` §2 e all'obbligo di
  `@EntityAuthority(ROLE_ADMIN)`.

La base dichiara già la dipendenza dallo starter AI/ML (`0.1.1` da Maven Central, mock spento in
`prod`): il consumer la riceve con il pom.

### 3.3 Controllo dei residui

```bash
node tools/create-app/create-app.mjs --verifica-residui <cartella>
```

Elenca, con file e riga, ogni occorrenza di `basewebapp`, `base-web-app`, `base web app` (senza
distinzione di maiuscole) fuori dai token protetti, e nelle aree a rinomina parziale ogni
`com.basewebapp` non protetto; esce con codice 1 se ce n'è almeno una. Ignora `.git`,
`node_modules`, `target`. Il job *Create-app (consumer di prova)* di `ci.yml` lo esegue a ogni PR
della base: un identificatore nuovo con il nome della base fa fallire la PR che lo introduce, e si
corregge aggiungendo la regola in `regole.json`.

## 4. Dopo la creazione (azioni dell'utente)

Lo script non fa commit e non tocca GitHub: autore, firma e impostazioni del repository sono
dell'utente (`sviluppo-autonomo.md` §3.2).

- [ ] Primo commit, con il proprio nome e la propria firma:
      `git add -A && git commit -m "Creazione di <baseName> da baseWebApp <commit>"`.
- [ ] Repository GitHub vuoto `<owner>/<repo>`, poi `git remote add origin … && git push -u origin main`.
- [ ] Ruleset di `main`: PR obbligatoria, *Squash and merge*, check richiesti
      `Backend (unit + integration)` e `Frontend (prettier, lint, test, build)`.
- [ ] Pacchetto GHCR: dopo la prima pubblicazione è **pubblico** (`deploy.md` §1); renderlo privato,
      se serve, dalle impostazioni del pacchetto.
- [ ] Environment e segreti di deploy (`deploy.md`), mai nel repository. Al primo avvio in produzione serve anche
      `INITIAL_ADMIN_PASSWORD`, in ogni ambiente con un proprio database (`deploy.md` §1.5).
- [ ] Accesso con Google, facoltativo e spento finché mancano le credenziali: ogni app ha il proprio progetto Google e sceglie
      `EXTERNAL_LOGIN_SIGN_UP` (`false` per un'app riservata) prima di accenderlo (`deploy.md` §1.9).
- [ ] Verifica locale: `npm ci`, poi `./mvnw -ntp -Dskip.installnodenpm -Dskip.npm verify` (con Docker).
- [ ] Licenza del consumer: `LICENSE` non è copiata; il README riporta l'attribuzione alla base.
- [ ] `.claude/`: compilare la sezione *Consumer* di `skills/leggi-docs/indice.md` e, se servono, le
      *Convenzioni aggiunte* di `skills/stile-codice/SKILL.md`; roadmap del consumer in
      `docs/sviluppo-autonomo.md` §2.
- [ ] Prime entità in `entities.jdl`, ognuna con `@EntityAuthority(ROLE_ADMIN)` (`guida-entita-jdl.md` §2–§3).
- [ ] Dati sensibili: `sicurezza.md` §7 prima di trattare dati reali.

## 5. Aggiornare un consumer dalla base

```bash
# dal checkout della base, aggiornato con git fetch
node tools/create-app/update-from-base.mjs --consumer ../shop-online --to origin/main
```

Il working tree del consumer deve essere pulito (altrimenti esce con codice 2 senza toccare nulla).
Lo script genera, ciascuno con il `create-app` del proprio ref, il consumer "vuoto" del commit nel
manifest e quello del ref nuovo, con i parametri e il segreto del consumer; li committa in un
repository temporaneo e applica il secondo al consumer con `git cherry-pick --no-commit`: base del
merge = generato vecchio, nostro = consumer, loro = generato nuovo. Poi aggiorna il commit della base
nel manifest e cancella i file temporanei.

- Uscita `0`: delta applicato senza conflitti; uscita `1`: elenco dei file in conflitto, con i
  marcatori `<<<<<<<` nel working tree; uscita `2`: errore.
- Il `base.commit` del manifest deve essere uno sha completo (40 caratteri esadecimali) e `--to` deve
  discendere da quel commit: un ref sbagliato o un ritorno a una versione precedente si rifiuta con
  codice 2, salvo `--forza`.
- **Nessun commit**: le modifiche restano nell'indice e nel working tree. Si verifica, si risolvono
  i conflitti (`git add <file>`), si committa e si apre la PR di aggiornamento con il flusso normale.
- Le modifiche della base a `starters/`, `specs/`, alla sua roadmap (§2 e §6 di
  `sviluppo-autonomo.md`) e al suo README non arrivano mai: sono escluse o riscritte su entrambi i
  lati del delta.
- Un cambiamento delle regole di rinomina arriva nel consumer come parte del delta, perché ogni lato
  si genera con lo script del proprio ref.
- Un aggiornamento di JHipster nella base porta i file generici, non rigenera le entità del
  consumer: dopo il merge il consumer le rigenera con `jhipster jdl entities.jdl` (`guida-entita-jdl.md` §3).
- **Primo aggiornamento con `incrementalChangelog` (B8), consumer con entità già generate.** Dopo il
  merge si rigenera una volta, senza cambiare il JDL:
  `jhipster jdl entities.jdl --force --skip-install --no-insight`. Cambiano solo i
  `.jhipster/<Entità>.json`, dove compare `"incrementalChangelog": false` (JHipster conserva così la
  forma dei changelog esistenti): si committano quelli e basta. Changelog e CSV in
  `config/liquibase/` restano identici; se uno risulta modificato non va committato (`git restore`),
  e in ogni caso il controllo append-only della CI lo fermerebbe. Mai `--recreate-initial-changelog`
  (`guida-entita-jdl.md` §3.1).
- **Primo aggiornamento con permessi e ruoli (B9b).** Senza un `PermissionContributor` non cambia nulla per gli utenti: la voce
  *Authority* del menu diventa *Ruoli*. Un'authority creata a mano resta valida e si conserva nella gestione utenti. I form propri
  che scrivono su `/api/authorities` ricevono `405`. `application.liquibase.async-start: true`, se impostato, va tolto
  (`sicurezza.md` §4.3). Per usare i permessi: `guida-permessi-ruoli.md`.
- **Primo aggiornamento con la gestione utenti delegata (B9c).** Nessun utente cambia finché un amministratore non assegna «Gestire gli
  utenti» a un ruolo. Se l'app dichiara già `users.manage` non parte più (`Duplicate permission code`): si toglie la sua dichiarazione.
  Un proprio elenco `account-rate-limit.paths` va completato con `/api/v1/managed-users`; una propria API o pagina `managed-users` va
  rinominata (`sicurezza.md` §4.4).
- **Primo aggiornamento con le regole del codice (B12), consumer con entità già generate.** Dopo il
  merge si esegue `node tools/regole-java/completa-generato.mjs | xargs -r npx prettier --write`, poi
  `./mvnw checkstyle:check@regole-java`: nel codice proprio i nomi qualificati rimasti si sostituiscono con
  import e i Javadoc mancanti si scrivono, nella stessa PR. Se `SecurityRulesTest` fallisce si corregge il
  codice, non la regola. Da qui in poi lo script si esegue dopo ogni `jhipster jdl` (`guida-entita-jdl.md`
  §3).
- **Pagine generate (B11).** Dopo ogni `jhipster jdl` si formattano anche quelle:
  `npx prettier --write 'src/main/webapp/app/entities/**/*.html'` (`guida-entita-jdl.md` §3).
- **Primo aggiornamento con le correzioni di B11.** Codice del consumer che usa le cache `usersByLogin` e
  `usersByEmail`, le loro costanti in `UserRepository` o `findOneWithAuthoritiesByEmailIgnoreCase` non compila più: si
  legge dal database. Un ruolo già salvato con spazi, barre o lettere accentate resta valido, ma non se ne creano altri. Se
  `login-rate-limit.paths` contiene registrazione o reset, quelle voci si tolgono: hanno un limite proprio
  (`sicurezza.md` §4.1). I test che chiamano molte volte quei percorsi usano `account-rate-limit.enabled: false`, già nel
  `application.yml` dei test. Con il primo aggiornamento il controllo append-only copre tutta `config/liquibase/`.
- **Primo aggiornamento con il controllo degli account predefiniti (B10).** Se l'app è già in produzione e `admin` ha
  ancora la password predefinita, `INITIAL_ADMIN_PASSWORD` va impostata **prima** di installare la nuova versione, che
  altrimenti non parte, e sul server va prima aggiornata la cartella `src/main/docker/prod/`: il `compose.yml` di prima non
  passa la variabile all'app (`deploy.md` §1.5). Anche `src/main/docker/app.yml` la richiede. Sviluppo e test restano con
  `admin`/`admin`. Il controllo usa codice di B9a: un consumer più vecchio riceve tutto nello stesso aggiornamento.
  Un consumer che ha tolto o cambiato `admin` o `user` nei CSV di `config/liquibase/data/` deve adattare
  `DefaultAccountsGuardIT`, che usa gli utenti 1 e 2 con le password predefinite.
- **`/api/v1/admin/**` riservato agli admin (B12).** Una facciata del consumer sotto quel percorso che
  serviva a utenti non admin riceve `403` finché un `ApiAuthorizationCustomizer` non apre la sua area
  (`convenzioni-api.md` §7).
- **Primo aggiornamento con l'accesso con Google (B13).** Senza credenziali non cambia nulla per gli utenti: arrivano due tabelle
  vuote e i nuovi endpoint, che rispondono come spenti. Da controllare nella stessa PR:
  - **una sola radice `application:` in `application.yml`.** La base ora ne ha una in fondo al file. Se il consumer ha già la sua, il merge
    può dare un conflitto oppure lasciarle **tutte e due senza segnalarlo**: l'app allora non parte (`found duplicate key application`), e i
    test **non se ne accorgono**, perché usano il proprio `application.yml`. Il controllo
    `grep -c '^application:' src/main/resources/config/application.yml` deve dare `1`. Si uniscono spostando `external-login:` sotto il proprio `security:`;
  - un proprio elenco `account-rate-limit.paths` va completato con `/api/v1/external-identities/*/link` e
    `/api/v1/external-identities/*/unlink` (`sicurezza.md` §4.1);
  - `AuthenticateController.createToken` non c'è più: chi lo chiamava usa `TokenIssuer`;
  - un test o una regola del consumer che vieta i cookie deve escludere `ExternalLoginCookie` (`sicurezza.md` §3.3);
  - sul server, prima di impostare le credenziali, si aggiorna `src/main/docker/prod/` (`deploy.md` §1.9).

### 5.1 Conflitti ricorrenti

| File | Come si risolve |
| ---- | --------------- |
| `package-lock.json` | Si tiene la versione della base (`git checkout --theirs package-lock.json`) e si rigenera con `npm install` |
| `.yo-rc.json` | Si tengono `entities` e `lastLiquibaseTimestamp` del consumer (cambiano a ogni entità e changelog incrementale) e il resto della base, compreso `"incrementalChangelog": true` (B8) |
| `src/main/resources/config/liquibase/master.xml` | Changelog della base e del consumer, in coda: mai riscrivere quelli già applicati (append-only) |
| `src/main/java/<package>/config/CacheConfiguration.java` | A ogni consumer con entità (B12 ha cambiato la struttura del file). Si tiene la versione della base (`git checkout --theirs <file>`), si riportano prima di `// jhipster-needle-ehcache-add-entry` le righe `createCache(cm, …)` delle proprie entità e collezioni, poi si esegue `completa-generato.mjs` (`guida-entita-jdl.md` §3), che sistema gli import |
| `src/main/webapp/app/entities/entity.routes.ts` | Al primo aggiornamento con B9b, in un consumer con entità. Si tengono le rotte delle proprie entità e il commento `jhipster-needle-add-entity-route`; si toglie solo il blocco `path: 'authority'`, che la pagina *Ruoli* sostituisce. Se il blocco resta, `app.routes.spec.ts` fallisce |
| `src/main/resources/config/application.yml` | Con B13, se il consumer ha una propria radice `application:`: in fondo al file o al posto del blocco commentato dà conflitto, in un altro punto **si duplica senza conflitto** (§5). Resta una radice sola, con il contenuto di entrambe |
| `login.html`, `settings.html` | Se il consumer ha cambiato le righe accanto. Con B13 la base aggiunge una sola riga a ciascuna: `<jhi-external-login-buttons … />` dopo il form di accesso, `<jhi-external-identities />` dopo quello delle impostazioni |
| File di framework modificati dal consumer | Meglio non modificarli: il consumer estende con i punti previsti (`ApiAuthorizationCustomizer`, `@ApiV1`, documenti propri). Se capita, si riporta la propria modifica sopra quella della base |

## 6. Agganciare un consumer copiato a mano

Per un consumer nato copiando la base a mano (come ristoWebApp), che non ha il manifest:

1. Individuare il commit della base da cui è stato copiato (`git log` della base alla data della copia).
2. Scrivere nel consumer `.basewebapp.json` con quel commit e i parametri del consumer, e committarlo:

   ```json
   {
     "base": { "repository": "https://github.com/SalvatoreVallone/baseWebApp", "commit": "<sha completo>" },
     "versioneRegole": 1,
     "baseName": "ristoWebApp",
     "packageName": "<package del consumer>",
     "repo": "<owner>/ristoWebApp"
   }
   ```

3. Il commit vecchio non ha ancora `create-app`: si usa lo script del ref nuovo anche per generare il
   lato vecchio.

   ```bash
   node tools/create-app/update-from-base.mjs --consumer ../ristoWebApp --to origin/main --genera-vecchio-con origin/main
   ```

Il primo delta è più grande del normale: contiene anche le differenze fra la rinomina fatta a mano e
quella dello script, e il README e la §2/§6 di `sviluppo-autonomo.md` riscritti. Gli aggiornamenti
successivi partono dal manifest aggiornato e non serve più `--genera-vecchio-con`.

**Se il lato vecchio non si genera** (update-from-base esce con codice 2 e *generazione del lato …
fallita*: per esempio lo script del ref nuovo si aspetta un file che il commit vecchio non ha ancora):

- scegliere come `--genera-vecchio-con` il commit **più vecchio** della base per cui la generazione
  funziona (il primo che contiene `tools/create-app/`, poi via via più recenti), lasciando nel
  manifest il commit da cui il consumer è stato copiato; oppure
- aggiornare prima il consumer **a mano** fino a un commit della base per cui la generazione funziona
  (riportando le modifiche della base fino a quel punto), scrivere quel commit nel manifest e da lì
  usare update-from-base come sopra.

## 7. Verifica nella base

| Dove | Cosa | Quando |
| ---- | ---- | ------ |
| `node --test tools/create-app/*.test.mjs` | Validazione, residui, segreti, determinismo, aggiornamento pulito e con conflitto, esclusioni, aggancio; nel consumer `incrementalChangelog`, lo script append-only e il suo passo in `ci.yml` (B8) | In locale e nel job leggero |
| Job *Create-app (consumer di prova)* di `ci.yml` | Test degli script, creazione di `shopOnlineApp` con il controllo dei residui, compilazione e test unitari, i18n `--rigoroso`, lint del consumer | A ogni PR della base |
| Workflow `create-app.yml` | `tools/create-app/verifica-consumer.sh`: verify completo con IT, frontend, immagine Jib con compose e smoke test, prima entità con `@EntityAuthority(ROLE_ADMIN)` completata da `completa-generato.mjs` (B12) | A mano, ogni lunedì, sulle PR che toccano `tools/create-app/**` |

In locale, con Docker: `bash tools/create-app/verifica-consumer.sh <cartella>` (fasi scelte con
`FASI="ac8 permessi ac9 ac11 ac10"`).
