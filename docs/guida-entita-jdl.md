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

Crea un file, es. `entities.jdl` (separato da `app.jdl`, che descrive l'applicazione):

```jdl
entity Customer {
  firstName String required
  lastName String required
  email String
}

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
Angular e i test.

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

**Accesso (B7).** L'endpoint generato `/api/<entità>` nasce **riservato a `ROLE_ADMIN`** per tutti i
metodi, e così la sua pagina Angular e la voce nel menu *Entities*: non serve fare nulla perché
un'entità nuova sia chiusa. Per aprirla (es. letture a `ROLE_USER`) si dichiara un bean
`ApiAuthorizationCustomizer`, senza modificare il generato né `SecurityConfiguration`; regole ed
esempio in [`convenzioni-api.md`](convenzioni-api.md) §7. Una pagina generata da mostrare ai non
admin va esposta con una rotta propria, fuori dal ramo delle entità di `app.routes.ts`.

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
- Il test della matrice degli accessi (`ApiAuthorizationMatrixIT` o la sottoclasse del consumer di
  `AbstractApiAuthorizationMatrixIT`) copre da solo il nuovo `/api/<entità>` come admin-only. Se un
  customizer lo apre, dichiara l'apertura in `exceptions()` della sottoclasse
  ([`convenzioni-api.md`](convenzioni-api.md) §7).
- Aggiorna la documentazione se l'entità introduce convenzioni nuove.

> Limite noto su questa macchina: i test JHipster usano **Testcontainers** (Docker) e potrebbero non
> girare in locale; dichiararlo onestamente nella PR (vedi log Fase 0/0b).
