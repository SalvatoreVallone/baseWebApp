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
```

Genera/aggiorna: `domain/`, `repository/`, `service/` (+`dto`,`mapper`), `web/rest/`, un
**nuovo** changelog Liquibase in `src/main/resources/config/liquibase/changelog/`, le pagine
Angular e i test. Le annotazioni del JDL (`@EntityAuthority`, §2) finiscono in
`.jhipster/<Entità>.json` e valgono anche nelle rigenerazioni successive.

> **Vincolo Liquibase — append-only.** Ogni `jhipster jdl` aggiunge **nuovi** changelog con
> timestamp; non modificare né cancellare changelog già applicati. Per cambiare un'entità esistente
> si rigenera: JHipster crea un changelog incrementale. Non riscrivere la storia dello schema.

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
./mvnw -DskipTests compile          # backend compila
./npmw run build                    # frontend builda (se toccato)
./mvnw test                         # test backend (richiedono DB/Testcontainers)
```

- Verifica che i nuovi changelog Liquibase siano **append** e applichino puliti su un DB vuoto.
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
