# B4f — `/management/info` pubblico

**Stato:** approvata (2026-12-13: D1 opzione A, D2 e D3 come raccomandato) · **Ambito:** framework · **Autore:** analista · **Data:** 2026-12-13

## Contesto e obiettivo

Riga B4f di `docs/sviluppo-autonomo.md` §2: in produzione `GET /management/info` risponde a
chiunque, anche senza token, con commit, branch e profili attivi. La roadmap chiede di ridurre i dati
o di limitare l'endpoint agli admin, valutando la versione mostrata nella navbar.

B4d (`specs/B4d-pagine-admin-prod/`) ha appena ristretto l'actuator in prod
(`health,info,prometheus,metrics,jhimetrics`). Tutto `/management/**` è riservato a `ROLE_ADMIN`
tranne `health` e `info`.

**Obiettivo:** un visitatore anonimo non deve poter leggere da `/management/info` dati di build
che non servono al frontend: commit, descrizione git, branch, coordinate Maven. L'app non deve
rompersi né per l'anonimo né per gli utenti autenticati, e lo sviluppo locale resta com'è.

## Stato attuale (verificato nel codice il 2026-12-13)

### Da dove vengono i dati

| Sezione della risposta | Origine | Dove |
|------------------------|---------|------|
| `git` | `GitInfoContributor` di Spring Boot con `management.info.git.mode: full` (comune, quindi anche prod). Legge `git.properties`, che il `git-commit-id-maven-plugin` genera **solo nel profilo Maven `prod`**, cioè nell'immagine Jib del CI. Il file contiene `git.branch`, `git.commit.id.abbrev` e `git.commit.id.describe` | `application.yml` righe ~58-60; `pom.xml` righe ~695-713 (configurazione) e ~1024 (attivazione in `prod`) |
| `build` | `BuildInfoContributor`: `META-INF/build-info.properties`, generato dal goal `build-info` di `spring-boot-maven-plugin` in ogni build (artifact, group, name, version, time) | `pom.xml` righe ~575-582 |
| `display-ribbon-on-profiles` | `EnvironmentInfoContributor` (`management.info.env.enabled: true`): pubblica **tutte** le proprietà `info.*` | `application.yml` righe ~61-62 e ~180-182 |
| `activeProfiles` | `ActiveProfilesInfoContributor` di JHipster (`tech.jhipster.config.info`) | `jhipster-framework` 9.4.0 |

Accesso: `.requestMatchers("/management/info").permitAll()` in `SecurityConfiguration.java`
(riga ~92), comune a tutti i profili. Né `application-prod.yml` né i test toccano
`management.info.*`. Nessun test e nessun controllo di `smoke-test.sh` riguarda `/management/info`.

### Esempio di risposta di oggi in produzione (anonimo)

L'esempio è ricostruito dalla configurazione e dai file generati da una build `-Pprod` locale
(`target/classes/git.properties`, `target/classes/META-INF/build-info.properties`). Non è stato
chiamato un server in esecuzione. Con la build del CI cambiano solo i valori: branch del job,
`describe` senza `-dirty`.

```json
{
  "display-ribbon-on-profiles": "dev",
  "git": {
    "branch": "claude/dreamy-hamilton-a5adm7",
    "commit": { "id": { "abbrev": "16aaf64", "describe": "starter-v0.1.0-40-g16aaf64-dirty" } }
  },
  "build": {
    "artifact": "base-web-app",
    "name": "Base Web App",
    "time": "1980-02-01T00:00:00Z",
    "version": "0.0.1-SNAPSHOT",
    "group": "com.basewebapp"
  },
  "activeProfiles": ["prod"]
}
```

Cosa rivela a chiunque: il commit esatto in esecuzione, che permette di confrontare il codice
pubblico e capire quali correzioni mancano; il nome del branch, che sui deploy di prova può
contenere nomi interni; tag e distanza dal tag; lo stato `-dirty` delle build locali; i profili attivi.

### Chi usa `/management/info` nel frontend

Tutto passa da `ProfileService.getProfileInfo()` (`layouts/profiles/profile.service.ts`), che legge
**solo** `activeProfiles` e `display-ribbon-on-profiles`. Il modello `InfoResponse` dichiara `git` e
`build`, ma nessun codice li legge.

| Chi | Quando | Cosa usa | Se la chiamata fallisce |
|-----|--------|----------|-------------------------|
| `PageRibbon` (`layouts/profiles/page-ribbon.ts`, in `main.html`) | All'avvio, **anche da anonimo** | `ribbonEnv` (nastro "Development" se il profilo attivo è in `display-ribbon-on-profiles`, cioè `dev`) | `catchError` → nessun nastro |
| `Navbar.ngOnInit` (`layouts/navbar/navbar.ts`) | All'avvio, **anche da anonimo** | `inProduction` (signal non usato nel template), `openAPIEnabled` (voce API del menu admin) | Nessun `catchError`: i default restano (`inProduction=true`, `openAPIEnabled=false`) |
| `managementEndpointsGuard('docs')` (`admin/management-endpoints.guard.ts`, B4d) | Rotta `/admin/docs` (solo admin) | `openAPIEnabled` | `catchError` → `false` → `/404` |

**Versione nella navbar:** non dipende da `/management/info`. Viene da `environment.VERSION`, che è
`__VERSION__` fissato **a compile-time** da `build-plugins/define-esbuild.ts`: si usa `APP_VERSION`,
passato dal profilo Maven `prod` come `${project.version}` (`pom.xml` righe ~1063 e ~1203), e in
mancanza la versione di `package.json` (fallback di B4e). La stessa versione di `build.version` è
quindi **già pubblica** nel bundle JS e nella navbar. Nessuna delle opzioni sotto la cambia.

### Cosa si rompe se `/management/info` diventa ADMIN-only senza toccare il frontend

- **Anonimo:** la chiamata all'avvio riceve **401** (stesso entry point di `/management/prometheus`,
  controllato da `smoke-test.sh`). `authExpiredInterceptor` intercetta ogni 401 fuori da `api/account`:
  salva l'URL, esegue il logout e fa **navigate a `/login`**. Da anonimo diventerebbero quindi
  irraggiungibili la home, la registrazione, l'attivazione e il reset della password: ogni pagina
  porterebbe al login. In più `errorHandlerInterceptor` diffonde `httpError`, cioè un avviso
  d'errore a video, perché il 401 non è di `api/account`.
- **Utente autenticato non admin:** **403** a ogni caricamento, con l'avviso d'errore a video.
- **Admin dopo il login:** `profileInfo$` è in `shareReplay` e `Navbar.ngOnInit` lo legge una sola
  volta. Se la prima chiamata è avvenuta da anonimo, `openAPIEnabled` resta `false` fino al
  ricaricamento della pagina. Oggi il problema non si vede perché la chiamata non fallisce mai.
- **Dev:** l'anonimo perderebbe il nastro "Development", a meno che la regola di sicurezza non
  dipenda dal profilo.

## Opzioni e raccomandazione dell'analista

### D1 — Strategia

| Opzione | Cosa | Pro | Contro |
|---------|------|-----|--------|
| **A — Ridurre il contenuto in prod (raccomandata)** | In `application-prod.yml`: `management.info.git.enabled: false` e `management.info.build.enabled: false` (vedi D2). `/management/info` resta pubblico e risponde solo con `activeProfiles` e `display-ribbon-on-profiles` | Elimina il dato davvero sensibile (commit, branch, describe). Sono due proprietà standard di Spring Boot 4.1.3, verificate nel metadata di `spring-boot-actuator-autoconfigure`. Il frontend non cambia, nessun rischio di redirect o avvisi, dev invariato. Un deploy può tornare indietro con `MANAGEMENT_INFO_GIT_ENABLED=true` | `activeProfiles` resta pubblico (D3). Via HTTP non si legge più il commit in esecuzione: si ricava dal tag `sha-<7>` dell'immagine (`image.yml`) |
| B — ADMIN-only in prod | Regola di sicurezza `hasAuthority(ADMIN)` su `/management/info` solo in prod, tramite profilo o proprietà, perché in dev l'anonimo deve continuare a vedere il nastro. `ProfileService` chiama l'endpoint solo per `ROLE_ADMIN`, come `ManagementEndpointsService` di B4d, e altrimenti restituisce i default. Il risultato si azzera al cambio di account e `Navbar` si risottoscrive. Gli errori sono esenti sia dall'avviso (`SKIP_ERROR_ALERT`) sia dal redirect di `authExpiredInterceptor`, che oggi non ha un'esenzione e andrebbe modificato (codice generato) | Massima chiusura: l'anonimo non vede nemmeno i profili | Molte più modifiche (sicurezza dipendente dal profilo, servizio, navbar, due interceptor generati, test) per nascondere `["prod"]`, un dato a basso valore. Commit e branch restano comunque visibili agli admin, dove non servono a nessuna pagina. Rischio di regressioni sul flusso anonimo (redirect a `/login`) |
| C — Pubblico ridotto e dettagli completi agli admin | A, più un contributor custom che aggiunge `git`/`build` se l'utente è admin, oppure un endpoint `/api/admin/build-info` | L'admin vede il commit nell'app | Codice nuovo e fuori dalle convenzioni di Spring Boot e JHipster per un dato che nessuna pagina mostra e che l'operatore ha già nel tag dell'immagine. **Scartata** |

**Raccomandazione: A.** Rimuove il dato davvero sensibile con due righe di configurazione, senza
toccare il frontend. B costa molto di più per nascondere un'informazione di poco valore, e il
redirect a `/login` dell'anonimo (vedi sopra) è un rischio concreto.

### D2 — La sezione `build` in prod

- **Disattivarla (raccomandato):** la risposta pubblica contiene solo ciò che il frontend legge.
  `version` è già pubblica nella navbar, `time` è costante (1980, build riproducibile), artifact e
  group non servono a nessuno.
- Mantenerla: si potrebbe leggere la versione con `curl` senza aprire l'app. Scartata: il dato è già
  nella navbar e per il deploy conta il tag dell'immagine.

### D3 — `activeProfiles` resta pubblico

- **Accettarlo (raccomandato):** il frontend lo usa da anonimo (nastro) e in prod vale `["prod"]`.
  Rivela di più solo se il deploy aggiunge profili, cosa che `deploy.md` §1.2 sconsiglia (`api-docs`).
  Il rischio va documentato in `sicurezza.md` §4.
- Filtrarlo, cioè pubblicare solo i profili che il frontend usa (`prod`, `api-docs`, quelli di
  `display-ribbon-on-profiles`), con un contributor che sostituisce quello di JHipster. Scartata:
  codice custom per un guadagno minimo. Se serve chiudere del tutto, l'opzione è B.

## Requisiti

(Scritti per l'opzione A con D2 = disattivare. Se l'utente sceglie B, requisiti e task vanno
riscritti prima dell'approvazione.)

- R1 — In prod `/management/info` non pubblica `git` né `build`, anche se `git.properties` e
  `build-info.properties` sono nel classpath. La configurazione sta in `application-prod.yml`, con un
  commento sul perché e su come un deploy potrebbe riattivarli, sconsigliato.
- R2 — In prod `/management/info` resta pubblico e continua a contenere `activeProfiles` e
  `display-ribbon-on-profiles`: nastro, navbar e guard di `docs` funzionano come oggi.
- R3 — Configurazione comune e dev invariate: `application.yml` non cambia `management.info.*`.
- R4 — Un test backend legge le proprietà `management.info.*` da `application-prod.yml`, senza
  duplicarle, come fa `ProdManagementExposureIT`, e fallisce con la configurazione di prima.
- R5 — `smoke-test.sh` verifica sull'istanza che l'anonimo riceva `/management/info` senza `git`
  né `build`.
- R6 — Documentazione: rischi residui (D3, proprietà `info.*` pubbliche, riattivazione dal deploy) e
  come si ricava la versione in esecuzione dal tag dell'immagine.

## Fuori ambito

- Cambiare la versione mostrata nella navbar o il suo calcolo (B4e). È verificato che non dipende da
  `/management/info`.
- Rimuovere il `git-commit-id-maven-plugin` o il goal `build-info` dal `pom.xml` (codice generato da
  JHipster). Con la configurazione, un deploy o un consumer può riattivare i dati se gli servono.
- Il signal `inProduction` di `Navbar`, non usato nel template: è codice generato, si lascia.
- I 401 di `/api/account` da anonimo (accettati in B4e).
- Le opzioni B e C, salvo diversa decisione dell'utente su D1.

## Criteri di accettazione

- **AC1** — Dato il contesto con le proprietà `management.info.*` di `application-prod.yml` e con
  `git.properties` e `build-info.properties` di prova nel classpath, quando un client **senza token**
  chiama `GET /management/info`, allora la risposta è 200 e le sole chiavi di primo livello sono
  `activeProfiles` e `display-ribbon-on-profiles`: niente `git`, niente `build`.
- **AC2** — Nella stessa risposta di AC1, `activeProfiles` contiene i profili attivi del contesto di
  test e `display-ribbon-on-profiles` vale `dev`. Sono i due campi che `ProfileService` legge.
- **AC3** — Se si toglie da `application-prod.yml` l'override di T1, cioè con la configurazione di
  prima, il test di AC1 **fallisce** perché `git` e `build` sono presenti. L'esito si riporta nella
  nota del task.
- **AC4** — Dato lo stesso contesto senza gli override di prod, cioè con la sola configurazione
  comune (`management.info.git.mode: full`), quando un client chiama `GET /management/info`,
  allora `git` e `build` ci sono: dev non cambia.
- **AC5** — Data l'immagine `-Pprod` avviata col compose di produzione, quando un anonimo apre la
  home, allora non è reindirizzato a `/login`, non compare alcun avviso d'errore, non compare il
  nastro e la navbar mostra `v<project.version>` come prima di B4f. Quando un admin fa login, il
  menu *Amministrazione* è uguale a B4d. Nessun file in `src/main/webapp/app` è modificato.
- **AC6** — Quando si lancia `smoke-test.sh` contro l'istanza di prod, allora c'è un controllo nuovo:
  `/management/info` senza token risponde 200, contiene `activeProfiles` e **non** contiene `"git"`
  né `"build"`. Lo script passa da 17 a 18 controlli, shellcheck è pulito, e lo script è verde sul
  compose locale e nel job `image` della PR.
- **AC7** — `docs/sicurezza.md` §4 dice cosa pubblica `/management/info` in prod e i rischi
  residui: profili attivi pubblici, ogni proprietà `info.*` pubblica, `MANAGEMENT_INFO_*_ENABLED`
  dal deploy. `docs/deploy.md` §1.2 o §1.6 indica come risalire alla versione in esecuzione (tag
  `sha-<7>` o digest dell'immagine) e il controllo nuovo dello smoke test. `docs/sviluppo-autonomo.md`
  aggiorna la riga B4f e il registro.

## Impatti

| Area | Impatto | Riferimento |
|------|---------|-------------|
| API (`/api/v1`, errori RFC 7807) | Nessuno su `/api/v1`. Cambia il contenuto di un endpoint dell'actuator in prod: `/management/info` perde `git` e `build`. Monitoraggi esterni che leggessero `build.version` da lì vanno adeguati (vedi Rischi) | `docs/convenzioni-api.md` |
| Modello dati / JDL | Nessuno | `docs/guida-entita-jdl.md` |
| Sicurezza (accessi, log, dati sensibili) | Meno dati pubblici in prod. Regole di accesso invariate (`/management/info` resta `permitAll`). Nessun impatto sui log. Per i consumer con dati sensibili (§7) nessuna differenza: `info` non contiene dati personali | `docs/sicurezza.md` §4, §7 |
| Frontend | Nessuna modifica: `ProfileService` legge solo i campi che restano. Versione della navbar invariata (compile-time) | `profile.service.ts`, `navbar.ts`, `build-plugins/define-esbuild.ts` |
| Starter AI/ML | Nessuno | — |
| Configurazione / deploy | `application-prod.yml` (2 proprietà). Variabili facoltative `MANAGEMENT_INFO_GIT_ENABLED` / `MANAGEMENT_INFO_BUILD_ENABLED`, sconsigliate e da documentare solo come rischio | `docs/deploy.md` §1.2 |
| CI | Il job `image` esegue lo smoke test con il controllo nuovo | `.github/workflows/image.yml` |

## Testi e chiavi i18n

Nessun testo visibile nuovo o modificato: con l'opzione A il frontend non cambia, e lo stesso
varrebbe per l'opzione B, dove i default sono silenziosi. Nessun task per `etichette`.

## Rischi e decisioni

- **Profili attivi ancora pubblici (D3):** accettato. Se un deploy aggiunge profili dal nome
  eloquente, li pubblica. Va scritto in `sicurezza.md` §4.
- **`management.info.env.enabled: true`:** ogni proprietà `info.*`, comprese le variabili d'ambiente
  `INFO_*`, diventa pubblica. Va scritto in `sicurezza.md` §4: mai segreti sotto `info.*`. Non lo si
  disattiva perché `display-ribbon-on-profiles` passa di lì e serve al nastro in dev.
- **Riattivazione dal deploy:** `MANAGEMENT_INFO_GIT_ENABLED=true` rende di nuovo pubblico il commit.
  Il comportamento è lasciato possibile e documentato come sconsigliato. L'alternativa scartata è
  rimuovere il plugin dal `pom.xml`: tocca codice generato e toglie la scelta a consumer che
  proteggono l'app con altri mezzi.
- **Tracciabilità per l'operatore:** il commit non si legge più via HTTP. Si legge dal tag
  `sha-<7>` dell'immagine pubblicata da `image.yml`, o dal digest del container in esecuzione. Va
  scritto in `deploy.md`.
- **Monitoraggi o consumer che leggono `build.version`:** oggi nel repo non ce ne sono (grep su
  `src/main/webapp` e `smoke-test.sh`). Un consumer che ne avesse bisogno riattiva `build` nella sua
  configurazione di prod.
- **Test a fette:** come `ProdManagementExposureIT`, il test deve importare le auto-configurazioni
  dell'endpoint `info` e dei contributor, più `JHipsterInfoContributorConfiguration`. I file di
  prova `git.properties` e `build-info.properties` vanno indicati con `spring.info.git.location` e
  `spring.info.build.location`, così il test non dipende da una build `-Pprod` precedente in
  `target/`. Il file `application.yml` di test oscura quello comune (nota di B4d): le proprietà
  comuni che servono ad AC4 vanno passate esplicitamente, come in B4d per `base-path`.
- **Se l'utente sceglie B:** vedi "Cosa si rompe se diventa ADMIN-only". I requisiti minimi sono
  l'esenzione dal redirect di `authExpiredInterceptor`, la chiamata solo per `ROLE_ADMIN` e l'azzeramento
  al cambio di account. Requisiti, AC e task vanno riscritti.

## Domande aperte

- [ ] **D1** — Strategia: A (ridurre il contenuto in prod, resta pubblico; raccomandata), B
  (ADMIN-only in prod con adeguamento del frontend) o C (scartata)?
- [ ] **D2** — Con A: disattivare anche `build` in prod (raccomandato) o tenerlo?
- [ ] **D3** — Accettare `activeProfiles` pubblico, documentandolo (raccomandato), o filtrarlo?
