# Stile backend (Java 21, Spring Boot 4, JHipster 9)

## Struttura e layering

- Pacchetti: `com.basewebapp.{config, domain, repository, security, service(.dto, .mapper),
  web.rest(.api, .errors, .vm), web.filter, management, aop}`.
- Il layering è **verificato da ArchUnit** (`TechnicalStructureTest`): `web` è usato solo da
  `config`; `service` solo da `web` e `config`; `security` da `config`, `service`, `web`; `config` da
  nessuno. Uniche eccezioni: `Constants` e `ApplicationProperties` — **ma non le sue classi annidate**
  (lezione di B2b: un filtro in `web` non può dipendere da `ApplicationProperties.Security.X`).
- API di dominio: controller scritti a mano in `web.rest.api`, annotati `@ApiV1` con path
  **relativo** (`@RequestMapping("/invoices")` → `/api/v1/invoices`). I controller generati restano su
  `/api`. Dettagli: `docs/convenzioni-api.md` §1.1.

## Javadoc, import, sicurezza dei metodi (B12)

- **Javadoc** su ogni metodo di produzione, privati compresi, con `@param`, `@return`, `@throws`. Esclusi
  getter, setter (anche fluenti), override e costruttori. Lingua del file: italiano nel nostro, inglese
  nel generato. Li controlla Checkstyle (`checkstyle-java.xml`), che verifica anche il Javadoc di un
  costruttore, se c'è. Non vede se il testo è vero e utile, né le eccezioni lanciate in una lambda o in un
  metodo chiamato: quelle le guarda il revisore.
- Scrivi ciò che il nome non dice: effetti, casi limite, perché. `@return` dice quando è vuoto; `@throws`
  dice la condizione. No: `@param key the key`. Sì: `@param key la chiave ricevuta per email, valida 24 ore`.
- **Import, mai nomi qualificati**, anche nelle annotazioni e nei test (controllato da Checkstyle,
  `checkstyle-java.xml`). Unica eccezione l'omonimia; se l'omonima è nello stesso package, commento
  `// Nome qualificato: <motivo>` sopra la riga.
- **Endpoint**: accesso esplicito (sotto, *Bean, filtri, sicurezza*); `@Valid` su ogni `@RequestBody`;
  `String` di percorso o query con `@Pattern` o `@Size`; `Sort`/`Pageable` con elenco ammesso se aperto a
  non admin (esempio: `UserResource.onlyContainsAllowedProperties`).
- Un metodo derivato di Spring Data con argomento `null` cerca `is null`: controlla il valore prima.
- Niente cookie né sessione: l'app non usa la protezione CSRF proprio perché non ne ha
  (`docs/sicurezza.md` §3.3).
- `SecurityRulesTest` (ArchUnit) verifica corpi validati, `@PreAuthorize` coerente, niente SQL grezzo,
  niente cookie; il resto lo guarda la revisione.

## Configurazione

- Proprietà nostre in `ApplicationProperties` (prefisso `application.`) come classi statiche annidate,
  inserite **sopra i needle** di JHipster (`// jhipster-needle-application-properties-property...`).
- Default nel codice; in `application-prod.yml` override via env (`${LOGIN_RATE_LIMIT_WINDOW:5m}`);
  in `application.yml` un blocco commentato che documenta le chiavi. Durate come `Duration`.
- **Mappe nelle `@ConfigurationProperties` partono vuote**: Spring Boot *fonde* la configurazione
  nelle mappe già popolate, quindi un default lì dentro non è sovrascrivibile (lezione di B3). Il
  default va applicato nel codice che legge la mappa.

## Bean, filtri, sicurezza

- Un solo costruttore per l'injection. Se ne serve un secondo (es. `Clock` iniettabile nei test),
  quello usato da Spring va annotato `@Autowired` (lezione di B2b: senza, l'app non parte).
- I filtri della security chain si istanziano in `SecurityConfiguration` e **non** si dichiarano
  `@Component`/`@Bean`: verrebbero registrati due volte come filtri servlet.
- Ogni nuovo collaboratore di `SecurityConfiguration` va aggiunto anche all'elenco dei contesti a
  fette, `SecurityConfigurationSlice` (test, `com.basewebapp.config`), che è condiviso da
  `@AuthenticationIntegrationTest` e da `ForwardedHeadersIT` (lezione di B2c1: 9 IT rotti).
- Ogni endpoint nuovo ha un controllo d'accesso esplicito (B7): default `ROLE_ADMIN` su `/api/**`
  (CRUD generati compresi) e su `/api/v1/admin/**` (B12), autenticato sul resto di `/api/v1/**`; aperture con un bean
  `ApiAuthorizationCustomizer`, regole fini con `@PreAuthorize`. Ogni apertura va dichiarata fra le
  eccezioni del test della matrice (`AbstractApiAuthorizationMatrixIT`). `SecurityConfiguration` si
  tocca solo per le regole di framework.
- Ogni entità del JDL ha `@EntityAuthority(ROLE_ADMIN)` (B7, controllato da `JdlEntityAuthorityTest`):
  senza, `<Entità>ResourceIT` generato gira come `ROLE_USER` e riceve `403`. Per aprirne le letture
  servono `@EntityReadAuthority(<ruolo>)` nel JDL **e** un `ApiAuthorizationCustomizer`
  (`docs/guida-entita-jdl.md` §4).
- Niente query native o concatenate: Spring Data o parametri `:param`.

## Errori

- Formato RFC 7807 (`application/problem+json`). Tipi nostri in `ErrorConstants`
  (`PROBLEM_BASE_URL + "/<tipo>"`); le chiavi `error.*` le traduce il client Angular.
- Messaggi e `detail` in inglese, senza dettagli interni.

## Log

- Messaggi in inglese, segnaposto `{}`, mai concatenazione.
- **Mai** token, key, password, email o altri PII nel messaggio (lezione di B3b: `UserService`
  stampava le reset key).
- La log injection è già neutralizzata da `CRLFLogConverter` (`%crlf(%m)` in `logback-spring.xml`):
  non serve sanitizzare a mano i call site.

## Codice "moderno"

- Verificato da modernizer in `verify`: `Optional` mai con `get()` → `orElseThrow()`, `orElse(...)`,
  `map`, `ifPresentOrElse`. Gli altri avvisi di modernizer valgono come errori.
- Convenzione del codice nostro (non verificata da strumenti): record per i valori immutabili, con
  `List.copyOf`/`Map.copyOf` nei costruttori compatti (esempi nello starter: `InferenceRequest`,
  `InferenceResponse`).

## Test

- Unit: `*Test`, eseguiti da surefire, **senza contesto Spring** quando possibile, AssertJ. Tempo e
  orologi iniettati (`Clock`) per rendere deterministici i test sulle finestre temporali.
- Integrazione: `*IT` con `@IntegrationTest` (Testcontainers + PostgreSQL): girano in CI e **non** in
  locale senza Docker. I contesti a fette (`@AuthenticationIntegrationTest`) invece girano anche qui.
- Ogni regola di business nuova ha almeno un test unitario; ogni endpoint nuovo almeno un IT.

## Starter AI/ML (`starters/ai-ml-integration-starter/`)

- Progetto Maven indipendente, pacchetto `com.basewebapp.platform.ai`, build con
  `./mvnw -f starters/ai-ml-integration-starter/pom.xml`.
- Auto-configuration registrata in `META-INF/spring/...AutoConfiguration.imports`; ogni bean con
  `@ConditionalOnMissingBean` per lasciarlo sostituibile.
