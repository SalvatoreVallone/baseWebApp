# ai-ml-integration-starter

Spring Boot starter della piattaforma base per l'integrazione **AI/ML**: un contratto di provider di
inferenza **pluggable**, un adapter REST verso servizi di inferenza e un provider mock.

È l'unico pezzo realmente custom della base (tutto il resto lo dà JHipster — vedi
[`docs/piattaforma-base.md`](../../docs/piattaforma-base.md) §2–3): le applicazioni consumatrici
parlano di `InferenceRequest`/`InferenceResponse` e restano indipendenti dal modello e dal suo
deployment.

> **Progetto Maven indipendente.** Non è un modulo del `pom.xml` dell'applicazione JHipster, che
> resta così rigenerabile senza conflitti. Si builda da questa cartella.

|               |                                                                                                                         |
| ------------- | ----------------------------------------------------------------------------------------------------------------------- |
| Coordinate    | `io.github.salvatorevallone.basewebapp:ai-ml-integration-starter:0.1.0`, su **Maven Central**                           |
| Package Java  | `com.basewebapp.platform.ai` (indipendente dal groupId)                                                                 |
| Java          | 21                                                                                                                      |
| Spring Boot   | 4.2.1 dalla `0.1.1`; la 0.1.0 è compilata con la 4.1.3                                                                  |
| Licenza       | [Apache-2.0](../../LICENSE)                                                                                             |
| Versionamento | SemVer, ancora `0.x` (vedi [Versioni](#versioni-semver-0x)). Novità di ogni versione nel [`CHANGELOG.md`](CHANGELOG.md) |

## Uso

```xml
<dependency>
    <groupId>io.github.salvatorevallone.basewebapp</groupId>
    <artifactId>ai-ml-integration-starter</artifactId>
    <version>0.1.0</version>
</dependency>
```

Lo starter è su Maven Central, il repository predefinito di Maven: **non** servono `<repository>`,
`settings.xml`, token o credenziali, né in locale né nella CI del consumer. Basta la dipendenza:
l'auto-configuration espone un `InferenceProviderRegistry` già popolato.

```java
@Service
public class ScreeningService {

  private final InferenceProviderRegistry providers;

  public ScreeningService(InferenceProviderRegistry providers) {
    this.providers = providers;
  }

  public String classify(String imageBase64) {
    InferenceResponse response = providers.infer(InferenceRequest.of("image-classification", Map.of("image", imageBase64)));
    return response.best().map(Prediction::label).orElse("inconcludente");
  }
}
```

`registry.infer(...)` sceglie il primo provider che dichiara di supportare il task (il provider di
default per primo); `registry.require("nome")` ne seleziona uno esplicitamente.

## Configurazione

```yaml
platform:
  ai:
    enabled: true # false = nessun bean dello starter
    default-provider: ml # preferito nella ricerca per task
    mock:
      enabled: false # ATTIVO per default: disattivarlo in produzione
      name: mock
      tasks: [] # vuoto = qualunque task
      predictions: # vuoto = una predizione segnaposto
        cat: 0.9
        dog: 0.1
    rest:
      ml: # il nome della chiave è il nome del provider
        base-url: http://inference-service:8000
        path: /infer
        tasks: [image-classification]
        connect-timeout: 2s
        read-timeout: 30s
        api-key-header: X-API-Key
        api-key: ${ML_API_KEY:} # mai committare la chiave
```

**Tempi di attesa.** Dalla `0.1.1` `connect-timeout` e `read-timeout` valgono davvero (la `0.1.0` li ignorava): scaduto
il tempo la chiamata fallisce con `InferenceException`. `read-timeout` va tarato sul modello: un'inferenza che dura più
dei 30 secondi predefiniti fallisce finché non lo si alza. Per applicarli, gli adapter usano un proprio client HTTP: una
request factory impostata sul `RestClient.Builder` dell'applicazione non vale per loro, mentre intercettori e header sì.

Si possono configurare più provider REST contemporaneamente (uno per chiave sotto
`platform.ai.rest`) e combinarli con provider propri dell'applicazione.

> Il provider **mock** è attivo per default perché la base non ha un servizio di inferenza: senza di
> esso lo starter non sarebbe utilizzabile appena aggiunto. In produzione va spento esplicitamente
> con `platform.ai.mock.enabled=false`, così un modello finto non può rispondere al posto di quello
> vero.

## Contratto HTTP dell'adapter REST

`POST <base-url><path>`

```json
{ "task": "image-classification", "inputs": { "image": "base64..." }, "metadata": {} }
```

Risposta attesa: un array `predictions` di oggetti con `label` e `score`.

```json
{ "predictions": [{ "label": "cat", "score": 0.93 }], "model_version": "1.2.0" }
```

I campi fuori contratto (qui `model_version`) restano leggibili in `InferenceResponse.raw()`, anche se null. Un
servizio che non rispetta questa forma si integra con un `InferenceProvider` dedicato
nell'applicazione, senza piegare l'adapter.

Errori di trasporto, risposte non 2xx e payload non interpretabili diventano `InferenceException`.

## Provider propri

Basta dichiarare un bean: viene raccolto automaticamente nel registry e, a parità di nome, ha la
precedenza su quelli derivati dalla configurazione.

```java
@Bean
InferenceProvider onnxProvider() {
  /* ... */
}
```

## Build, release e publishing

### Build locale

Si usa il wrapper Maven del repo (non serve un Maven installato):

```bash
# dalla root del repo
./mvnw -f starters/ai-ml-integration-starter/pom.xml verify    # test, jar, -sources.jar e -javadoc.jar
./mvnw -f starters/ai-ml-integration-starter/pom.xml install   # nel repository Maven locale (~/.m2)
```

Il jar del javadoc si costruisce **a ogni build**, con il doclint attivo: un javadoc rotto fa fallire
la PR, non la release.

In **CI** ([`ci.yml`](../../.github/workflows/ci.yml)) il job `Starter AI/ML` esegue `verify` su
questo pom a ogni PR, e il job `Starter AI/ML (prova della release)` prova la release a secco (vedi
sotto). CodeQL e OWASP dependency-check lo analizzano insieme all'applicazione
([`security.yml`](../../.github/workflows/security.yml)).

### Come si pubblica, in breve

- Lo starter si pubblica su **Maven Central** (Central Portal, `central.sonatype.com`) **solo da
  GitHub Actions**, con il workflow [`starter-release.yml`](../../.github/workflows/starter-release.yml),
  mai dalla macchina di uno sviluppatore.
- La release parte dal push di un tag **`starter-vX.Y.Z`** su un commit di `main`. La versione
  `X.Y.Z` deve essere **già scritta nel pom**, arrivata su `main` con una PR come ogni altra modifica:
  il workflow non cambia la versione.
- Prima di firmare serve l'**approvazione** del revisore dell'environment `maven-central`, l'unico
  posto dove stanno i segreti.
- Una versione pubblicata su Central è **immutabile**: non si cancella e non si sovrascrive. Se esce
  difettosa, si pubblica la patch successiva.
- Il profilo Maven `release` firma gli artefatti con GPG e costruisce il bundle per il portale, ma per
  default **non lo carica**: la proprietà `central.skipUpload` vale `true`. Solo il job `publish`
  passa `-Dcentral.skipUpload=false`. Così `-Prelease deploy` lanciato in locale o nella CI delle PR
  produce `target/central-publishing/central-bundle.zip` e si ferma lì.
- Le versioni `-SNAPSHOT` non si pubblicano. Con un pom in `-SNAPSHOT` il plugin del portale non
  costruisce il bundle: per questo `release-dry-run.sh` costruisce, in una **copia temporanea** dello
  starter, la release corrispondente (`0.1.1-SNAPSHOT` → `0.1.1`), senza toccare il pom del repo. La
  versione costruita è quella che i passi successivi passano a `consumer-check.sh`.

### Cosa fanno i job

| Dove                  | Job                                                             | Quando                                                                                    | Cosa fa                                                                                                                                                                                                                                                                                                                                                                                                                                                                                           |
| --------------------- | --------------------------------------------------------------- | ----------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `ci.yml`              | `starter-ai-ml-release` (_Starter AI/ML (prova della release)_) | Ogni PR e push su `main`                                                                  | Senza segreti: shellcheck degli script; `release-dry-run.sh` (bundle firmato con una chiave GPG **effimera**, non caricato, contenuto e firme controllati, metadati sul pom effettivo; con il pom in `-SNAPSHOT` costruisce in una copia la release corrispondente); prova negativa sulla versione costruita (senza il repository su file lo starter non si risolve, saltata se quella versione è già su Central); `consumer-check.sh` con `.m2` vuoto e lo starter dal bundle. Riepilogo nel run |
| `starter-release.yml` | `checks`                                                        | Push del tag                                                                              | Senza environment né segreti, quindi **prima** di chiedere l'approvazione: `release-check.sh` sul tag, sulla versione del pom e sul commit; riepilogo con tag, versione, commit ed esito dei controlli                                                                                                                                                                                                                                                                                            |
| `starter-release.yml` | `publish`                                                       | Dopo `checks`, con l'**approvazione** dell'environment `maven-central`                    | Ripete i controlli (l'approvazione può arrivare molto dopo), firma con la chiave vera, carica il bundle e attende lo stato `PUBLISHED` del portale (il plugin attende fino a 30 minuti, il job ha un limite di 60). Riepilogo con coordinate e link                                                                                                                                                                                                                                               |
| `starter-release.yml` | `verify-published`                                              | Dopo `publish`, oppure da solo con `workflow_dispatch` (`verify-published` e la versione) | Attende che pom e jar compaiano su `repo.maven.apache.org`, **al massimo 45 minuti** (un tentativo al minuto). Poi `consumer-check.sh` da Maven Central con un `.m2` vuoto e un `settings.xml` vuoto: il contesto Spring parte e `infer(...)` risponde                                                                                                                                                                                                                                            |
| `starter-release.yml` | `dry-run`                                                       | Solo `workflow_dispatch` (`dry-run`)                                                      | Come il job della CI, su un branch a scelta: nessun environment, nessun segreto, nessun caricamento                                                                                                                                                                                                                                                                                                                                                                                               |

`workflow_dispatch` **non pubblica mai**: `publish` gira solo sul push di un tag.

### Comandi locali

Servono `gpg`, `unzip`, `curl`, `md5sum` e `sha1sum`; nessuno dei tre script legge segreti.

```bash
# dalla root del repo
# 1. prova a secco: bundle firmato con una chiave effimera (cancellata all'uscita), non caricato e
#    controllato; con l'argomento, il bundle estratto diventa un repository Maven su file. Con il pom
#    in -SNAPSHOT costruisce in una copia la release corrispondente (0.1.1-SNAPSHOT -> 0.1.1);
#    l'ultima riga stampa la versione costruita, da passare a consumer-check
bash starters/ai-ml-integration-starter/release-dry-run.sh /tmp/starter-repo

# 2. consumer con un .m2 vuoto: lo starter dal repository su file del punto 1...
bash starters/consumer-check/consumer-check.sh 0.1.0 /tmp/starter-repo
#    ...oppure solo da Maven Central, con settings.xml vuoto (verifica dopo la release)
bash starters/consumer-check/consumer-check.sh 0.1.0

# 3. controlli prima della pubblicazione: tag, SemVer, commit su origin/main, versione non ancora su Central
git fetch origin main
bash starters/ai-ml-integration-starter/release-check.sh starter-v0.1.0 0.1.0 "$(git rev-parse HEAD)"
```

`release-check.sh` fallisce con un messaggio che nomina il controllo (`tag`, `semver`, `main`,
`central`). Per le prove si possono sovrascrivere `CENTRAL_BASE_URL`, `GROUP_ID`, `ARTIFACT_ID` e
`MAIN_REF` (commento in testa allo script).

### Preparazione, una volta sola (azioni dell'utente)

Nessun agente può farle: servono il tuo account e la tua chiave. Vanno fatte prima della prima release.

**1. Account sul Central Portal e user token**

1. Vai su <https://central.sonatype.com>, _Sign In_, e accedi **con GitHub** con l'account
   `SalvatoreVallone`. Il namespace `io.github.salvatorevallone` risulta così verificato senza altri
   passaggi.
2. Nella pagina _Namespaces_ controlla com'è scritto esattamente il namespace. Il pom usa
   `io.github.salvatorevallone.basewebapp`, tutto minuscolo. Se il portale mostra una forma diversa,
   **fermati** prima del tag: dopo la `0.1.0` il groupId non si cambia più senza rompere i consumer.
3. Dalla pagina del tuo account genera uno **user token** (_Generate User Token_). Il portale mostra
   username e password del token **una volta sola**: sono i valori dei segreti
   `CENTRAL_TOKEN_USERNAME` e `CENTRAL_TOKEN_PASSWORD` (non la password del login).

**2. Chiave GPG dedicata**

Una chiave **solo per questo progetto**: RSA 4096, con passphrase e con scadenza.

```bash
gpg --full-generate-key            # tipo "RSA and RSA", 4096 bit, scadenza (es. 2y), nome, passphrase robusta
gpg --list-secret-keys --keyid-format long   # annota il fingerprint (40 caratteri), qui <FPR>

# certificato di revoca: conservalo OFFLINE (chiavetta, gestore di password), non nel repository
gpg --output basewebapp-starter-revoca.asc --gen-revoke <FPR>

# chiave pubblica su keys.openpgp.org (uno dei keyserver che Central consulta)
gpg --keyserver hkps://keys.openpgp.org --send-keys <FPR>
```

keys.openpgp.org pubblica l'identità della chiave (nome ed email) solo dopo che confermi il link che
manda all'indirizzo della chiave: confermalo. L'email della chiave diventa pubblica come la chiave
stessa: se non vuoi esporre quella personale, usa un indirizzo dedicato. Per controllare:
`gpg --keyserver hkps://keys.openpgp.org --recv-keys <FPR>` da un'altra macchina, oppure la ricerca
sul sito. Segna la data di scadenza: prima di quella va prorogata (vedi _Rotazione_).

**3. Environment `maven-central` e segreti**

In _Settings → Environments → New environment_, nome **`maven-central`** (il workflow lo cita così):

1. _Required reviewers_: attivalo e aggiungi **te stesso**. Lascia **disattivato** _Prevent
   self-review_, altrimenti non puoi approvare un run partito da un tag che hai creato tu.
2. _Deployment branches and tags_: _Selected branches and tags_ → _Add deployment branch or tag
   rule_ → tipo **Tag**, pattern **`starter-v*`**. Nessun branch.
3. _Environment secrets_: aggiungi i quattro segreti che il workflow legge, con questi nomi esatti.

| Segreto                  | Valore                                                                              |
| ------------------------ | ----------------------------------------------------------------------------------- |
| `CENTRAL_TOKEN_USERNAME` | Username dello user token del portale                                               |
| `CENTRAL_TOKEN_PASSWORD` | Password dello user token del portale                                               |
| `GPG_PRIVATE_KEY`        | Export ASCII-armored della chiave privata: `gpg --armor --export-secret-keys <FPR>` |
| `GPG_PASSPHRASE`         | Passphrase della chiave                                                             |

Sono segreti **dell'environment**, non del repository: solo il job `publish`, approvato, li vede. Per
non lasciare la chiave privata in un file o nella cronologia della shell si può usare `gh`:

```bash
gpg --armor --export-secret-keys <FPR> | gh secret set GPG_PRIVATE_KEY --env maven-central --repo SalvatoreVallone/baseWebApp
gh secret set GPG_PASSPHRASE --env maven-central --repo SalvatoreVallone/baseWebApp           # chiede il valore
gh secret set CENTRAL_TOKEN_USERNAME --env maven-central --repo SalvatoreVallone/baseWebApp
gh secret set CENTRAL_TOKEN_PASSWORD --env maven-central --repo SalvatoreVallone/baseWebApp
```

**4. Ruleset sui tag `starter-v*`**

In _Settings → Rules → Rulesets → New ruleset → New tag ruleset_. Servono **due** ruleset, perché il
bypass vale per tutte le regole di un ruleset:

1. `starter-tag-creazione`: _Enforcement_ **Active**, target **`starter-v*`** (_Include by pattern_),
   regola _Restrict creations_, e nella _Bypass list_ il ruolo **Repository admin**. Così solo un
   amministratore crea i tag di release.
2. `starter-tag-immutabili`: stesso target, regole _Restrict updates_ e _Restrict deletions_,
   **nessun bypass**. Un tag di release non si sposta e non si cancella.

### Procedura di una release

1. **PR di versione.** Nel pom la versione passa a `X.Y.Z` (senza `-SNAPSHOT`), e in questo README la
   aggiornano anche la riga _Coordinate_ della tabella iniziale e l'esempio di [Uso](#uso). Nel
   [`CHANGELOG.md`](CHANGELOG.md) la sezione `Unreleased` diventa `[X.Y.Z] - <data>`, con il link al
   tag in fondo. La CI deve essere verde, compreso il job di prova della release. Poi merge su `main`.
   Per la `0.1.0` questa PR è quella di B4b.
2. **Tag sul commit di merge**, da amministratore:

   ```bash
   git fetch origin main
   git log -1 origin/main                      # deve essere il merge della PR di versione
   git tag -a starter-vX.Y.Z -m "ai-ml-integration-starter X.Y.Z" origin/main
   git push origin starter-vX.Y.Z
   ```

3. **Controlli.** In _Actions → starter-release_ il job `checks` deve essere verde. Se è rosso, non è
   stato caricato niente: vedi _Se la release fallisce_.
4. **Approvazione.** Il job `publish` resta in attesa: _Review deployments_ → `maven-central` →
   _Approve and deploy_. Prima di approvare controlla tag, commit e versione nel riepilogo di
   `checks`.
5. **Verifica.** `publish` termina con le coordinate e i link nel riepilogo. Poi `verify-published`
   attende la propagazione e builda il consumer da Central. Se scade il limite di 45 minuti, rilancia
   solo la verifica: _Run workflow_ su `main`, _mode_ `verify-published`, _version_ `X.Y.Z`.
6. **Ritorno a SNAPSHOT.** Una PR porta il pom a `X.Y.(Z+1)-SNAPSHOT` e apre una sezione
   `Unreleased` nel CHANGELOG. Per la `0.1.0` è il task T9 di B4b, che porta lo starter a
   `0.1.1-SNAPSHOT` e registra l'esito della release. Una GitHub Release non si crea in automatico:
   se serve, la crei a mano dal tag.

### Se la release fallisce

La regola è una: **una versione già pubblicata non si ripubblica mai**. Si corregge e si passa alla
patch successiva (`X.Y.Z+1`), con una nuova PR di versione e un nuovo tag.

| Dove si ferma                                                    | Cosa vuol dire                                                                   | Cosa fare                                                                                                                                                                                                                                           |
| ---------------------------------------------------------------- | -------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `checks`, controllo `tag` o `semver`                             | Il tag non corrisponde alla versione del pom, oppure il pom è ancora `-SNAPSHOT` | Non è stato caricato niente. Si crea il tag giusto sul commit giusto. Il tag sbagliato resta, perché il ruleset ne impedisce la cancellazione: solo se intralcia, un amministratore lo rimuove disattivando per un momento `starter-tag-immutabili` |
| `checks`, controllo `main`                                       | Il commit del tag non appartiene a `main`                                        | Come sopra: si tagga il commit di merge su `main`                                                                                                                                                                                                   |
| `checks`, controllo `central`                                    | La versione è **già pubblicata** su Central                                      | Non si ripubblica: PR alla patch successiva e nuovo tag                                                                                                                                                                                             |
| `publish`, prima del caricamento (firma, autenticazione 401/403) | Segreti mancanti, scaduti o sbagliati                                            | Si correggono i segreti dell'environment e si usa _Re-run failed jobs_: i controlli si ripetono e serve una nuova approvazione                                                                                                                      |
| `publish`, deployment `FAILED` sul portale                       | Il portale ha rifiutato il bundle (il log del plugin dice perché)                | Niente è stato pubblicato. Si scarta il deployment dalla pagina _Deployments_ del portale, si corregge con una PR e si rilancia. Se la correzione cambia il codice, si passa alla patch successiva                                                  |
| `publish`, timeout con il deployment ancora in `PUBLISHING`      | Il portale è lento                                                               | **Non** rilanciare `publish`. Si controlla lo stato sul portale. Quando è `PUBLISHED`, si lancia `verify-published` con `workflow_dispatch`                                                                                                         |
| `verify-published`, limite di 45 minuti                          | Propagazione lenta di `repo.maven.apache.org`                                    | Si rilancia `verify-published` con `workflow_dispatch` più tardi                                                                                                                                                                                    |
| `verify-published`, build o test del consumer                    | La versione pubblicata è difettosa                                               | La versione resta su Central. Correzione in una PR, poi release della patch successiva, segnalata nel CHANGELOG                                                                                                                                     |

Mai: pubblicare dalla propria macchina, spostare o ricreare un tag di release, caricare a mano sul
portale una versione già taggata con contenuto diverso.

### Rotazione di chiave e token

- **User token del portale.** Se scade, se lo perdi o se sospetti un'esposizione: generane uno nuovo
  dalla pagina dell'account del portale, revoca il precedente e aggiorna `CENTRAL_TOKEN_USERNAME` e
  `CENTRAL_TOKEN_PASSWORD` nell'environment.
- **Chiave GPG in scadenza.** Prorogala prima della scadenza, poi ripubblicala e aggiorna il segreto
  (l'export contiene la nuova scadenza):

  ```bash
  gpg --quick-set-expire <FPR> 2y          # chiave primaria
  gpg --quick-set-expire <FPR> 2y '*'      # sottochiavi
  gpg --keyserver hkps://keys.openpgp.org --send-keys <FPR>
  gpg --armor --export-secret-keys <FPR> | gh secret set GPG_PRIVATE_KEY --env maven-central --repo SalvatoreVallone/baseWebApp
  ```

- **Chiave GPG compromessa o persa.** Importa il certificato di revoca conservato offline
  (`gpg --import basewebapp-starter-revoca.asc`) e ripubblica la chiave revocata sul keyserver.
  Poi genera una chiave nuova (passo 2 della preparazione) e aggiorna `GPG_PRIVATE_KEY` e
  `GPG_PASSPHRASE`. Le versioni già pubblicate restano firmate con la chiave vecchia; la prossima
  release usa la nuova.
- Dopo una rotazione, la prova che i segreti funzionano è la release successiva: il `dry-run` usa una
  chiave effimera e non li legge.

### Versioni (SemVer `0.x`)

- Lo starter segue il [Versionamento Semantico](https://semver.org/lang/it/). Finché la versione è
  `0.x` l'**API non è stabile**: anche una minor (`0.2.0`) può contenere modifiche incompatibili, e
  il [`CHANGELOG.md`](CHANGELOG.md) le segnala sempre.
- Patch (`0.1.1`): correzioni compatibili. Minor (`0.2.0`): funzionalità nuove o modifiche
  incompatibili. La `1.0.0` arriva quando l'API si considera stabile, su decisione dell'utente.
- Fra una release e l'altra `main` porta la versione successiva in `-SNAPSHOT` (per esempio
  `0.1.1-SNAPSHOT`), che non si pubblica.
