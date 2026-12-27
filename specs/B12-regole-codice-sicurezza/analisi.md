# B12 — Regole del codice e verifica di sicurezza

**Stato:** approvata · **Ambito:** framework · **Autore:** analista · **Data:** 2026-12-23

## Contesto e obiettivo

Richiesta dell'utente (2026-12-23): controllare tutto il codice, generato compreso, e aggiornare
l'agente `coder` perché rispetti tre regole: Javadoc completi (parametri, risultato, eccezioni),
niente nomi di classe qualificati nel codice (si importa), controlli di sicurezza su ogni metodo
(SQL injection, XSS, CSRF).

Già deciso, non si riapre: Javadoc su tutta la produzione (`src/main/java` e starter), anche sul codice
JHipster, esclusi getter, setter, `equals`/`hashCode`/`toString`, override e test; controllo in CI;
indirizzi API nel frontend e pagina API docs restano come sono; ordine B12, B11, B10, B9b, B9c.

Misure del 2026-12-23 su `cf2b032`, con la configurazione di R1:

| | Base | Starter e consumer-check | Totale |
|---|---|---|---|
| Metodi senza Javadoc | 112 | 9 | 121 |
| Tag `@param`, `@return`, `@throws` mancanti | 52 | 14 | 66 |
| Nomi qualificati | 23 (18 in produzione, 5 nei test) | 0 | 23 |
| **Totale** | 187 | 23 | **210, in 43 file** |

## Requisiti

### Regole automatiche

- **R1 — Checkstyle, già presente (14.5.0), senza dipendenze nuove.** File nuovo `checkstyle-java.xml`
  (Allegato A), esecuzione `regole-java` di `maven-checkstyle-plugin` legata a `verify`, con
  `includes` = `src/**/*.java,starters/*/src/**/*.java`. Una sola esecuzione copre base, starter e
  test, circa 4 secondi. `checkstyle.xml` (NoHttp) non cambia. In CI un passo
  `./mvnw -ntp checkstyle:check@regole-java` prima dei test, per fallire presto.
- **R2 — Cosa controlla.**
  - Javadoc presente su ogni metodo, privati compresi, e su ogni metodo delle interfacce, repository
    Spring Data compresi.
  - `@param`, `@return` e `@throws` presenti e non vuoti. `@throws` è richiesto per le eccezioni della
    firma **e** per ogni `throw new X` scritto nel metodo, anche se non controllata.
  - Nessun nome qualificato, annotazioni e test compresi. Vale anche per `X.class`, cast e generici;
    commenti e stringhe non contano.
- **R3 — Cosa esclude, oltre a quanto già deciso.** Setter fluenti (`return this`) e accessori dei
  `*Criteria` generati: sono setter e getter. Costruttori: D4.
- **R4 — Omonimie.** Java non ha alias: se due classi hanno lo stesso nome, una va scritta per intero.
  Il controllo la accetta da solo quando il nome semplice è già importato o dichiarato nel file. Se
  l'omonima sta nello stesso package, che Checkstyle non vede, serve nelle due righe sopra il commento
  `// Nome qualificato: <motivo>`. Prima si prova a toglierla:

  | File | Cosa si fa |
  |---|---|
  | `CacheConfiguration` | `Cache`, `CacheManager`, entità e `UserRepository` importati. `Configuration` di JCache sparisce costruendo la configurazione dentro `createCache(cm, nome, durata)` |
  | `DomainUserDetailsService` | il metodo privato restituisce `UserWithId`; resta solo `extends` di `User` di Spring Security (omonimia) |
  | `ExceptionTranslator` | `UsernameAlreadyUsedException` e `LastAdminException` importate; restano `EmailAlreadyUsedException` e `InvalidPasswordException` di `service`, omonime nello stesso package, col commento |
  | `Authority` | `jakarta.persistence.*` diventa import espliciti; resta `@Transient` di Spring Data (omonimia) |
  | `UserAccessRepository`, `UserResource`, `PublicUserResource`, 3 test | import |

### Codice generato dopo

- **R5 — Script `tools/regole-java/completa-generato.mjs`** (D1), da eseguire dopo ogni `jhipster jdl`:
  importa `ParameterObject` e le entità di `CacheConfiguration` (togliendo le voci che JHipster
  ripete), scrive i Javadoc dei soli metodi che JHipster genera sempre uguali, aggiunge
  `@throws BadRequestAlertException` e il `@param pageable` mancante, e mette su `/count` il
  `@PreAuthorize` dell'elenco (S2). Non tocca i metodi che non riconosce: quelli li segnala Checkstyle
  e li scrive il coder. Ripetibile: due esecuzioni danno lo stesso risultato. Poi si esegue Prettier.
- **R6 — Arriva ai consumer** con `create-app` e `update-from-base` (`tools/regole-java/` non è fra le
  esclusioni). `guida-entita-jdl.md` §3 e §5, `create-app.md` §5 e `verifica-consumer.sh` (fase `ac10`)
  includono lo script. Per un consumer con entità già generate: aggiornamento, script, poi i metodi
  propri che restano, nella stessa PR.

### Sicurezza

- **R7** — Correggere S1, S2, S3 e S4 della tabella sotto, ognuno con il suo test.
- **R8 — Regole ArchUnit** in `SecurityRulesTest` (nuovo, accanto a `TechnicalStructureTest`), valide
  anche nei consumer:
  1. ogni `@RequestBody` ha `@Valid` o un vincolo di validazione; escluse le `@PatchMapping`, dove il
     corpo parziale di JHipster ha i campi obbligatori nulli;
  2. in un controller, `@PreAuthorize` sta su tutti gli endpoint o su nessuno;
  3. niente SQL grezzo: `JdbcOperations`, `Statement`, `Connection`, `createNativeQuery`,
     `nativeQuery = true`, `JpaSort.unsafe`; niente `EntityManager.createQuery(String)` fuori dai
     `*WithBagRelationshipsImpl` generati;
  4. niente `Cookie`, `ResponseCookie`, `HttpSession` (protegge la scelta sul CSRF).
- **R9 — ESLint** (`no-restricted-syntax`, già disponibile): errore su assegnazione di `innerHTML`,
  `outerHTML`, `srcdoc`, su `bypassSecurityTrust*`, `insertAdjacentHTML`, `document.write` nei `.ts` e
  su `[innerHTML]`, `[outerHTML]`, `[srcdoc]` nei template. Eccezioni motivate: i due template degli
  avvisi (sanificati) e la direttiva `jhiTranslate` dopo la correzione.
- **R10 — Test sul CSRF**: un token valido messo in un cookie non autentica (`401`) e il login non
  imposta cookie.

### Agenti, skill, documenti

- **R11** — Testi dell'Allegato B in `coder.md`, `revisore.md`, `java.md`, `frontend.md`, `verifica`.
- **R12** — `docs/sicurezza.md` §3 e §8 aggiornati con l'esito sotto (§3.1 dice "nessuna `@Query`
  custom", non più vero da B9a).

## Verifica di sicurezza

### Inventario degli endpoint

Elenco letto dai mapping registrati a runtime. L'accesso è verificato da `ApiAuthorizationMatrixIT` (B7).

| Metodo e percorso | Chi | Validazione dell'input | Esito |
|---|---|---|---|
| POST `/api/authenticate` | tutti | `@Valid LoginVM`; rate limit | sicuro |
| GET `/api/authenticate` | tutti | nessun input | sicuro |
| POST `/api/register` | tutti | `@Valid ManagedUserVM`; `activated` e `authorities` inviati sono ignorati (provato) | S4; rate limit in B11 |
| GET `/api/activate` | tutti | `key` obbligatoria, usata come parametro | sicuro |
| POST `/api/account/reset-password/init` | tutti | `@Email @Size`; risposta uguale se l'email non esiste | sicuro; rate limit in B11 |
| POST `/api/account/reset-password/finish` | tutti | **manca `@Valid`** | **S3** |
| GET `/api/account` | autenticato | nessun input | sicuro |
| POST `/api/account` | autenticato | `@Valid AdminUserDTO`; cambia solo i dati propri, ruoli e stato ignorati | **S4** |
| POST `/api/account/change-password` | autenticato | **manca `@Valid`**; `{}` risponde 400 | da allineare con S3 |
| GET `/api/users` | admin | ordinamento con elenco ammesso | sicuro |
| GET, POST `/api/admin/users` | admin | elenco ammesso; `@Valid` | S4 su POST |
| PUT `/api/admin/users`, `/{login}` | admin | `@Valid`, `@Pattern` sul login | sicuro; S7; 500 in B11 |
| GET, DELETE `/api/admin/users/{login}` | admin | `@Pattern` attivo (400 su `<script>x`) | sicuro |
| GET, POST `/api/authorities`, GET, DELETE `/{id}` | admin | `@Valid`; id come parametro | sicuro; nome in B11 |
| GET `/api/v1/version` | tutti | nessun input | sicuro |
| `/api/v1/**` | autenticato | del consumer | D2 per `/api/v1/admin/**` |
| altri `/api/**` (CRUD generati) | admin | `@Valid`; PATCH senza | S2, S5 |
| GET `/management/health/**`, `/management/info` | tutti | nessun input | sicuro (B4f) |
| `/management/**`: in prod `prometheus`, `metrics`, `jhimetrics`; in dev anche `env`, `loggers`, `configprops`, `logfile`, `threaddump`, `caches`, `liquibase`, `jhiopenapigroups` | admin | — | sicuro (B2, B4d) |
| `/v3/api-docs/**` | admin | — | sicuro |
| `/swagger-ui/**`, file statici | tutti | solo file, nessun dato | sicuro |

La base non ha caricamento di file, redirect verso indirizzi forniti dall'utente, né
`@GetMapping` che modifichi dati, tranne `/api/activate`, che richiede la chiave segreta.

### Problemi trovati

| Id | Gravità | Problema ed evidenza | Trattamento |
|---|---|---|---|
| **S1** | media | **XSS nella direttiva `jhiTranslate`**: `translate.directive.ts:47` scrive `innerHTML` senza sanificare, parametri compresi. Provato: `[translateValues]="{ id: '<img src=x onerror=…>' }"` arriva intatto nella pagina. Nella base oggi non è sfruttabile (login con caratteri limitati; un ruolo con `<` è rifiutato, per caso, da `new URI`), ma le finestre di cancellazione passano `{ id }` e un consumer può passare un nome scritto da un utente. La CSP di prod è una seconda barriera, non in dev | **correggere**: `DomSanitizer.sanitize(SecurityContext.HTML, …)`. Provato: `onerror` sparisce, `<strong>` e link restano, 341 test verdi |
| **S2** | media, nei consumer | **`GET /api/<entità>/count` generato senza `@PreAuthorize`** (opzione `filter`), anche con `@EntityAuthority`: visto in `InvoiceResource.countInvoices`. Il default admin lo copre; ma se un consumer apre `/api/invoices/**` con un customizer, manca la seconda chiave e il conteggio, con filtri su ogni campo, si apre (dedotto dalle regole, non provato) | **correggere** nello script (R5) e bloccare con R8.2 |
| **S3** | bassa | **`reset-password/finish` senza `key` risponde 500**, pubblico. `AccountResource.java`: corpo senza `@Valid`; `findOneByResetKey(null)` diventa `reset_key is null` e trova gli utenti senza reset in corso. Non permette di cambiare password solo perché la data di reset è nulla | **correggere**: `@Valid`, `@NotBlank` su `key`, `@NotEmpty` sui campi di `PasswordChangeDTO` → 400. Non `@NotBlank`: la registrazione ammette una password di soli spazi, e chi ce l'ha deve poterla cambiare (revisione di B12a) |
| **S4** | bassa | **500 con email assente**: `findOneByEmailIgnoreCase(null)` diventa `email is null`. La registrazione accetta un account senza email; con due account così, `POST /api/account` e `POST /api/admin/users` senza email rispondono 500 (provato) | **correggere**: nessuna ricerca se l'email è nulla |
| **S5** | bassa, nei consumer | **Ordinamento libero nei CRUD generati**: `?sort=proprietario.password` risponde 200, ordinato per hash della password (provato). Una proprietà inesistente dà 500 | **accettato per gli endpoint admin**; elenco ammesso obbligatorio se l'endpoint si apre a non admin (Allegato B). Il 500 si propone per B11 |
| **S6** | bassa | Gli errori di validazione riportano il valore rifiutato, anche una password troppo corta, a chi l'ha inviata e nei log DEBUG | **accettato**: in prod il messaggio è mascherato (letto nel codice, non provato) e il livello è INFO |
| **S7** | bassa | `PUT /api/admin/users/{login}` usa l'id del corpo e ignora il login del percorso | **accettato**: solo admin, comportamento JHipster |

Già assegnati, qui solo citati. **B11**: email con `langKey` nullo, `langKey` non validato, authority,
500 su `PUT /api/admin/users`, `toLowerCase`, rate limit di register e reset, limite della password.
**Branch `claude/fix-difetti-ristowebapp`**: rollback della matrice, `409` su integrità dei dati, nomi di
classi interne nel `detail` di prod.

### SQL injection: verificato sicuro

- Tutte le query sono derivate o `@Query` JPQL con `:param` (`UserRepository`, `UserAccessRepository`).
  Il testo di un'annotazione è costante per il compilatore: non ci si può concatenare un input.
- Nessun `EntityManager`, JDBC o query nativa in `src/main`. Il generato usa `createQuery` con testo
  fisso e parametri (`*WithBagRelationshipsImpl`).
- `Sort` dall'input: elenco ammesso in `UserResource` e `PublicUserResource`; nel generato Spring Data
  rifiuta le espressioni (`amount;drop` non raggiunge il database).
- Provati `' or 1=1 --` su activate e `' or '1'='1` su authorities: 400 e 404.

### XSS: un punto da correggere (S1)

- `alert.html:6`, `alert-error.html:6`: sicuri. `AlertService.addAlert` sanifica il messaggio, e Angular
  sanifica di nuovo il binding.
- Email Thymeleaf: solo `th:text` e `th:href`, nessun `th:utext`.
- `imageUrl` in `navbar.html`: Angular filtra l'URL; in prod la CSP ammette solo `'self'` e `data:`.
- File aperti dal browser (`data-utils.ts`): gli SVG si scaricano, non si aprono.
- CSP di prod: `script-src 'self'`, senza `unsafe-inline`. In dev è più larga: accettato.
- Token in `localStorage`/`sessionStorage`: un XSS potrebbe leggerlo. Rischio accettato: è il motivo per
  cui S1 e R9 contano. L'alternativa (cookie `HttpOnly`) richiede di riattivare il CSRF.

### CSRF: disattivato, e perché va bene

Un attacco CSRF funziona se il browser allega da solo le credenziali: un sito estraneo fa partire una
richiesta e il cookie di sessione viaggia con lei. Qui non ci sono cookie: il token lo aggiunge il nostro
JavaScript nell'header `Authorization` (`auth.interceptor.ts`), solo verso il nostro server, e un altro
sito non può leggerlo. Quindi `csrf.disable()` in `SecurityConfiguration` è corretto.

Resta corretto **finché**: nessun cookie o sessione autentica; il token non si accetta da cookie o
indirizzo; CORS elenca solo origini fidate (in prod è spento finché non si configura). Provato: cookie
con token → 401; `?access_token=` → 401; il login non imposta cookie; un form HTML verso l'API → 415. R8.4
e R10 fanno fallire la build se una condizione cambia. `allow-credentials: true` nel CORS di prod non ha
effetto senza cookie: accettato.

### Regola per "ogni metodo"

Ogni endpoint ha: accesso esplicito (matrice B7, automatico); corpo validato (R8.1, automatico);
parametri di percorso e query con un tipo che non sia testo libero oppure con `@Pattern`/`@Size`
(revisione); elenco ammesso per `Sort`/`Pageable` se aperto a non admin (revisione). I metodi interni
non ricevono input non validato e non costruiscono query da stringhe (R8.3, automatico).

## Stile dei Javadoc

- **Lingua: quella del file.** Italiano nel codice nostro, inglese nei file generati da JHipster e nello
  script di R5: è la regola già in `stile-codice`. Le note in italiano già presenti nei file generati
  (B9) restano. Scartato "tutto in italiano": le rigenerazioni riporterebbero comunque l'inglese.
- **Contenuto:** ciò che il nome non dice, cioè effetti, casi limite, perché. Se non c'è altro, una riga.
- **`@return`** dice anche quando è vuoto o `null`. **`@param`** dice vincoli e unità.
- **`@throws`** dice la condizione, non il tipo. Si documentano le eccezioni della firma e quelle lanciate
  nel metodo; quelle dei metodi chiamati solo se il chiamante deve gestirle.
- Il controllo non vede le eccezioni lanciate dentro una lambda (es. `UserService.registerUser`) né quelle
  rilanciate da un `catch`: le guarda il revisore.

## Fuori ambito

- Indirizzi API nel frontend, pagina API docs, TSDoc del frontend, Javadoc dei test e delle classi.
- I problemi già assegnati a B11 e al branch dei difetti.
- Cambi al modello dei token (cookie, refresh token).

## Criteri di accettazione

- **AC1** — `./mvnw -ntp checkstyle:check@regole-java` passa da 210 violazioni a 0, ed è eseguito sia da
  `verify` sia da un passo della CI.
- **AC2** — Dato un metodo di produzione senza Javadoc, o con un `@param`, `@return` o `@throws` mancante, o
  un nome qualificato non omonimo (anche in un'annotazione o in un test), allora il comando fallisce con
  file e riga. Prova negativa, un caso per tipo, riportata nella PR.
- **AC3** — I nomi qualificati rimasti sono solo omonimie: `Authority`, `DomainUserDetailsService` e
  `ExceptionTranslator`; in quest'ultimo col commento e il motivo.
- **AC4** — I commit dei soli Javadoc non cambiano il bytecode: le classi compilate con `-g:none` prima e
  dopo sono identiche.
- **AC5** — Dato un consumer creato con `create-app` e generate entità con DTO, service, paginazione,
  filtri, relazioni e immagini, quando si eseguono script e Prettier, allora `checkstyle:check@regole-java`
  e `verify` sono verdi senza interventi a mano.
- **AC6** — Rigenerate le stesse entità e rieseguiti script e Prettier, `git diff` è vuoto.
- **AC7** — Dato un valore con `<img src=x onerror=…>` in `translateValues`, allora l'elemento non ha
  `onerror`; `<strong>` e i link delle traduzioni restano.
- **AC8** — `POST /api/account/reset-password/finish` senza `key`, vuota o nulla risponde 400; così
  `change-password` senza `currentPassword` o `newPassword`.
- **AC9** — Con due utenti senza email, `POST /api/account` e `POST /api/admin/users` senza email non
  rispondono 500.
- **AC10** — `SecurityRulesTest` è verde nella base e nel consumer di AC5; ognuna delle quattro regole ha
  una prova negativa.
- **AC11** — `npm run lint` è verde e fallisce su un nuovo `[innerHTML]`, `innerHTML =` o
  `bypassSecurityTrustHtml`.
- **AC12** — Un token valido nel cookie riceve 401; la risposta al login non ha `Set-Cookie`.
- **AC13** — Agenti, skill e documenti contengono i testi di R6, R11 e R12.
- **AC14** (se D2 = A) — Una facciata `/api/v1/admin/**` senza `@PreAuthorize` risponde 401 ad anonimo, 403
  a `ROLE_USER`, 200 ad admin; un customizer può aprire un'area precisa; la matrice lo verifica.

## Impatti

| Area | Impatto | Riferimento |
|------|---------|-------------|
| API | 400 al posto di 500 in S3 e S4; con D2, `/api/v1/admin/**` diventa admin | `docs/convenzioni-api.md` §7 |
| Modello dati / JDL | nessuno | — |
| Sicurezza | S1–S4 corretti, quattro regole automatiche | `docs/sicurezza.md` §3, §8 |
| Frontend | direttiva `jhiTranslate`, regole ESLint | — |
| Starter AI/ML | solo Javadoc: nessuna release necessaria | — |
| Rigenerazione | dopo ogni `jhipster jdl` si esegue lo script (R5). A un aggiornamento di JHipster, Javadoc e import dei file di framework vanno riportati nel merge; la CI segnala quelli persi | `guida-entita-jdl.md` §3 |
| Consumer | vedi sotto | `create-app.md` §5 |

**ristoWebApp** (copia locale, senza entità): 145 violazioni, 144 in file della base, che arrivano già
corretti; una sua, `AdminApiAuthorizationConfiguration.adminApiRequiresAdmin`, da completare. I file Java
della base che ha modificato (`Constants`, `ApiAuthorizationMatrixIT`) non sono toccati da B12: nessun
conflitto Java atteso. Conflitto probabile, banale, in `stile-codice/SKILL.md`, dove ha aggiunto righe
alla stessa tabella. Le entità di F1, non presenti in questa copia, passano dallo script.

## Testi e chiavi i18n

Nessuna chiave nuova.

## Prove eseguite

Su copie nello scratchpad, mai nel repo.

- **Checkstyle**: nessun falso positivo su commenti, stringhe, costanti o campi. Un file di casi limite
  copre record, enum, interfacce, `X.class`, method reference, cast, lambda. I getter con logica in una
  sola riga passano come getter.
- **Generato** (4 entità con DTO, service, paginazione, filtri, relazioni e immagini): 68 violazioni,
  9 dopo lo script, tutte in `CacheConfiguration` e già presenti nella base, che B12 corregge. Il
  consumer compila; verdi `ApiAuthorizationMatrixIT` e i test delle quattro risorse generate.
- **Rigenerazione**: script e Prettier hanno riportato i file identici.
- **ArchUnit**: nella base falliscono solo i due `@RequestBody` di S3; nel consumer anche `/count` (S2),
  che lo script corregge.
- **ESLint**: segnala i tre punti esistenti e i casi di prova.
- Non provati: le eccezioni ESLint per i due template degli avvisi, `verify` completo con tutte le
  correzioni insieme, un vero `update-from-base` su ristoWebApp.

## Rischi e decisioni

- **Alternative scartate per i nomi qualificati**: espressione regolare (scambia le stringhe per codice);
  ArchUnit (legge il bytecode, dove tutti i nomi sono qualificati); PMD (dipendenza e configurazione nuove
  per una sola regola).
- **Javadoc che ripetono il nome**: nessuno strumento li riconosce, li guarda il revisore. È il rischio
  maggiore con 121 Javadoc da scrivere.
- **Lo script dipende dai template di JHipster**: se cambiano non riconosce il metodo e la CI lo segnala;
  non scrive testi sbagliati in silenzio. L'AC5 lo verifica a ogni aggiornamento.
- **Conflitti con lavori aperti**: il branch dei difetti tocca `ExceptionTranslator` ed `ErrorConstants`.
  Va unito prima di T4 e T8.

## Domande aperte

Tutte decise dall'utente il 2026-12-27: opzione **A** per D1, D2, D3 e D4.

- [x] **D1 — Codice generato dopo.**
  **A (consigliata)** script dopo la generazione, più il coder per ciò che resta. Provata: da 68 a 9
  violazioni, e la rigenerazione non perde nulla.
  **B** solo il coder a mano: i Javadoc si riscrivono a ogni rigenerazione.
  **C** escludere il generato: contraddice la scelta già fatta e lascia aperto `/count` (S2).
  **D** blueprint JHipster: stesso risultato, ma da adeguare a ogni versione del generatore.
- [x] **D2 — `/api/v1/admin/**` riservato agli admin nella base** (proposta dell'utente).
  **A (consigliata)** default in `SecurityConfiguration`, **dopo** i customizer e prima di
  `/api/v1/**`, con la regola gemella in `DEFAULT_RULES` della matrice. Una facciata dimenticata nasce
  chiusa, e B9b può aprire una singola area con un permesso (provato).
  **B** regola di framework prima dei customizer, in `FRAMEWORK_RULES`: più rigida, ma B9b non potrebbe
  aprire nessuna area.
  **C** customizer con priorità massima, come in ristoWebApp: stesso limite di B (provato).
  Con A la copia di ristoWebApp convive senza conflitti e resta più rigida; la toglierà quando adotta
  B9b. Un customizer troppo largo (`/api/v1/**` pubblico) aprirebbe anche admin, ma la matrice fallisce.
- [x] **D3 — Una PR o due.**
  **A (consigliata)** due: **B12a** strumenti, nomi qualificati, script, sicurezza, agenti; **B12b** i soli
  Javadoc, circa 190 correzioni in una quarantina di file, e l'attivazione del loro controllo. Così le
  modifiche al comportamento non si perdono fra i commenti e B12b si verifica con l'AC4.
  **B** una sola PR, con commit separati.
- [x] **D4 — Javadoc sui costruttori** (59 senza: 54 nella base, 5 nello starter).
  **A (consigliata)** non obbligatorio, ma controllato se c'è: quasi tutti ricevono solo i bean, e il
  Javadoc ripeterebbe i nomi.
  **B** obbligatorio: 59 in più, e altri a ogni entità generata.

## Allegato A — `checkstyle-java.xml`

Provato con Checkstyle 14.5.0 da riga di comando e dal plugin Maven. XPath corretto durante B12a: quello
della bozza non vedeva un nome qualificato subito sotto un commento o un Javadoc.

Dopo la revisione di B12b si aggiungono `MissingOverride` e `JavadocSenzaTesto`: un Javadoc vuoto, di soli
tag o con `{@inheritDoc}` su un metodo che non è un override passava il controllo.

```xml
<?xml version="1.0"?>
<!DOCTYPE module PUBLIC "-//Checkstyle//DTD Checkstyle Configuration 1.3//EN"
        "https://checkstyle.org/dtds/configuration_1_3.dtd">
<module name="Checker">
    <property name="charset" value="UTF-8"/>
    <property name="fileExtensions" value="java"/>
    <!-- Nei test non serve il Javadoc. -->
    <module name="SuppressionSingleFilter">
        <property name="files" value="[\\/]src[\\/]test[\\/]"/>
        <property name="checks" value="Javadoc|NonEmptyAtclause"/>
    </module>
    <module name="SuppressionSingleFilter">
        <property name="files" value="[\\/]src[\\/]test[\\/]"/>
        <property name="id" value="JavadocSenzaTesto"/>
    </module>
    <!-- Criteria generati da JHipster (opzione filter): sono solo accessori. -->
    <module name="SuppressionSingleFilter">
        <property name="files" value="[\\/]service[\\/]criteria[\\/]\w+Criteria\.java$"/>
        <property name="checks" value="MissingJavadocMethod"/>
    </module>
    <module name="TreeWalker">
        <module name="MissingJavadocMethod">
            <property name="scope" value="private"/>
            <property name="allowMissingPropertyJavadoc" value="true"/>
            <property name="allowedAnnotations" value="Override"/>
            <property name="tokens" value="METHOD_DEF, ANNOTATION_FIELD_DEF"/>
        </module>
        <!-- Setter fluenti (chiamano il setter e restituiscono this): sono setter. -->
        <module name="SuppressionXpathSingleFilter">
            <property name="checks" value="MissingJavadocMethod"/>
            <property name="query" value="//METHOD_DEF[PARAMETERS[count(PARAMETER_DEF)=1]][SLIST[count(*)=4][EXPR[METHOD_CALL/DOT[LITERAL_THIS]/IDENT[starts-with(@text,'set')] or ASSIGN/DOT[LITERAL_THIS]]][LITERAL_RETURN/EXPR/LITERAL_THIS]]/descendant-or-self::node()"/>
        </module>
        <module name="JavadocMethod">
            <property name="validateThrows" value="true"/>
        </module>
        <module name="NonEmptyAtclauseDescription"/>
        <module name="InvalidJavadocPosition"/>
        <!-- {@inheritDoc} vale come Javadoc solo su un override. -->
        <module name="MissingOverride"/>
        <!-- Un Javadoc vuoto o con i soli tag non dice cosa fa il metodo. -->
        <module name="MatchXpath">
            <property name="id" value="JavadocSenzaTesto"/>
            <property name="query" value="//BLOCK_COMMENT_BEGIN[COMMENT_CONTENT[matches(@text, '^\*(\\[nrt]|[\s*])*(@|$)')]]"/>
            <message key="matchxpath.match" value="Javadoc senza testo: scrivere cosa fa il metodo."/>
        </module>
        <module name="MatchXpath">
            <property name="id" value="NomeQualificato"/>
            <property name="query" value="//DOT[not(ancestor::IMPORT or ancestor::STATIC_IMPORT or ancestor::PACKAGE_DEF)][IDENT[last()][matches(@text, '^[A-Z]')]][DOT][not(DOT//*[not(self::DOT or self::IDENT or self::SINGLE_LINE_COMMENT or self::BLOCK_COMMENT_BEGIN or self::BLOCK_COMMENT_END or self::COMMENT_CONTENT)])][not(DOT//IDENT[matches(@text, '^[A-Z]')])][not(IDENT[last()]/@text = (//IMPORT/DOT/IDENT[last()]/@text, //CLASS_DEF/IDENT/@text, //INTERFACE_DEF/IDENT/@text, //RECORD_DEF/IDENT/@text, //ENUM_DEF/IDENT/@text, //ANNOTATION_DEF/IDENT/@text))]"/>
            <message key="matchxpath.match" value="Nome di classe qualificato: usare un import."/>
        </module>
        <!-- Omonimia con una classe dello stesso package: Checkstyle non la vede, si dichiara col motivo. -->
        <module name="SuppressWithNearbyCommentFilter">
            <property name="commentFormat" value="Nome qualificato: .{10,}"/>
            <property name="idFormat" value="NomeQualificato"/>
            <property name="influenceFormat" value="2"/>
        </module>
    </module>
</module>
```

Con D4 = B si aggiungono `CTOR_DEF, COMPACT_CTOR_DEF` ai `tokens`. In B12a (D3 = A) restano solo i moduli
`NomeQualificato` e `SuppressWithNearbyCommentFilter`; gli altri arrivano con B12b.

## Allegato B — Testi per agenti e skill

Le regole stanno in `stile-codice`, i comandi in `verifica`; gli agenti rimandano.

**`.claude/agents/coder.md`**, in *Prima di consegnare*, come primi punti:

```markdown
- Regole del codice (`stile-codice`): Javadoc completi, nessun nome di classe qualificato, sicurezza di
  ogni endpoint. Un controllo rosso si corregge nel codice: niente soppressioni o eccezioni nuove senza
  il via dell'utente.
- Dopo ogni `jhipster jdl` esegui `node tools/regole-java/completa-generato.mjs`, poi Prettier sui file
  cambiati; completa a mano ciò che Checkstyle segnala ancora.
```

**`.claude/agents/revisore.md`**, nuovo punto dopo *Stile*:

```markdown
3. **Ciò che gli strumenti non vedono**: Javadoc che ripetono il nome o non dicono quando si lancia
   l'eccezione (anche dentro una lambda); `String` di percorso o query senza vincoli; `Sort`/`Pageable`
   senza elenco ammesso su un endpoint aperto a non admin; soppressioni ed eccezioni nuove, che senza un
   motivo valido sono un problema **importante**.
```

**`.claude/skills/stile-codice/java.md`**, nuova sezione dopo *Struttura e layering*:

```markdown
## Javadoc, import, sicurezza dei metodi (B12)

- **Javadoc** su ogni metodo di produzione, privati compresi, con `@param`, `@return`, `@throws`. Esclusi
  getter, setter (anche fluenti), override e costruttori. Lingua del file: italiano nel nostro, inglese
  nel generato.
- Scrivi ciò che il nome non dice: effetti, casi limite, perché. `@return` dice quando è vuoto; `@throws`
  dice la condizione. No: `@param key the key`. Sì: `@param key la chiave ricevuta per email, valida 24 ore`.
- **Import, mai nomi qualificati**, anche nelle annotazioni e nei test. Unica eccezione l'omonimia; se
  l'omonima è nello stesso package, commento `// Nome qualificato: <motivo>` sopra la riga.
- **Endpoint**: accesso esplicito (sotto, *Bean, filtri, sicurezza*); `@Valid` su ogni `@RequestBody`;
  `String` di percorso o query con `@Pattern` o `@Size`; `Sort`/`Pageable` con elenco ammesso se aperto a
  non admin (esempio: `UserResource.onlyContainsAllowedProperties`).
- Un metodo derivato di Spring Data con argomento `null` cerca `is null`: controlla il valore prima.
- Niente cookie né sessione: l'app non usa la protezione CSRF proprio perché non ne ha
  (`docs/sicurezza.md` §3.3).
```

**`.claude/skills/stile-codice/frontend.md`**, nuova sezione prima di *Errori HTTP*:

```markdown
## Sicurezza (B12)

- Dati nei template solo con `{{ }}` o binding. Vietati da ESLint `innerHTML`, `outerHTML`, `srcdoc`,
  `insertAdjacentHTML`, `document.write` e `bypassSecurityTrust*`; HTML inevitabile solo dopo
  `DomSanitizer.sanitize(SecurityContext.HTML, …)`.
- Il token viaggia solo nell'header `Authorization` (`auth.interceptor.ts`): mai in un indirizzo o cookie.
```

**`.claude/skills/verifica/SKILL.md`**, riga nella tabella dopo *Backend, nohttp*, più i due punti nel gate:

```markdown
| Regole Java | `./mvnw -ntp checkstyle:check@regole-java` | Javadoc incompleti e nomi qualificati, starter e test compresi (B12). Gira anche in `verify` |
```

```markdown
- [ ] `SecurityRulesTest` verde: corpi validati, `@PreAuthorize` su tutti gli endpoint del controller o su
      nessuno, niente SQL grezzo, niente cookie (B12).
- [ ] Endpoint con `Sort`/`Pageable` aperto a non admin: elenco ammesso delle proprietà.
```
