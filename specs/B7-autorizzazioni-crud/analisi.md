# B7 — Autorizzazioni dei CRUD generati

**Stato:** approvata (2026-12-19: D1–D4 come raccomandato) · **Ambito:** framework · **Autore:** analista · **Data:** 2026-12-19

> Spec scritta dal consumer ristoWebApp per baseWebApp (`specs/B7-autorizzazioni-crud/`): nasce da
> un'esigenza del consumer, ma la modifica è generica e vale per ogni webapp che usa la base
> (`docs/piattaforma-base.md` §5).

## Contesto e obiettivo

Generando con JHipster 9.4 le entità del primo consumer su una copia della base (2026-12-19) è
emerso che i **controller CRUD generati** (`/api/<entità>`) non hanno alcun controllo di ruolo: né
`@PreAuthorize` sui metodi, né matcher dedicati. Ricadono nella regola
`.requestMatchers("/api/**").authenticated()` di `SecurityConfiguration`, quindi **qualsiasi utente
registrato** può leggere, creare, modificare e cancellare qualsiasi entità di dominio. Nei consumer
con registrazione pubblica (un sito di un ristorante, un portale clienti) significa che un visitatore
che si registra può riscrivere menù, prezzi, contenuti e configurazione.

Lo stesso vale per il frontend: le rotte delle entità generate usano `userRouteAccessService` senza
`authorities` e la voce di menu *Entities* compare per qualsiasi utente autenticato.

Personalizzare i file generati nel consumer non è una soluzione: la convenzione della base è non
modificarli a mano e rigenerarli dal JDL (`docs/guida-entita-jdl.md` §1), e ogni rigenerazione
(anche l'aggiornamento B6 a JHipster 9.5) cancellerebbe le modifiche.

**Obiettivo:** separare **meccanismo** e **politica**.
- La base dà un **default sicuro**: ogni CRUD generato è riservato a `ROLE_ADMIN` senza che il
  consumer debba fare nulla, e una nuova entità nasce chiusa.
- La base dà un **punto di estensione** con cui il consumer apre esplicitamente quello che serve,
  senza toccare il codice generato né `SecurityConfiguration`.
- Un **test generico** verifica la matrice degli accessi su tutti gli endpoint registrati, così
  un'apertura non voluta fa fallire la CI anche nei consumer.

## Stato attuale (verificato nel codice il 2026-12-19)

### Matcher di `SecurityConfiguration.filterChain`

In ordine (la prima regola che corrisponde vince):

| Percorso | Regola |
|----------|--------|
| risorse statiche, `/content/**`, `/swagger-ui/**` | `permitAll` |
| `POST`/`GET /api/authenticate`, `/api/register`, `/api/activate`, `/api/account/reset-password/{init,finish}` | `permitAll` |
| `/api/admin/**` | `ROLE_ADMIN` |
| `GET /api/v1/version` | `permitAll` |
| **`/api/**`** | **`authenticated()`** ← qui cadono i CRUD generati, `/api/v1/**`, `/api/account`, `/api/users`, `/api/authorities` |
| `/v3/api-docs/**` | `ROLE_ADMIN` |
| `/management/health`, `/management/health/**`, `/management/info` | `permitAll` |
| `/management/**` | `ROLE_ADMIN` |

`@EnableMethodSecurity(securedEnabled = true)` è attivo: `@PreAuthorize` funziona.

### Endpoint di framework sotto `/api/**` (non admin)

| Endpoint | Classe | Protezione oggi | Chi lo usa |
|----------|--------|-----------------|------------|
| `GET/POST /api/account`, `POST /api/account/change-password` | `AccountResource` | autenticato | ogni utente |
| `GET /api/users` | `PublicUserResource` | autenticato | form delle entità con relazione verso `User` (`entities/user/service/user.service.ts`) |
| `/api/authorities/**` | `AuthorityResource` (generato per l'entità built-in) | `@PreAuthorize("hasAnyAuthority('ROLE_ADMIN')")` su ogni metodo | admin |
| `/api/v1/**` | facciate `@ApiV1` scritte a mano | autenticato (tranne `version`) | API di dominio |

Nota: `AuthorityResource` è l'unico CRUD generato con `@PreAuthorize`. JHipster lo aggiunge per
l'entità built-in e, per le entità del JDL, **solo se annotate** `@EntityAuthority(<ruolo>)`
(JHipster 9.5: `spring-boot/generator.js`, `entitySpringPreAuthorize`); senza annotazione nessun
`@PreAuthorize` (verificato su `MenuItemResource` generato: `@RequestMapping("/api/menu-items")`
senza controlli). *Correzione del 2026-12-19, dopo la revisione: vedi "Aggiunta dopo la revisione".*

`GET /api/users` restituisce `id` e `login` di **tutti** gli utenti attivi a qualsiasi utente
autenticato: in un consumer con registrazione pubblica è un elenco dei clienti visibile agli altri
clienti (vedi D2).

### Frontend

- `app.routes.ts`: `{ path: '', loadChildren: () => import('./entities/entity.routes') }` senza guard.
- Ogni `<entità>.routes.ts` generato: `canActivate: [userRouteAccessService]` senza
  `data.authorities` → basta il login.
- `navbar.html`: il menu *Entities* è dentro `@if (account() !== null)`.

## Requisiti

- R1 — Ogni endpoint `/api/**` che non sia di framework né sotto `/api/v1/**` richiede `ROLE_ADMIN`
  per tutti i metodi HTTP, senza modificare il codice generato.
- R2 — Gli endpoint di framework mantengono il comportamento attuale: `/api/account/**` autenticato,
  endpoint pubblici invariati, `/api/admin/**` admin; per `/api/users` vedi D2.
- R3 — `/api/v1/**` resta autenticato di default; le facciate di dominio applicano regole fini con
  `@PreAuthorize` o con matcher del consumer.
- R4 — Il consumer può aggiungere regole (aprire un endpoint a un ruolo, a tutti gli autenticati o
  agli anonimi) implementando un bean, **senza** modificare `SecurityConfiguration` né i file
  generati. Le regole del consumer non possono scavalcare quelle di framework (`/api/admin/**`,
  autenticazione).
- R5 — Un test generico enumera gli endpoint registrati sotto `/api/**` e verifica per anonimo,
  `ROLE_USER` e `ROLE_ADMIN` l'esito atteso; il consumer dichiara solo le eccezioni.
- R6 — Nel frontend le rotte delle entità generate e la voce di menu *Entities* sono riservate a
  `ROLE_ADMIN`, in un modo che sopravvive alla generazione di nuove entità.
- R7 — Documentazione aggiornata: convenzioni API, guida JDL, sicurezza.

## Fuori ambito

- Permessi configurabili a runtime (tabelle di permessi, editor dei ruoli): un consumer che ne avrà
  bisogno aprirà una spec dedicata.
- Isolamento per utente (record di proprietà dell'utente): resta responsabilità dei servizi di dominio
  del consumer (`sicurezza.md` §7); questa spec copre solo il controllo per ruolo.
- Template o blueprint JHipster che generino `@PreAuthorize` sui controller (D3, alternativa scartata).
- Modifiche a `/management/**` e `/v3/api-docs/**` (cambia solo la posizione delle loro regole, prima
  dei customizer: vedi "Allineamento dopo la revisione" nel Design).

## Criteri di accettazione

- **AC1** — Dato un controller di test che simula un CRUD generato su `/api/test-entities`
  (nessuna annotazione di sicurezza), quando lo chiamano anonimo, `ROLE_USER` e `ROLE_ADMIN` con
  `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, allora rispondono rispettivamente `401`, `403` e lo stato
  del controller (2xx).
- **AC2** — Dato un utente `ROLE_USER`, quando chiama `GET /api/account` e
  `POST /api/account/change-password`, allora il comportamento è quello di oggi (gli IT esistenti di
  `AccountResourceIT` restano verdi senza modifiche).
- **AC3** — Dati gli endpoint pubblici di framework (`/api/authenticate`, `/api/register`,
  `/api/activate`, reset password, `GET /api/v1/version`), quando li chiama un anonimo, allora non
  ricevono `401`/`403` (gli IT esistenti restano verdi).
- **AC4** — Dato un endpoint `@ApiV1` di test senza `@PreAuthorize`, quando lo chiamano anonimo e
  `ROLE_USER`, allora rispondono `401` e 2xx: il default di `/api/v1/**` resta "autenticato".
- **AC5** — Dato un bean `ApiAuthorizationCustomizer` di test che apre `GET /api/test-entities/**` a
  `ROLE_USER` e `GET /api/v1/test-public/**` agli anonimi, quando si ripetono le chiamate di AC1 e
  AC4, allora solo quei metodi su quei percorsi cambiano esito; `POST /api/test-entities` resta `403`
  per `ROLE_USER`.
- **AC6** — Dato un bean `ApiAuthorizationCustomizer` che prova a dichiarare `/api/admin/**`
  `permitAll`, quando un anonimo chiama `GET /api/admin/users`, allora risponde `401`: le regole di
  framework vengono prima di quelle del consumer.
- **AC7** — Dato il test generico della matrice (R5), quando si aggiunge un controller sotto
  `/api/**` non dichiarato fra le eccezioni e aperto a `ROLE_USER` (es. matcher `authenticated()`
  aggiunto da un customizer senza elencarlo), allora il test fallisce indicando metodo e percorso.
- **AC8** — `GET /api/users` segue la decisione D2 (raccomandato: `403` per `ROLE_USER`, 200 per
  `ROLE_ADMIN`); `PublicUserResourceIT` (già eseguito come admin) resta verde.
- **AC9** — Nel frontend, un utente `ROLE_USER` non vede il menu *Entities* e, navigando a mano verso
  una rotta di entità generata (es. `/authority`), viene portato alla pagina di accesso negato; un
  `ROLE_ADMIN` vede e usa tutto come oggi. Coperto da test Vitest della guard/route e da una prova
  nel browser.
- **AC10** — Rigenerare un'entità di prova con `jhipster jdl` su una copia del repo non annulla
  AC1 e AC9 (verifica dichiarata nel task, non in CI).
- **AC11** — `docs/convenzioni-api.md` (§1.2, §6, §7), `docs/guida-entita-jdl.md` (§4, §5) e
  `docs/sicurezza.md` (§2, §8) descrivono il nuovo default, il punto di estensione e il test.
- **AC12** *(aggiunto dopo la revisione)* — Dato un test che legge `.jhipster/*.json`, quando
  un'entità non ha `annotations.entityAuthority` con `ROLE_ADMIN`, allora fallisce con un messaggio
  che nomina l'entità e l'annotazione da aggiungere. Nella base passa (nessuna entità JDL); con un
  json fittizio senza annotazione fallisce.
- **AC13** *(aggiunto dopo la revisione)* — Rigenerando su una copia del repo un'entità di prova
  annotata `@EntityAuthority(ROLE_ADMIN)`, il `<Entità>ResourceIT` generato è verde, come la matrice
  degli accessi (verifica dichiarata nel task, non in CI).

## Design proposto

### Ordine delle regole in `SecurityConfiguration`

```
1. statiche e pubbliche di framework         permitAll        (invariato)
2. /api/admin/**                             ROLE_ADMIN       (invariato)
3. /api/account/**                           authenticated    (nuovo matcher esplicito, oggi implicito)
4. GET /api/users                            ROLE_ADMIN       (D2; oggi authenticated)
5. ── regole dei bean ApiAuthorizationCustomizer, in ordine @Order ──
6. GET /api/v1/version                       permitAll        (invariato)
7. /api/v1/**                                authenticated    (oggi implicito)
8. /api/**                                   ROLE_ADMIN       ← cambia: era authenticated
9. /v3/api-docs/**, /management/**           come oggi
```

Il consumer, con le regole in posizione 5, può aprire `/api/v1/public/**` agli anonimi o un CRUD in
lettura a `ROLE_USER`, ma non può toccare 1–4.

> **Allineamento dopo la revisione (2026-12-19).** Nell'implementazione le regole del punto 9
> (`/v3/api-docs/**`, `/management/**`, con le eccezioni pubbliche di health e info) stanno **prima**
> dei customizer, subito dopo il punto 4: con l'ordine sopra un customizer poteva aprire l'actuator,
> contro R4. I matcher e il loro esito restano quelli di oggi; cambia solo la posizione. Coperto da
> `ApiAuthorizationCustomizerIT` (un customizer che apre `/management/**` non ha effetto: anonimo
> `401`).

### Punto di estensione

```java
package com.basewebapp.security;

/**
 * Regole di autorizzazione aggiunte da un consumer. Applicate dopo le regole di framework e prima
 * dei default di /api/v1/** (autenticato) e /api/** (ROLE_ADMIN). Non usare anyRequest().
 */
@FunctionalInterface
public interface ApiAuthorizationCustomizer {
    void customize(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry authz);
}
```

`SecurityConfiguration` riceve `ObjectProvider<ApiAuthorizationCustomizer>` e li applica con
`orderedStream()`. Esempio nel consumer:

```java
@Bean
@Order(10)
ApiAuthorizationCustomizer publicSiteRules() {
    return authz -> authz
        .requestMatchers(HttpMethod.GET, "/api/v1/public/**").permitAll()
        .requestMatchers(HttpMethod.GET, "/api/menu-items/**").hasAuthority(AuthoritiesConstants.USER);
}
```

Un customizer che chiama `anyRequest()` fa fallire l'avvio (Spring Security non accetta matcher dopo
`anyRequest`): lo si documenta e lo copre un test.

### Test generico della matrice

- Classe base riusabile in `src/test/java/com/basewebapp/security/` (es.
  `AbstractApiAuthorizationMatrixIT`) che legge `RequestMappingHandlerMapping`, prende ogni coppia
  (metodo, percorso) sotto `/api/**`, sostituisce le variabili di percorso con valori fittizi e
  chiama l'endpoint come anonimo, `ROLE_USER` e `ROLE_ADMIN` con MockMvc.
- Esito atteso calcolato da una tabella: framework (dalla tabella "Stato attuale"), eccezioni
  dichiarate dal consumer (metodo, pattern, ruolo minimo), default (`/api/v1/**` autenticato, resto
  admin). Per gli endpoint aperti si verifica solo che **non** sia `401`/`403` (il corpo può essere
  400/404 per gli argomenti fittizi).
- Nella base, la sottoclasse concreta copre framework e i controller di test; il consumer eredita la
  classe con l'archetype (B5) e aggiunge solo le sue eccezioni: le entità nuove sono coperte senza
  scrivere test.
- Deve girare senza database (contesto a fette come `SecurityConfigurationSlice`) se possibile; se
  servono i controller generati con i loro servizi, IT con Testcontainers (solo CI).

### Frontend

- In `app.routes.ts`, il ramo delle entità guadagna una guard di tipo `canMatch` (o `canActivate`
  sul ramo) con `authorities: [Authority.ADMIN]`; da verificare quale delle due non interferisce con
  la home (`path: ''`) e con `errorRoute`. `entity.routes.ts` e i file `<entità>.routes.ts` restano
  come li genera JHipster.
- In `navbar.html`, la condizione del menu *Entities* passa da `account() !== null` alla direttiva
  `*jhiHasAnyAuthority="'ROLE_ADMIN'"` (già in `shared/auth`), fuori dalla needle di JHipster.
- Un consumer che espone a `ROLE_USER` una pagina generata lo fa con una rotta propria fuori dal ramo
  delle entità.

## Impatti

| Area | Impatto | Riferimento |
|------|---------|-------------|
| API (`/api/v1`, errori RFC 7807) | Nessun cambio di contratto per `/api/v1`; i CRUD generati diventano admin-only (cambio di comportamento voluto); `403` come problem+json già gestito da `BearerTokenAccessDeniedHandler` | `docs/convenzioni-api.md` |
| Modello dati / JDL | Nessuno; la guida JDL spiega che le entità nascono chiuse e come aprirle | `docs/guida-entita-jdl.md` §4 |
| Sicurezza (accessi, log, dati sensibili) | Default più restrittivo; `/api/users` non più leggibile dai non admin (D2); nuovo test di matrice nel gate | `docs/sicurezza.md` §2, §8 |
| Frontend | Guard sul ramo entità, condizione del menu; nessuna chiave i18n nuova (la pagina di accesso negato esiste) | `app.routes.ts`, `navbar.html` |
| Starter AI/ML | Nessuno | — |
| Consumer esistenti | Nessuno oggi; i consumer futuri ereditano il default dall'archetype (B5) | `docs/piattaforma-base.md` §5 |

## Testi e chiavi i18n

Nessuna chiave nuova attesa: si riusano la pagina e i messaggi di accesso negato esistenti
(`error.http.403`). Se il coder ne trova bisogno, la aggiunge qui prima di procedere.

## Rischi e decisioni

- **D1 — Default dei CRUD generati.** *Raccomandato:* `ROLE_ADMIN`. *Alternativa:* `denyAll`
  finché il consumer non apre esplicitamente — più rigido, ma rompe le schermate CRUD generate, che
  sono proprio l'amministrazione dei consumer.
- **D2 — `GET /api/users`.** *Raccomandato:* `ROLE_ADMIN`: lo usano solo i form delle entità con
  relazione verso `User`, che dopo B7 sono admin-only; evita di esporre l'elenco degli utenti ai
  clienti. *Alternativa:* lasciarlo autenticato e documentare il rischio. Divergenza da JHipster:
  un matcher, nessun file generato toccato.
- **D3 — Meccanismo di estensione.** *Raccomandato:* bean Java `ApiAuthorizationCustomizer`
  (tipizzato, testabile, nessuna nuova dipendenza). *Alternative scartate:* proprietà YAML
  (`application.security.api-rules`), utili per cambiare le regole dal deploy ma non tipizzate e più
  facili da sbagliare; blueprint/template JHipster che generino `@PreAuthorize`, costosi da mantenere
  a ogni aggiornamento del generatore; `.yo-resolve` per non rigenerare i controller, che rinuncia
  alla rigenerazione.
- **D4 — Letture dei CRUD generati.** *Raccomandato:* anche `GET` admin-only: le letture pubbliche
  passano da facciate `/api/v1` con DTO curati, come già indicato da `convenzioni-api.md` §1.2.
- **Rischio — ordine dei matcher.** Un errore di ordine apre o chiude troppo; mitigato da AC1–AC8 e
  dal test di matrice, che esplicita l'esito di ogni endpoint.
- **Rischio — divergenza da JHipster** in `SecurityConfiguration` e `navbar.html`, già personalizzati
  dalla base (B2, B2b, B4d): da segnalare nella procedura di aggiornamento di B6.
- **Ordine rispetto a B6.** B7 tocca file che B6 rigenera: farli in sequenza, non in parallelo.
  Indifferente quale prima, purché prima di B5 (così l'archetype nasce col default sicuro). Esito:
  B6 è stata mergiata prima (#40), B7 segue.

## Aggiunta dopo la revisione (2026-12-19, decisione dell'utente)

**Problema.** I test che JHipster genera per ogni entità (`<Entità>ResourceIT`) sono annotati
`@WithMockUser`, cioè `ROLE_USER`. Con il default `ROLE_ADMIN` di `/api/**` ricevono `403` su ogni
chiamata: sulla prova di T8 `CustomerResourceIT` falliva 17 su 17, quindi la CI di un consumer
diventerebbe rossa alla prima entità.

**Soluzione scelta.** L'annotazione JDL di JHipster 9.5 `@EntityAuthority(ROLE_ADMIN)`,
**obbligatoria su ogni entità**. Con l'annotazione JHipster genera:
- `@WithMockUser(authorities = {"ROLE_ADMIN"})` su `<Entità>ResourceIT`
  (`_entityClass_ResourceIT.java.ejs`);
- `@PreAuthorize("hasAnyAuthority('ROLE_ADMIN')")` sui metodi del controller
  (`spring-boot/generator.js`);
- `authorities: ['ROLE_ADMIN']` sulle rotte Angular dell'entità (`angular/generator.js`).

L'annotazione vive nel JDL e in `.jhipster/<Entità>.json`, quindi sopravvive alle rigenerazioni senza
riscrivere file generati. Non è il blueprint scartato in D3: è una funzione di serie del generatore.
Alternativa scartata: uno script post-generazione che riscrive gli IT.

**Letture aperte: doppia chiave.** Per aprire le letture di un CRUD generato (es. a `ROLE_USER`)
servono **entrambe**: `@EntityReadAuthority(ROLE_USER)` nel JDL (apre il `@PreAuthorize` dei metodi
di lettura) e un `ApiAuthorizationCustomizer` (apre la regola URL), più l'eccezione nella sottoclasse
della matrice. Con una sola delle due `ROLE_USER` riceve ancora `403`. Il default di `/api/**` resta
la rete di sicurezza per un'entità senza annotazione.

**Controllo.** AC12 (`JdlEntityAuthorityTest`, in CI) e AC13 (rigenerazione sulla copia, non in CI).
Documentazione: `docs/guida-entita-jdl.md` §2–§5, `docs/convenzioni-api.md` §1.2 e §7,
`docs/sicurezza.md` §2 e §8, skill `stile-codice` e `verifica`.

## Domande aperte

- [x] D1: default `ROLE_ADMIN` per i CRUD generati — approvato dall'utente il 2026-12-19.
- [x] D2: `GET /api/users` riservato a `ROLE_ADMIN` — approvato il 2026-12-19.
- [x] D3: punto di estensione come bean Java `ApiAuthorizationCustomizer` — approvato il 2026-12-19.
- [x] D4: anche le letture dei CRUD generati riservate a `ROLE_ADMIN` — approvato il 2026-12-19.
- [x] Ordine: B7 dopo B6 (mergiata prima, #40) e prima di B5; decisione dell'utente il 2026-12-19.
- [x] Test generati `<Entità>ResourceIT`: `@EntityAuthority(ROLE_ADMIN)` obbligatoria su ogni entità
  (vedi "Aggiunta dopo la revisione"); decisione dell'utente il 2026-12-19.
