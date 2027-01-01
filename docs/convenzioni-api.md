# Convenzioni API — piattaforma base

> Contratto stabile dell'API offerta dalla piattaforma ai client (web, mobile, integrazioni).
> Prodotto nello step **B1** ([`sviluppo-autonomo.md`](sviluppo-autonomo.md) §2). La maggior parte di
> queste convenzioni è fornita nativamente da JHipster; qui le fissiamo come **contratto** e
> documentiamo le poche aggiunte custom (versioning, CORS prod).

---

## 1. Versioning dell'API di dominio — `/api/v1`

**Regola:** l'API di **dominio** (business) vive sotto il prefisso stabile **`/api/v1`**. Gli
endpoint di **framework** generati da JHipster (autenticazione, account, gestione utenti, admin,
`/management`) restano su `/api` e `/management` e **non** sono versionati: non fanno parte del
contratto di dominio.

```
GET /api/authenticate        ← framework JHipster (invariato)
GET /api/account             ← framework JHipster (invariato)
GET /api/admin/users         ← framework JHipster (invariato)
GET /api/v1/version          ← dominio (versionato)
GET /api/v1/<entità>         ← dominio (versionato)
```

### 1.1 Come si espone un controller sotto `/api/v1`

Approccio **additivo**: nessuna modifica al codice generato, nessun impatto sul client Angular
generato. Un controller di dominio:

1. si annota con [`@ApiV1`](../src/main/java/com/basewebapp/web/rest/api/ApiV1.java) (è già un
   `@RestController`: non serve aggiungerlo);
2. dichiara un `@RequestMapping` **relativo**, senza ripetere `/api/v1`.

```java
package com.basewebapp.web.rest.api;

@ApiV1
@RequestMapping("/invoices")
public class InvoiceResource {

    @GetMapping
    public List<InvoiceDTO> getAll() { ... }   // → GET /api/v1/invoices
}
```

Il prefisso `/api/v1` è aggiunto in modo trasparente da
[`ApiVersioningConfiguration`](../src/main/java/com/basewebapp/config/ApiVersioningConfiguration.java)
(`PathMatchConfigurer.addPathPrefix` su `HandlerTypePredicate.forAnnotation(ApiV1.class)`).

**Endpoint di riferimento:**
[`VersionResource`](../src/main/java/com/basewebapp/web/rest/api/VersionResource.java) espone
`GET /api/v1/version` (pubblico) e funge da template. Il meccanismo è coperto dallo slice test
[`VersionResourceTest`](../src/test/java/com/basewebapp/web/rest/api/VersionResourceTest.java).

### 1.2 Entità generate da JHipster

I controller CRUD **generati** da JHipster via JDL nascono su `/api/<entità>` in
`com.basewebapp.web.rest` (non annotati `@ApiV1`). Per portarli sotto il contratto di dominio
`/api/v1` senza editarli a mano, la strategia consigliata è esporre l'API pubblica di dominio con
controller/facciate **scritti a mano** in `com.basewebapp.web.rest.api` annotati `@ApiV1`, che
riusano service/DTO generati. Vedi [`guida-entita-jdl.md`](guida-entita-jdl.md) §4.

**Accesso (B7).** Dallo step B7 `SecurityConfiguration` riserva i CRUD generati a `ROLE_ADMIN` con il
default `/api/** → hasAuthority(ADMIN)`, per tutti i metodi HTTP, letture comprese, senza toccare il
generato; le pagine Angular delle entità e il menu *Entities* sono a loro volta riservati agli admin.
In più ogni entità del JDL si annota `@EntityAuthority(ROLE_ADMIN)`: JHipster genera allora anche
il `@PreAuthorize` admin sul controller e `<Entità>ResourceIT` autenticato come admin, che altrimenti
riceverebbe `403` ([`guida-entita-jdl.md`](guida-entita-jdl.md) §2). Le letture per gli utenti o per
il pubblico passano da facciate `/api/v1` con DTO curati; se serve aprire un CRUD generato servono un
`ApiAuthorizationCustomizer` e `@EntityReadAuthority` (§7).

### 1.3 Evoluzione a `/api/v2`

Quando servirà una rottura di contratto: si introduce una seconda annotazione/config analoga per
`/api/v2`, tenendo `/api/v1` in parallelo per i client esistenti. Nessuna rottura "big-bang".

---

## 2. Formato degli errori — RFC 7807 (Problem Details)

Fornito da JHipster ([`ExceptionTranslator`](../src/main/java/com/basewebapp/web/rest/errors/ExceptionTranslator.java)).
Gli errori sono `application/problem+json`:

```json
{
  "type": "https://www.jhipster.tech/problem/constraint-violation",
  "title": "Method argument not valid",
  "status": 400,
  "path": "/api/v1/invoices",
  "fieldErrors": [{ "objectName": "invoice", "field": "amount", "message": "must not be null" }]
}
```

- Errori di business custom: estendere `BadRequestAlertException` (o lanciare una sottoclasse di
  `AbstractThrowableProblem`) con `type`/`title`/`status` coerenti.
- Non esporre stacktrace o dettagli interni in prod: dal `500` in su il `detail` è sempre generico (B11), sotto il `500` lo
  diventa se il messaggio contiene nomi di classi. Il messaggio vero è nel log: ogni risposta dal `500` in su scrive una
  riga `ERROR` con l'eccezione, anche in prod (il `503` della security chain solo il messaggio, senza stack trace).
- Un `5xx` con un testo voluto per il client: in prod il testo resta solo se l'eccezione è una `ErrorResponseException` il cui
  corpo è un `ProblemDetailWithCause` con il `detail`. Il motivo di una `ResponseStatusException` non arriva al client.
- **`401 Unauthorized`** della security chain (token assente, scaduto, o di un utente disattivato o
  cancellato): header `WWW-Authenticate` e corpo problem+json. **`503`** se ruoli e stato dell'utente non
  sono leggibili: errore temporaneo, il token non va cancellato (B9, [`sicurezza.md`](sicurezza.md) §4.2).
- **`403 Forbidden`**: corpo problem+json anche quando a rifiutare è la security chain (B9).
- **`409 Conflict`** (type `.../problem/last-admin`, `message` `error.lastAdmin`): la modifica toglierebbe
  l'ultimo amministratore attivo (B9). Con `message` `error.dataIntegrity`: il database rifiuta la
  modifica (record ancora riferito da altri, valore duplicato, colonna obbligatoria vuota). Il testo è
  generico e il `detail` non cita tabelle o vincoli in nessun profilo: se serve un messaggio preciso, il
  servizio controlla prima e lancia un errore proprio. Con `message` `error.concurrencyFailure`: un altro
  utente ha modificato gli stessi dati, anche quando il conflitto è solo la causa dell'errore ricevuto (B11).
- **Ruoli** (type `.../problem/role-rejected`, B9b): i dati per il messaggio sono in `params`.

  | Stato | `message` | `params` | Quando |
  |-------|-----------|----------|--------|
  | 404 | `error.roleNotFound` | — | `PUT` o `DELETE` di un ruolo che non esiste |
  | 409 | `error.roleSystem` | — | modifica di `ROLE_ADMIN` o `ROLE_USER` |
  | 409 | `error.roleNameExists` | — | nome già usato |
  | 409 | `error.roleCascadeNotConfirmed` | `roles`: nomi | altri ruoli perderebbero dei permessi: ripetere con `confirmCascade` |
  | 409 | `error.roleHasChildren` | `roles`: nomi | eliminazione di un ruolo che ne ha altri sotto |
  | 409 | `error.roleAssigned` | `count` | eliminazione di un ruolo assegnato: ripetere con `?removeFromUsers=true` |
  | 422 | `error.roleAdministratorNotConfirmed` | — | ruolo senza padre: ripetere con `confirmAdministrator` |
  | 422 | `error.roleParentNotFound` | — | il padre non esiste o è `ROLE_USER` |
  | 422 | `error.roleCycle` | — | il padre è il ruolo stesso o uno che gli sta sotto |
  | 422 | `error.rolePermissionUnknown` | `permissions`: codici | permesso che non è nel catalogo |
  | 422 | `error.rolePermissionNotInParent` | `permissions`: codici | permesso che il padre non ha |
  | 422 | `error.roleNotFound` | — | `POST` o `PUT /api/admin/users` con un ruolo che non esiste |
  | 403 | `error.roleNotAssignable` | — | `/api/v1/managed-users`: un ruolo non sta sotto i propri, o non esiste |
  | 403 | `error.rolesNotTogether` | — | `/api/v1/managed-users`: i ruoli stanno sotto ruoli propri diversi |

  In più `error.lastAdmin` e, con una `version` vecchia o assente, `error.concurrencyFailure` (entrambi `409`).
- **Accesso con un provider esterno** (type `.../problem/external-login`, B13; `/api/v1/external-login` e
  `/api/v1/external-identities`, [`sicurezza.md`](sicurezza.md) §4.5):

  | Stato | `message` | Quando |
  |-------|-----------|--------|
  | 404 | `error.http.404` | provider sconosciuto o spento |
  | 400 | `error.externalLoginExpired` | cookie assente, tentativo sconosciuto, scaduto, già usato o avviato da un altro utente |
  | 400 | `error.externalLoginCancelled` | la persona ha annullato dal provider |
  | 400 | `error.externalLoginFailed` | il provider non risponde o la sua risposta non è valida |
  | 403 | `error.externalLoginNotAllowed` | identità non collegata, utente disattivato o amministratore, email non utilizzabile: la risposta non dice quale |
  | 409 | `error.externalIdentityInUse` | l'account è già collegato a un altro utente |
  | 409 | `error.externalIdentityAlreadyLinked` | l'utente ha già un account di quel provider |
  | 403 | `error.externalIdentityAdministrator` | un amministratore prova a collegare |

  Gli endpoint pubblici non rispondono mai `401`, che farebbe uscire l'utente. Una password sbagliata dà il `400` di tipo
  `.../problem/invalid-password`.
- **`429 Too Many Requests`**: restituito dal rate limit sui tentativi di autenticazione, da quello su registrazione, reset,
  cambio password (B11), creazione delegata degli utenti (`POST /api/v1/managed-users`, B9c) e collegamento di un account esterno (B13), e da
  quello sugli avvii dell'accesso esterno (B13), con type `.../problem/too-many-requests`, `message` `error.http.429` e header **`Retry-After`** in secondi. I client — web e
  nativi — devono trattarlo come errore temporaneo: messaggio dedicato e **nessun** ritentativo
  prima di `Retry-After`. Vedi [`sicurezza.md`](sicurezza.md) §4.1.

---

## 3. Paginazione e ordinamento

Convenzione JHipster (Spring Data `Pageable`):

- Query param: `?page=0&size=20&sort=createdDate,desc` (ripetibile per più campi).
- Risposta: header **`X-Total-Count`** (totale elementi) e header **`Link`** (RFC 5988:
  `first`/`prev`/`next`/`last`), generati da `PaginationUtil`.
- `X-Total-Count` e `Link` sono tra gli `exposed-headers` CORS (vedi §4), quindi leggibili dai
  client browser/mobile cross-origin.
- Sort su un campo inesistente: **400** ovunque. Le risorse generate degli utenti (`/api/admin/users`,
  `/api/users`) confrontano i campi con un elenco ammesso e rispondono senza corpo; un `Pageable` passato così
  com'è a un repository, come nei CRUD generati, dà un problem+json con detail `Invalid sort property` (B11, prima
  era un 500). Nel log resta una riga `WARN` senza la query; l'eccezione completa si vede con il livello `DEBUG`.
- Pagina troppo lontana (`page` × `size` oltre 2147483647, il massimo di JPA): **400** su tutte le liste con un `Pageable`,
  con detail `Page out of range` (B9c, `PaginationConfiguration`; prima era un 500). Una pagina solo oltre l'ultima resta
  `200`, vuota.

---

## 4. CORS per client nativi / mobile

JHipster filtra il CORS via `jhipster.cors.*` ([`WebConfigurer.corsFilter`](../src/main/java/com/basewebapp/config/WebConfigurer.java)),
applicato a `/api/**` (quindi anche `/api/v1/**`), `/management/**`, `/v3/api-docs`, `/swagger-ui/**`.

- **dev** (`application-dev.yml`): già abilitato per `localhost:4200` (Angular) e `localhost:8100`
  (Ionic).
- **prod** (`application-prod.yml`): **disabilitato di default**, abilitabile senza rebuild via
  variabili d'ambiente (il filtro si attiva solo con origini non vuote):

  ```bash
  export CORS_ALLOWED_ORIGINS="https://app.example.com,capacitor://localhost,ionic://localhost"
  # oppure, per pattern:
  export CORS_ALLOWED_ORIGIN_PATTERNS="https://*.example.com"
  ```

  Metodi, header consentiti ed esposti (incl. `Authorization`, `Link`, `X-Total-Count`) e
  `allow-credentials` sono già impostati nel blocco `jhipster.cors` di `application-prod.yml`.

> Client nativi (Capacitor/Ionic) usano spesso origini `capacitor://localhost` / `ionic://localhost`
> / `http://localhost` — aggiungerle a `CORS_ALLOWED_ORIGINS` quando necessario.

---

## 5. OpenAPI — spec scaricabile e codegen client

La piattaforma espone la spec OpenAPI (springdoc) per generare client tipizzati (web/mobile).

### 5.1 Abilitare e scaricare la spec

La spec è attiva col profilo **`api-docs`** ed è protetta (ADMIN) — non è esposta pubblicamente.

```bash
# 1) avvia col profilo api-docs (in aggiunta a dev o prod)
SPRING_PROFILES_ACTIVE=dev,api-docs ./mvnw spring-boot:run

# 2) autentica come admin e ottieni il token
TOKEN=$(curl -s -X POST http://localhost:8080/api/authenticate \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin"}' | sed 's/.*"id_token":"\([^"]*\)".*/\1/')

# 3) scarica la spec dell'API applicativa (default-include-pattern: /api/**)
curl -s -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/v3/api-docs > openapi.json

# (facoltativo) spec degli endpoint di management
curl -s -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/v3/api-docs/management > openapi-management.json
```

Swagger UI interattiva: `http://localhost:8080/swagger-ui/index.html`.

### 5.2 Generare un client

```bash
# esempio: client TypeScript-Angular con openapi-generator
npx @openapitools/openapi-generator-cli generate \
  -i openapi.json -g typescript-angular -o ./generated-client
```

> La spec include l'API di dominio `/api/v1/**` (pattern `default-include-pattern: /api/**`).

---

## 6. Checklist per un nuovo endpoint di dominio

- [ ] Controller in `com.basewebapp.web.rest.api`, annotato `@ApiV1`, `@RequestMapping` relativo.
- [ ] DTO in/out (non esporre entità JPA direttamente).
- [ ] Errori via Problem Details (§2).
- [ ] Input validato: `@Valid` sul corpo, `@Pattern` o `@Size` sulle `String` di percorso e query.
- [ ] Liste paginate con `Pageable` + `PaginationUtil` (§3); se l'endpoint è aperto a non admin, elenco
      ammesso delle proprietà di ordinamento ([`sicurezza.md`](sicurezza.md) §3.1).
- [ ] Accesso esplicito: il default di `/api/v1/**` è "autenticato", quello di
      `/api/v1/admin/**` è `ROLE_ADMIN`; regole più fini con
      `@PreAuthorize` sul metodo, aperture (pubblico, un ruolo) con un bean
      `ApiAuthorizationCustomizer` del consumer (§7), **non** modificando `SecurityConfiguration`.
- [ ] Ogni endpoint con accesso diverso dal default (aperto con un customizer o chiuso con
      `@PreAuthorize`) è dichiarato fra le eccezioni del test della matrice degli accessi
      (sottoclasse di `AbstractApiAuthorizationMatrixIT`, §7), altrimenti la CI fallisce.
- [ ] Documentazione OpenAPI tramite annotazioni springdoc dove utile.

---

## 7. Sicurezza (postura attuale)

Sintesi verificata sulla base (2026-10-04); la review sistematica e l'hardening sono lo step **B2**
([`piattaforma-base.md`](piattaforma-base.md) §4.1), con un gate ricorrente nella Definition of Done.

- **SQL injection:** accesso dati solo via Spring Data JPA parametrizzato; **vietate** query
  native/concatenate non parametrizzate (usare `@Param`/binding).
- **CSRF:** disabilitato **perché** l'auth è JWT stateless con token in header `Authorization`
  (non cookie). Se si introduce auth via cookie, **riattivare** il CSRF.
- **XSS:** API JSON + auto-escaping Angular + CSP. Evitare `innerHTML`/`bypassSecurityTrust` su input
  utente. Irrigidimento CSP/HSTS in prod → step B2.
- **Ruoli (B9):** letti dal database a ogni richiesta (cache di 60 secondi svuotata alle modifiche), non
  dal token: vedi [`sicurezza.md`](sicurezza.md) §4.2.
- **Access control (B7):** le regole di `SecurityConfiguration`, in ordine (vince la prima che
  corrisponde):
  1. risorse statiche ed endpoint pubblici di framework (`/api/authenticate`, `/api/register`,
     `/api/activate`, reset password) → `permitAll`;
  2. `/api/admin/**` → `ROLE_ADMIN`; `/api/account/**` → autenticato; `GET /api/users` → `ROLE_ADMIN`;
     `/api/v1/roles/**` e `/api/v1/permissions/**` → `ROLE_ADMIN` (B9b);
     `/api/v1/managed-users/**` → permesso `users.manage` (B9c, [`sicurezza.md`](sicurezza.md) §4.4);
     `/v3/api-docs/**` → `ROLE_ADMIN`; `/management/health`, `/management/health/**`,
     `/management/info` → `permitAll`; `/management/**` → `ROLE_ADMIN`;
  3. regole dei bean `ApiAuthorizationCustomizer` del consumer, in ordine `@Order` (esempio con i permessi:
     [`guida-permessi-ruoli.md`](guida-permessi-ruoli.md) §2);
  4. `GET /api/v1/version` → `permitAll`; `/api/v1/admin/**` → `ROLE_ADMIN` (B12);
     `/api/v1/**` → autenticato;
  5. `/api/**` → `ROLE_ADMIN` (i CRUD generati, §1.2).

  Il consumer apre quello che serve con un bean, senza modificare `SecurityConfiguration` né il
  generato:

  ```java
  @Bean
  @Order(10)
  ApiAuthorizationCustomizer publicSiteRules() {
      return authz -> authz
          .requestMatchers(HttpMethod.GET, "/api/v1/public/**").permitAll()
          .requestMatchers(HttpMethod.GET, "/api/menu-items/**").hasAuthority(AuthoritiesConstants.USER);
  }
  ```

  Le regole del consumer non scavalcano quelle di framework (punti 1–2: vengono prima), quindi non
  possono aprire `/api/admin/**`, l'actuator né la documentazione OpenAPI. Un customizer
  non deve chiamare `anyRequest()`: l'avvio fallisce. `hasAuthority(USER)` vale anche per gli admin
  solo perché l'utente admin ha anche `ROLE_USER` (dati iniziali di JHipster); in caso contrario
  usare `hasAnyAuthority(USER, ADMIN)`. Regole fini sul singolo metodo: `@PreAuthorize`.

  **Area admin dell'API di dominio (B12).** Una facciata sotto `/api/v1/admin/**` nasce chiusa anche
  senza `@PreAuthorize`. È un default, valutato dopo i customizer: un consumer può aprire una singola
  area (es. `/api/v1/admin/orders/**` a un altro ruolo). Un customizer troppo largo, come `/api/v1/**`,
  aprirebbe anche questa: il test della matrice fallisce.

  **Permessi (B9b).** Un'area si apre a chi ha un permesso con `hasAuthority("invoices.read")` nel customizer, dopo averlo
  dichiarato in un `PermissionContributor`. Vale per le facciate `/api/v1`, area `/api/v1/admin/**` compresa;
  i CRUD generati restano degli amministratori, che hanno sempre tutti i permessi. Regole in [`sicurezza.md`](sicurezza.md) §4.3.

  **Entità generate.** Ogni entità del JDL porta `@EntityAuthority(ROLE_ADMIN)`, quindi il suo
  controller ha anche un `@PreAuthorize` admin: per aprirne le letture servono il customizer **e**
  `@EntityReadAuthority(<ruolo>)` nel JDL ([`guida-entita-jdl.md`](guida-entita-jdl.md) §2 e §4).

  **Test della matrice.** `AbstractApiAuthorizationMatrixIT` (test, `com.basewebapp.security`) legge
  tutti gli endpoint registrati sotto `/api/**` e li chiama come anonimo, `ROLE_USER` e `ROLE_ADMIN`:
  l'esito atteso viene dalle stesse regole, più le eccezioni che la sottoclasse dichiara in
  `exceptions()`. Nella base la sottoclasse è `ApiAuthorizationMatrixIT`; il consumer ne scrive una
  con le sole aperture dei suoi customizer. Un'apertura per permesso si dichiara con
  `AccessRule.withPermission(HttpMethod.GET, "/api/v1/invoices/**", "invoices.read")`: la matrice prova un utente che ha solo
  quel permesso e uno che ha tutti gli altri. La transazione con rollback è nella classe astratta: le
  chiamate come admin sono vere, `DELETE` compresi, e non devono lasciare modifiche nel database. Un endpoint aperto e non dichiarato fa fallire il test con
  metodo e percorso.
