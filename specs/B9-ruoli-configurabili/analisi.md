# B9 — Ruoli e permessi configurabili

**Stato:** approvata (2026-12-22: D1–D4 come raccomandato, D5 decisa dall'utente: albero dei ruoli) · **Ambito:** framework · **Autore:** analista · **Data:** 2026-12-22

> Spec scritta dal consumer ristoWebApp per baseWebApp (`specs/B9-ruoli-configurabili/`), da un'idea
> dell'utente del 2026-12-22. Il numero B9 è il primo libero alla base `148890e`: da ricontrollare
> quando la si porta là.

## Contesto e obiettivo

La base conosce due ruoli fissi, `ROLE_ADMIN` e `ROLE_USER`. Chi usa un'app nata dalla base vuole dare
ai collaboratori **solo quello che serve**: chi gestisce le prenotazioni, chi i menù, chi le offerte.
Con ruoli fissi ogni combinazione nuova richiede codice e un rilascio.

**Obiettivo:** l'amministratore di un'app crea i propri ruoli scegliendo i permessi da un elenco, li
assegna agli utenti e la modifica vale subito.

**Principio:** i **permessi** li definisce il codice, perché ognuno protegge una funzione che esiste;
i **ruoli** li definisce l'amministratore, perché dipendono da come lavora.

## Stato attuale (verificato nel codice il 2026-12-22)

| Punto | Oggi | Conseguenza |
|---|---|---|
| Ruoli nel token | il claim `auth` si scrive al login; la verifica del token non legge il database | ruolo tolto, **account disattivato o cancellato**: il token resta valido fino a 24 ore, 30 giorni con *Ricordami* |
| Ultimo admin | `UserService.updateUser` e `deleteUser` non controllano nulla | si può restare senza amministratori |
| Tabella dei ruoli | `/api/authorities` crea ed elimina righe (admin) | si crea un ruolo che non fa niente |
| Regole | `hasAuthority(ADMIN)` in `SecurityConfiguration`, `UserResource`, `AuthorityResource` e CRUD generati | un ruolo nuovo non apre nulla da solo |
| Frontend | `authorities` sulle rotte e `*jhiHasAnyAuthority` | stesso limite |

La prima riga è un **problema di sicurezza già presente**, anche senza ruoli configurabili.

## Divisione in tre parti

Ognuna è una PR utilizzabile da sola, in quest'ordine.

| Parte | Contenuto | Valore |
|---|---|---|
| **B9a** | Ruoli e stato dell'account letti a ogni richiesta; protezione dell'ultimo admin | chiude il problema di sicurezza |
| **B9b** | Catalogo dei permessi, ruoli configurabili dall'admin, frontend | la funzione richiesta |
| **B9c** | Gestione degli utenti delegata, con gerarchia | un responsabile gestisce i suoi collaboratori |

## Requisiti

### B9a — Effetto immediato

- **R1** A ogni richiesta con token, i ruoli si leggono **dal database** (con cache), non dal claim
  `auth`. Il punto è il convertitore del JWT, così matcher, `@PreAuthorize` e codice generato
  continuano a funzionare senza modifiche.
- **R2** Utente inesistente o disattivato → `401`, anche con un token non scaduto.
- **R3** La cache si svuota a ogni modifica dell'utente o dei suoi ruoli. Durata massima 60 secondi,
  come rete di sicurezza per chi usa più istanze (la base ne prevede una).
- **R4** **Ultimo admin attivo**: non si può eliminare, disattivare né privare di `ROLE_ADMIN`, da
  nessuna strada (`409`). Da B9b conta chi ha un qualsiasi ruolo amministratore (R7a). Il controllo sta nel servizio, con lock contro due richieste simultanee.
- **R4a** *(aggiunto dopo la revisione, deciso dall'utente il 2026-12-23)* Registrarsi con il login o
  l'email di un account disattivato → `400`, e l'account resta: si sostituiscono solo le registrazioni
  mai confermate. Prima lo si cancellava, quindi la disattivazione non era un blocco.
- **R4b** *(come sopra)* Il limite dei tentativi di login vale anche per il percorso in forma
  codificata (`/api/%61uthenticate`).

### B9b — Permessi e ruoli

- **R5** **Catalogo dei permessi**: la base e i consumer li dichiarano con bean
  `PermissionContributor`. Ogni permesso ha un codice `area.azione` (es. `invoices.read`), un'area,
  etichetta e descrizione i18n. Codice duplicato o malformato → l'app non si avvia.
- **R6** Un **ruolo** ha nome, descrizione, **ruolo padre** ed elenco di permessi. Il codice interno è generato
  (`ROLE_C_<n>`) e non cambia rinominandolo.
- **R7** Un utente può avere più ruoli: i permessi si **sommano**. Non esistono permessi negati.
- **R7a** **Albero dei ruoli**: alla creazione si sceglie il ruolo padre.
  - **Nessun padre = ruolo amministratore**: ha tutti i permessi, come `ROLE_ADMIN`, e vale come
    amministratore anche per il codice generato. L'interfaccia lo dice e chiede conferma.
  - Un ruolo figlio può avere **solo permessi che ha anche il padre**: nessuno, scendendo nell'albero,
    può fare più di chi sta sopra. Non eredita nulla da solo: i permessi si scelgono.
  - Togliere un permesso a un ruolo lo toglie anche ai discendenti, dopo una conferma che li elenca.
  - Un ruolo si può spostare sotto un altro padre se i permessi restano compatibili; mai sotto se
    stesso o un suo discendente. Spostarlo in radice lo rende amministratore: stessa conferma di sopra.
  - Un ruolo con figli non si elimina finché non li si sposta: altrimenti resterebbero senza padre,
    cioè amministratori.
- **R8** **Ruoli di sistema**, non modificabili né eliminabili:
  - `ROLE_ADMIN`, in radice, ha sempre tutti i permessi, anche quelli aggiunti da una versione futura;
  - `ROLE_USER` è il ruolo di chi si registra, sta fuori dall'albero e non ha permessi: darne a lui vorrebbe dire darli a
    chiunque si registri.
- **R9** **Ruoli iniziali**: un consumer può fornirne di pronti con il loro padre (es. *Staff*, sotto Admin). Si creano una volta
  sola; poi l'admin li modifica o li elimina e un aggiornamento non li ripristina.
- **R10** I permessi arrivano a Spring Security come authority: si usano con
  `hasAuthority('invoices.read')` nei customizer e in `@PreAuthorize`. I CRUD generati restano
  riservati a `ROLE_ADMIN` (B7): un permesso apre le facciate `/api/v1`, non i CRUD.
- **R11** API (solo `ROLE_ADMIN`): `GET /api/v1/permissions`; `GET`, `POST`, `PUT`, `DELETE`
  `/api/v1/roles`; duplicazione di un ruolo dal frontend.
- **R12** Eliminare un ruolo assegnato → `409` con il numero di utenti; con conferma esplicita lo si
  toglie a tutti. Chi resta senza ruoli mantiene `ROLE_USER`.
- **R13** Un permesso salvato che non esiste più nel codice si ignora, con un avviso nel log e nel
  pannello: non blocca l'avvio e non dà accesso.
- **R14** Le scritture su `/api/authorities` si chiudono: i ruoli si gestiscono solo da R11.
- **R15** **Frontend**: pagina *Ruoli* con l'**albero**, numero di utenti, editor con scelta del padre e
  permessi raggruppati per area (solo quelli che il padre ha) e *Seleziona tutta l'area*. `/api/account` restituisce anche i permessi;
  `accountService.hasPermission()`, direttiva `*appHasPermission` e `data.permissions` sulle rotte.
  La gestione utenti mostra i nomi dei ruoli, non i codici.
- **R16** Ogni creazione, modifica, eliminazione e assegnazione si registra nel log di audit: chi,
  quando, quale ruolo, padre, permessi aggiunti e tolti.

### B9c — Gestione utenti delegata

- **R17** Permesso `users.manage`: chi lo ha può creare, disattivare e assegnare ruoli agli utenti da
  facciate `/api/v1/managed-users`. `/api/admin/users` resta solo per l'admin.
- **R18** **Chi gestisce chi** lo decide l'albero di R7a, controllato nel servizio:
  - si gestiscono solo utenti i cui ruoli stanno **tutti sotto** uno dei propri nell'albero, a
    qualsiasi livello; mai lo stesso ruolo, un ruolo fratello, un superiore o se stessi;
  - si assegnano solo ruoli che stanno sotto il proprio;
  - `users.manage` dice **se** si possono gestire utenti, l'albero dice **quali**;
  - gli amministratori gestiscono tutti, altri amministratori compresi, salvo l'ultimo (R4);
  - chi ha il solo `ROLE_USER` (i clienti registrati) lo gestisce solo un amministratore.
- **R19** Gli utenti non gestibili non compaiono nell'elenco e il loro dettaglio risponde `404`.

## Fuori ambito

- Ereditarietà automatica dei permessi, più padri per un ruolo, permessi negati, permessi a tempo.
- Permessi sul singolo dato (es. solo la propria sede): restano nei servizi del consumer
  (`sicurezza.md` §7).
- Permessi creati dall'interfaccia: senza codice che li controlla non proteggerebbero nulla.
- Invalidare i token al cambio della password.

## Criteri di accettazione

**B9a**
- **AC1** Con lo stesso token non scaduto: tolto `ROLE_ADMIN` → la richiesta successiva a
  `/api/admin/users` risponde `403`; account disattivato o cancellato → `401`; ruolo aggiunto → accesso subito.
- **AC2** Un token con `auth: ROLE_ADMIN` di un utente che nel database è `ROLE_USER` riceve `403`.
- **AC3** Eliminare, disattivare o declassare l'ultimo admin → `409`; due admin che si declassano a
  vicenda nello stesso momento → ne resta uno.
- **AC4** Dieci richieste consecutive dello stesso utente fanno al massimo una lettura dei ruoli dal database.

**B9b**
- **AC5** Un ruolo con il solo permesso `test.read` apre la facciata di test in lettura e riceve
  `403` in scrittura; togliendo il permesso al ruolo, `403` alla richiesta successiva.
- **AC6** Due ruoli assegnati allo stesso utente sommano i permessi.
- **AC6a** Un ruolo figlio con un permesso che il padre non ha → `422`; togliendo un permesso al
  padre, dopo conferma, lo perdono anche figli e nipoti.
- **AC6b** Un ruolo creato senza padre apre anche `/api/admin/**` e i CRUD generati; conta come
  amministratore per AC3. Senza la conferma esplicita → `422`.
- **AC6c** Spostare un ruolo sotto se stesso o un suo discendente → `422`, anche con due spostamenti
  simultanei che insieme farebbero un ciclo; eliminare un ruolo con figli → `409`.
- **AC7** Modificare o eliminare `ROLE_ADMIN` o `ROLE_USER` → `409`. Un permesso nuovo nel catalogo è
  subito dell'admin e di nessun altro.
- **AC8** Codice duplicato fra due contributor → l'avvio fallisce indicando il codice.
- **AC9** Un ruolo iniziale eliminato non ricompare al riavvio né dopo un aggiornamento.
- **AC10** Eliminare un ruolo assegnato a 3 utenti → `409` con `3`; con conferma, `204` e i 3 utenti
  restano attivi con `ROLE_USER`.
- **AC11** Il test di matrice di B7 accetta eccezioni per permesso e le verifica con un utente che lo
  ha e uno che non lo ha; un endpoint aperto e non dichiarato fa fallire il test.
- **AC12** Menu, rotte e pulsanti seguono i permessi; una rotta senza permesso porta ad accesso negato.
- **AC13** Un consumer aggiornato con `update-from-base`, senza contributor, si comporta come prima.

**B9c**
- **AC14** Con l'albero Admin → Responsabile → Capo sala → Cameriere, e Admin → Marketing: un
  Responsabile con `users.manage` gestisce capi sala e camerieri, ma non altri responsabili, il
  Marketing, gli admin, i clienti registrati né se stesso. Vale anche se il Marketing ha **gli stessi
  permessi** di un cameriere. Assegnare un ruolo che non sta sotto il proprio → `403`. Un utente
  Cameriere **e** Marketing non è gestibile dal Responsabile.

**Tutte**
- **AC15** Audit con autore e differenze, senza dati personali oltre al login; nessuna chiave i18n mancante.

## Design proposto

```
token JWT ──► convertitore ──► UserAccessService (cache) ──► authority della richiesta
              (solo il login)   utente attivo? ruoli          ROLE_C_7, invoices.read, …
                                ruoli → permessi
```

- **Dati**: `jhi_authority` e `jhi_user_authority` restano quelle di JHipster. Si aggiungono
  `app_role` (codice = chiave verso `jhi_authority`, nome unico, descrizione, padre verso `app_role`, `system`, versione per
  il lock ottimistico) e `app_role_permission` (ruolo, codice del permesso). L'entità `Authority`
  generata non si tocca. Le modifiche all'albero si eseguono una alla volta (lock), così non nascono cicli.
- **Ruoli amministratore**: il convertitore aggiunge `ROLE_ADMIN` alle authority di chi ha un ruolo in
  radice, così il codice generato non cambia.
- **Package** `security.access` nel core, senza dipendenze dal dominio.
- **Claim `auth`**: resta nel token per compatibilità, ma non decide nulla.

```java
@Bean
PermissionContributor invoicePermissions() {
    return registry -> registry.area("invoices").permission("read").permission("write");
}
```

### Come lo userebbe ristoWebApp

Adozione in uno step proprio, dopo il go-live. `PermissionService` di F7 (R16a) viene sostituito, e
*Staff* diventa un ruolo iniziale con `reservations.manage`. Permessi candidati:

| Area | Permessi |
|---|---|
| Prenotazioni | gestire le richieste · configurare sale e orari |
| Menù | segnare un piatto esaurito · modificare i menù |
| Offerte | creare e pubblicare · riscattare i codici in cassa |
| Sito | sezioni e avvisi · aspetto · dati del locale |
| Clienti | vedere · modificare |

Oggi `/api/v1/admin/**` richiede `ROLE_ADMIN` per percorso (F0): lo step dovrà aprire le singole aree
ai permessi, mantenendo chiuso tutto ciò che non è elencato.

## Impatti

| Area | Impatto | Riferimento |
|------|---------|-------------|
| API | nuovi `/api/v1/permissions`, `/api/v1/roles`, `/api/v1/managed-users`; `/api/account` con i permessi (additivo); scritture su `/api/authorities` chiuse | `docs/convenzioni-api.md` |
| Modello dati | due tabelle nuove in un changeset append-only (B8) | `docs/guida-entita-jdl.md` |
| Sicurezza | l'autenticazione dipende dal database a ogni richiesta; checklist e matrice aggiornate | `docs/sicurezza.md` §2, §7, §8 |
| Frontend | pagina *Ruoli*, gestione utenti, direttiva e guard; i file generati si toccano il meno possibile | `shared/auth`, `core/auth` |
| Starter AI/ML | nessuno | — |
| Consumer | nessuna modifica obbligatoria (AC13); test con token costruiti a mano senza utente nel database da adattare | `update-from-base` |

## Testi e chiavi i18n

| Chiave | en | it | Dove |
|--------|----|----|------|
| `roles.title` | Roles | Ruoli | pagina, menu |
| `roles.create` | New role | Nuovo ruolo | elenco |
| `roles.duplicate` | Duplicate | Duplica | elenco |
| `roles.system` | Built-in role: it can't be changed | Ruolo di sistema: non si può modificare | elenco |
| `roles.parent` | Parent role | Ruolo padre | editor |
| `roles.noParent` | None (administrator role) | Nessuno (ruolo amministratore) | editor |
| `roles.adminWarning` | This role can do everything, including managing the other administrators. Continue? | Questo ruolo può fare tutto, compreso gestire gli altri amministratori. Continuare? | conferma |
| `roles.cascade` | These roles will lose the permission too: {{ roles }} | Perderanno il permesso anche questi ruoli: {{ roles }} | conferma |
| `roles.hasChildren` | Move the roles below this one first. | Sposta prima i ruoli che stanno sotto questo. | elenco |
| `roles.selectArea` | Select the whole area | Seleziona tutta l'area | editor |
| `roles.unknownPermissions` | Some permissions no longer exist and are ignored. | Alcuni permessi non esistono più e vengono ignorati. | editor |
| `roles.deleteUsed` | {{ count }} users have this role. Delete it and remove it from them? | Questo ruolo è assegnato a {{ count }} utenti. Eliminarlo e toglierlo a tutti? | conferma |
| `error.lastAdmin` | At least one active administrator is required. | Deve restare almeno un amministratore attivo. | gestione utenti |
| `error.roleNotAssignable` | You can only assign roles below yours. | Puoi assegnare solo ruoli che stanno sotto il tuo. | gestione utenti |
| `permission.<area>.<azione>` | dal contributor | dal contributor | editor |

## Rischi e decisioni

| Id | Decisione | Raccomandazione | Alternativa |
|----|-----------|-----------------|-------------|
| D1 | Quando fare B9a | **Subito**, separata: è un problema di sicurezza già presente e San Pietro ne beneficia al go-live | Insieme a B9b, dopo il go-live: un collaboratore rimosso può restare dentro fino a 30 giorni |
| D2 | Quando fare B9b e B9c | **Dopo il go-live** di San Pietro: F7 usa il ruolo *Staff* | Prima di F7: il go-live si allontana |
| D3 | Chi crea i ruoli | **Solo l'admin** | Permesso delegabile: chi crea ruoli può arrivare a darsi tutto, servono più controlli |
| D4 | Permessi nel token o dal database | **Dal database, con cache**: effetto immediato | Token brevi con refresh: meno letture, ma effetto ritardato e login più complesso |
| D5 | Gerarchia | **Decisa dall'utente: albero dei ruoli** (R7a, R18), con padre scelto alla creazione; nessun padre = amministratore | Scartate: confronto dei permessi (non basta a definire una gerarchia), livelli numerici |

Rischi:
- **Convertitore del JWT:** un errore qui apre o chiude tutta l'app. Mitigato da AC1–AC2, dal test di
  matrice e dal rilascio di B9a da sola.
- **Database non raggiungibile:** le richieste autenticate falliscono. Oggi fallirebbero comunque
  quasi tutte, perché leggono dati.
- **Troppi permessi:** un elenco lungo confonde. Regola per i consumer: un permesso per compito reale,
  non uno per ogni endpoint.
- **Aggiornamenti di JHipster:** si modificano `UserService` e `AccountResource`, che sono generati. Da
  segnalare nella procedura di aggiornamento.

## Domande aperte

- [x] D1–D5: decise dall'utente il 2026-12-22.
