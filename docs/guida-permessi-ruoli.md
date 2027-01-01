# Guida — dichiarare permessi e ruoli iniziali

> Come una webapp dà ai collaboratori solo ciò che serve (step **B9b**). Il **codice** dichiara i permessi, l'**amministratore**
> crea i ruoli dalla pagina _Amministrazione → Ruoli_ e li assegna dalla _Gestione utenti_. Regole e motivi:
> [`sicurezza.md`](sicurezza.md) §4.3; API ed errori: [`convenzioni-api.md`](convenzioni-api.md) §2 e §7.

---

## 1. In breve

| Passo                                  | Dove                                                          | Se manca                                                   |
| -------------------------------------- | ------------------------------------------------------------- | ---------------------------------------------------------- |
| 1. Dichiarare i permessi               | bean `PermissionContributor`                                  | il permesso non esiste e non si può assegnare              |
| 2. Proteggere le funzioni              | `ApiAuthorizationCustomizer`, più `@PreAuthorize` se si vuole | il permesso si assegna, ma **non protegge nulla**          |
| 3. Scrivere nome e descrizione         | `src/main/webapp/i18n/<lingua>/`                              | la pagina mostra il codice, per esempio `invoices.read`    |
| 4. Dichiarare l'apertura nella matrice | `ApiAuthorizationMatrixIT.exceptions()`                       | la CI fallisce, con metodo e percorso                      |
| 5. Mostrare pagine e pulsanti          | `data.permissions`, `*jhiHasPermission`                       | chi non ha il permesso vede un pulsante che risponde `403` |
| 6. Ruoli pronti (facoltativo)          | bean `InitialRole`                                            | l'amministratore li crea a mano                            |

Un'app che non dichiara permessi ha solo quello della base, `users.manage` (§4): la pagina _Ruoli_ lo spiega. Senza ruoli creati
dall'amministratore restano amministratori e utenti registrati, come prima di B9b.

**Un permesso per compito, non per endpoint.** «Gestire le fatture» si capisce; dodici permessi, uno per ogni chiamata, no. Due per
area, vedere e modificare, bastano quasi sempre.

## 2. Esempio completo: le fatture

Due permessi, due ruoli pronti, una facciata per chi lavora con le fatture e un'area sotto `/api/v1/admin`. I file si
copiano così come sono; `InvoiceService` è il servizio del dominio.

### 2.1 Permessi, regole e ruoli iniziali

<!-- file: src/main/java/com/basewebapp/config/InvoiceAccessConfiguration.java -->

```java
package com.basewebapp.config;

import com.basewebapp.security.ApiAuthorizationCustomizer;
import com.basewebapp.security.access.InitialRole;
import com.basewebapp.security.access.PermissionContributor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;

/** Permessi e ruoli iniziali delle fatture. */
@Configuration
public class InvoiceAccessConfiguration {

    /**
     * I permessi dell'area.
     *
     * @return {@code invoices.read} e {@code invoices.write}
     */
    @Bean
    public PermissionContributor invoicePermissions() {
        return registry -> registry.area("invoices").permission("read").permission("write");
    }

    /**
     * Chi può chiamare le API delle fatture. Vince la prima regola che corrisponde.
     *
     * @return le regole, che si aggiungono a quelle della base
     */
    @Bean
    @Order(10)
    public ApiAuthorizationCustomizer invoiceRules() {
        return authz ->
            authz
                .requestMatchers(HttpMethod.GET, "/api/v1/invoices/**")
                .hasAuthority("invoices.read")
                .requestMatchers("/api/v1/invoices/**", "/api/v1/admin/invoices/**")
                .hasAuthority("invoices.write");
    }

    /**
     * Ruolo iniziale sotto l'amministratore.
     *
     * @return il ruolo, creato una volta sola
     */
    @Bean
    public InitialRole accountantRole() {
        return InitialRole.of("accountant", "Contabile", "invoices.read", "invoices.write").withDescription("Gestisce le fatture");
    }

    /**
     * Ruolo iniziale sotto il contabile, con meno permessi.
     *
     * @return il ruolo, creato una volta sola
     */
    @Bean
    public InitialRole accountingAssistantRole() {
        return InitialRole.of("accounting-assistant", "Assistente contabile", "invoices.read").withParent("accountant");
    }
}
```

- Codice `area.azione`: minuscole, cifre e trattini. Codice ripetuto o malformato → l'app non parte e dice quale. `users.manage` è già
  della base: un'altra azione nell'area `users` è ammessa.
- L'amministratore ha subito ogni permesso nuovo. Gli altri lo ricevono solo da un ruolo.

### 2.2 Facciata protetta

<!-- file: src/main/java/com/basewebapp/web/rest/api/InvoiceResource.java -->

```java
package com.basewebapp.web.rest.api;

import com.basewebapp.service.InvoiceService;
import com.basewebapp.service.dto.InvoiceDTO;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Fatture. Chi può chiamarle lo decide {@code InvoiceAccessConfiguration}; {@code @PreAuthorize} è una seconda barriera. */
@ApiV1
public class InvoiceResource {

    private final InvoiceService invoiceService;

    public InvoiceResource(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    /**
     * {@code GET /api/v1/invoices} : le fatture.
     *
     * @return tutte le fatture
     */
    @GetMapping("/invoices")
    @PreAuthorize("hasAuthority('invoices.read')")
    public List<InvoiceDTO> getInvoices() {
        return invoiceService.findAll();
    }

    /**
     * {@code POST /api/v1/invoices} : aggiunge una fattura.
     *
     * @param invoice la fattura
     * @return la fattura salvata
     */
    @PostMapping("/invoices")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('invoices.write')")
    public InvoiceDTO createInvoice(@Valid @RequestBody InvoiceDTO invoice) {
        return invoiceService.create(invoice);
    }

    /**
     * {@code GET /api/v1/admin/invoices/totals} : quante fatture ci sono.
     *
     * @return il numero di fatture
     */
    @GetMapping("/admin/invoices/totals")
    @PreAuthorize("hasAuthority('invoices.write')")
    public int countInvoices() {
        return invoiceService.findAll().size();
    }
}
```

| Percorso                  | Senza regole            | Con i permessi                                                                    |
| ------------------------- | ----------------------- | --------------------------------------------------------------------------------- |
| `/api/v1/**`              | ogni utente autenticato | il customizer lo **restringe** a chi ha il permesso                               |
| `/api/v1/admin/**`        | solo amministratori     | il customizer lo **apre** a chi ha il permesso; `@PreAuthorize` da solo non basta |
| `/api/**` (CRUD generati) | solo amministratori     | non si apre: si scrive una facciata `/api/v1`                                     |

**Perché la regola per percorso, e non solo `@PreAuthorize`.** Il customizer decide prima di leggere il corpo della richiesta;
`@PreAuthorize` dopo. Con la sola annotazione, chi non ha il permesso e manda un corpo non valido riceve `400` con i nomi dei campi
invece di `403`, e il test della matrice fallisce. L'annotazione resta utile come seconda barriera: se c'è, va su tutti i metodi del
controller (`SecurityRulesTest`).

Il permesso dice **che cosa** si può fare. Se conta anche **su quali dati** (solo la propria sede, solo i propri clienti), il controllo
sta nel servizio ([`sicurezza.md`](sicurezza.md) §7).

### 2.3 Nome e descrizione dei permessi

Le chiavi sono fisse: `permissionArea.<area>`, `permission.<area>.<azione>.label` e `.description`. Possono stare nel file della
funzione, uno per lingua, perché i file si uniscono. Chi crea i ruoli legge solo questi testi: devono dire che cosa si potrà fare.

<!-- file: src/main/webapp/i18n/it/invoices.json -->

```json
{
  "permissionArea": {
    "invoices": "Fatture"
  },
  "permission": {
    "invoices": {
      "read": {
        "label": "Vedere le fatture",
        "description": "Apre l'elenco delle fatture, senza modificarle."
      },
      "write": {
        "label": "Gestire le fatture",
        "description": "Aggiunge fatture e vede i totali."
      }
    }
  },
  "invoices": {
    "title": "Fatture",
    "create": "Nuova fattura"
  }
}
```

<!-- file: src/main/webapp/i18n/en/invoices.json -->

```json
{
  "permissionArea": {
    "invoices": "Invoices"
  },
  "permission": {
    "invoices": {
      "read": {
        "label": "See the invoices",
        "description": "Opens the list of invoices, without changing them."
      },
      "write": {
        "label": "Manage the invoices",
        "description": "Adds invoices and shows the totals."
      }
    }
  },
  "invoices": {
    "title": "Invoices",
    "create": "New invoice"
  }
}
```

Il controllo delle etichette confronta le lingue fra loro, ma non sa quali permessi sono dichiarati: le chiavi mancanti si vedono
aprendo la pagina _Ruoli_.

### 2.4 Matrice degli accessi

Ogni endpoint aperto o ristretto a un permesso si dichiara. La matrice prova un utente che ha solo quel permesso, che deve entrare, e
uno che ha tutti gli altri, che deve ricevere `403`. Vince la prima voce che corrisponde.
Servono gli import di `org.springframework.http.HttpMethod` e, se manca, di `java.util.List`.

<!-- frammento: src/test/java/com/basewebapp/security/ApiAuthorizationMatrixIT.java -->

```java
@Override
protected List<AccessRule> exceptions() {
    return List.of(
        AccessRule.withPermission(HttpMethod.GET, "/api/v1/invoices/**", "invoices.read"),
        AccessRule.withPermission(HttpMethod.POST, "/api/v1/invoices/**", "invoices.write"),
        AccessRule.withPermission(null, "/api/v1/admin/invoices/**", "invoices.write")
    );
}
```

### 2.5 Frontend

Una rotta con `permissions` si apre a chi ne ha **almeno uno**; gli altri vedono la pagina di accesso negato. Se la rotta ha anche
`authorities`, servono entrambi. Va in `app.routes.ts`, **sopra** il ramo delle entità, che è riservato agli amministratori:

<!-- frammento: src/main/webapp/app/app.routes.ts -->

```ts
  {
    path: 'invoices',
    data: { permissions: ['invoices.read'] },
    canActivate: [userRouteAccessService],
    loadComponent: () => import('./invoices/invoices'),
    title: 'invoices.title',
  },
```

Menu (`navbar.html`, con `HasPermissionDirective` fra gli `imports` di `navbar.ts`) e pulsanti usano la stessa direttiva, che accetta
un permesso o un elenco:

<!-- frammento: src/main/webapp/app/layouts/navbar/navbar.html -->

```html
<li *jhiHasPermission="'invoices.read'" class="nav-item" routerLinkActive="active">
  <a class="nav-link" routerLink="/invoices" (click)="collapseNavbar()" data-cy="invoicesMenu">
    <span>
      <fa-icon icon="book" />
      <span jhiTranslate="invoices.title">Invoices</span>
    </span>
  </a>
</li>
```

<!-- file: src/main/webapp/app/invoices/invoices.ts -->

```ts
import { httpResource } from '@angular/common/http';
import { Component } from '@angular/core';

import { serverApiUrl } from 'app/config';
import { AlertError } from 'app/shared/alert';
import { HasPermissionDirective } from 'app/shared/auth';
import { TranslateDirective } from 'app/shared/language';

@Component({
  selector: 'jhi-invoices',
  templateUrl: './invoices.html',
  imports: [AlertError, HasPermissionDirective, TranslateDirective],
})
export default class Invoices {
  readonly invoices = httpResource<{ number: string }[]>(() => `${serverApiUrl}api/v1/invoices`, { defaultValue: [] });
}
```

<!-- file: src/main/webapp/app/invoices/invoices.html -->

```html
<h2 jhiTranslate="invoices.title">Invoices</h2>

<jhi-alert-error />

<button *jhiHasPermission="'invoices.write'" type="button" class="btn btn-primary" data-cy="invoiceCreateButton">
  <span jhiTranslate="invoices.create">New invoice</span>
</button>

@if (invoices.hasValue()) {
  <ul>
    @for (invoice of invoices.value(); track invoice.number) {
      <li>{{ invoice.number }}</li>
    }
  </ul>
}
```

Nel codice: `accountService.hasPermission('invoices.write')`. Nascondere un pulsante è una comodità: chi decide è il backend.

## 3. Ruoli iniziali

- Stanno sempre sotto un altro: l'amministratore, o un altro ruolo iniziale con `withParent`. Un ruolo amministratore lo crea solo una
  persona, con una conferma.
- Hanno solo permessi che ha anche il padre, altrimenti l'app non parte.
- Si creano **una volta sola**. Poi sono dell'amministratore: se li rinomina, li cambia o li elimina, un riavvio o un aggiornamento
  non li ripristina. Un permesso aggiunto dopo alla dichiarazione **non** arriva al ruolo già creato: lo assegna l'amministratore.
- La `key` dice se il ruolo è già stato creato: cambiarla ne crea un altro.
- Se il nome è già usato, o il padre è stato eliminato, il ruolo si salta con un avviso nel log e non si riprova.
- Nome e descrizione sono dati, non chiavi: si scrivono nella lingua di chi gestisce l'app.

## 4. Far gestire gli utenti a un responsabile

Il permesso `users.manage` è della base: non si dichiara, si assegna. Chi lo ha vede la voce _Utenti_ e gestisce **chi sta sotto di lui**.

1. In _Amministrazione → Ruoli_ si crea il ruolo del responsabile con «Gestire gli utenti», e **sotto** di esso i ruoli dei
   collaboratori. I ruoli affiancati non si gestiscono fra loro.
2. Si assegna il ruolo al responsabile. Da quel momento crea gli utenti, sceglie i loro ruoli fra quelli sotto il suo e li disattiva.

Che cosa aspettarsi:

- Chi si è registrato da solo ha `ROLE_USER` e lo gestisce solo un amministratore, anche se ha pure un ruolo sotto il responsabile: per
  affidarglielo, un amministratore gli toglie `ROLE_USER`.
- Gli utenti creati dal responsabile **non** hanno `ROLE_USER`: una regola `hasAuthority(AuthoritiesConstants.USER)` non li fa entrare. Si
  usa un permesso.
- Email, nome, riattivazione ed eliminazione restano all'amministratore.
- Si creano al massimo **10 utenti in 10 minuti per indirizzo di rete**. Il conteggio è in comune con registrazione, reset e cambio
  password: se il responsabile e i clienti escono dallo stesso indirizzo (stesso NAT, per esempio il Wi-Fi del locale), molte
  creazioni di seguito bloccano per qualche minuto anche le registrazioni dei clienti, e viceversa.

- Con l'accesso con Google acceso, chi è entrato da solo con Google ha `ROLE_USER`: vale la prima regola qui sopra. Il responsabile, se non è
  amministratore, può usare Google.

**Prima di rendere qualcuno amministratore.** Gli amministratori entrano solo con la password ([`sicurezza.md`](sicurezza.md) §4.5). Chi è
nato da Google non ne conosce una: la imposta **prima** con _Password dimenticata_, che richiede un server di posta, e prova a entrare.
Altrimenti, appena riceve il ruolo, resta fuori. Lo stesso vale per un ruolo senza padre.

Con un ruolo iniziale: `InitialRole.of("manager", "Responsabile", BasePermissions.USERS_MANAGE, "invoices.read")`. Regole complete e motivi:
[`sicurezza.md`](sicurezza.md) §4.4.

## 5. Cambiare i permessi in seguito

| Modifica               | Effetto                                                                                               |
| ---------------------- | ----------------------------------------------------------------------------------------------------- |
| Aggiungere un permesso | è subito degli amministratori; agli altri lo assegna l'amministratore                                 |
| Togliere un permesso   | resta salvato nei ruoli ma non dà accesso; la pagina _Ruoli_ lo segnala e salvando il ruolo sparisce  |
| Rinominare il codice   | è come toglierlo e aggiungerne un altro: i ruoli lo perdono. Cambiare solo l'etichetta non ha effetti |

Una modifica dei ruoli vale **dalla richiesta successiva**, anche per chi ha la pagina aperta. Il suo menu si aggiorna quando ricarica
la pagina o alla prima richiesta rifiutata: a quel punto le voci che non può più usare spariscono da sole.

## 6. Se qualcosa non va

| Sintomo                                                                           | Causa probabile                                                                                             |
| --------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------- |
| La pagina _Ruoli_ dice che l'unico permesso è gestire gli utenti                                 | manca il bean `PermissionContributor`, o la sua classe non è una `@Configuration` sotto il package dell'app |
| L'app non parte: `Invalid permission code` o `Duplicate permission code`          | codice malformato o dichiarato due volte                                                                    |
| L'app non parte: `Initial role '…' has permissions that its parent does not have` | il ruolo iniziale ha più permessi del padre                                                                 |
| L'utente ha il permesso ma riceve `403` sotto `/api/v1/admin/**`                  | manca il customizer (§2.2)                                                                                  |
| `ApiAuthorizationMatrixIT`: `expected 403, got 400`                               | c'è solo `@PreAuthorize`: manca la regola per percorso (§2.2)                                               |
| `ApiAuthorizationMatrixIT`: altri errori                                          | l'endpoint non è in `exceptions()`, o il permesso scritto lì non è dichiarato                               |
| Il responsabile non vede un utente che dovrebbe gestire | l'utente ha anche `ROLE_USER` o un ruolo che non sta sotto il responsabile (§4) |
| Il responsabile vede _Utenti_, ma la pagina dice che non ci sono ruoli | sotto il suo ruolo non ce ne sono: si spostano o si creano lì (§4) |
| La creazione di un utente, o una registrazione, risponde `429` | superato il limite per indirizzo (§4): si aspetta il tempo indicato in `Retry-After`, o si alza `ACCOUNT_RATE_LIMIT_MAX_REQUESTS` (default `10`; finestra `ACCOUNT_RATE_LIMIT_WINDOW`, `10m`) |
| Una rotta con `permissions` manda un non amministratore ad accesso negato         | la rotta sta sotto il ramo delle entità, che richiede `ROLE_ADMIN` (§2.5)                                   |
| Un amministratore non riesce più a entrare con Google | è voluto: entra con la password (§4) |
| L'app resta bloccata o si ferma all'avvio leggendo `app_role` | `application.liquibase.async-start` è `true`: va tolto |
| La pagina mostra `invoices.read` al posto di un nome                              | manca la chiave `permission.invoices.read.label`                                                            |

## 7. Verifica

I comandi della skill `verifica` per backend, frontend e i18n. Poi nel browser, con due sessioni: creare un ruolo, assegnarlo a un
utente, controllare che veda solo le sue pagine, toglierglielo mentre è dentro e controllare che la richiesta successiva sia rifiutata.
