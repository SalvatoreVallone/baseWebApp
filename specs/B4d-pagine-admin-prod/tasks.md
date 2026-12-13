# B4d — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

La spec è **approvata** (2026-12-13): l'utente ha scelto le opzioni raccomandate (D1 = (b') +
`jhimetrics`, D2–D6 come in `analisi.md`).

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | `application-prod.yml`: esposizione `health,info,prometheus,metrics,jhimetrics`; commento aggiornato (perché `jhimetrics`, endpoint da non esporre mai, variabile `MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE` che sostituisce la lista) | coder | AC1, AC2, AC7 | — | [ ] | |
| T2 | Test backend di R8: esposizione letta da `application-prod.yml` (non duplicata); ADMIN 200 su `/management/jhimetrics`, 404 su `env`, `configprops`, `loggers`, `threaddump`, `liquibase`; anonimo 401 su `/management` e `/management/jhimetrics`. Preferire un contesto a fette senza Testcontainers (come `ForwardedHeadersIT`), così gira anche in locale | coder | AC7 | T1 | [ ] | Il test deve fallire con la lista di prod di prima di T1 (`jhimetrics` 404) |
| T3 | Servizio Angular degli endpoint esposti (R2): `GET /management` una volta, solo per ADMIN, `_links` → insieme di id; si azzera al cambio di account; errore = nessun endpoint, senza avvisi. Guard funzionale riusabile (R4) che reindirizza a `/404`. Spec di entrambi | coder | AC3, AC5, AC6 | — | [ ] | Verificare che il proxy di sviluppo inoltri `/management` |
| T4 | `navbar.html`/`navbar.ts`: voci Metrics, Configuration, Logs e API condizionate come in R3; `navbar.spec.ts` con discovery di prod (solo Metrics e Health tra le voci di management), di dev (tutte) e con `loggers` aggiunto (Logs visibile) | coder | AC1, AC4, AC5, AC6 | T3 | [ ] | |
| T5 | `admin.routes.ts`: guard di T3 su `metrics` (`jhimetrics`), `configuration` (`configprops`+`env`), `logs` (`loggers`), `docs` (profilo `api-docs` + `jhiopenapigroups`). `health` senza guard | coder | AC3, AC4 | T3 | [ ] | |
| T6 | Pagina Metrics (R5): `threaddump` chiamato solo se esposto; `metrics` mostrate anche senza; `jvm-threads` mostra `metrics.jvm.threads.unavailable` al posto di barre ed *Expand* quando i thread mancano. `metrics.spec.ts`: caso senza `threaddump` (niente richiesta, niente *Updating…* bloccato) e caso con | coder | AC2, AC4 | T3 | [ ] | La chiave arriva da T7; nel template il testo inglese di fallback |
| T7 | Chiave `metrics.jvm.threads.unavailable` della sezione *Testi e chiavi i18n* di `analisi.md`, in `en` e `it` (`metrics.json`) | etichette | AC2, AC13 | — | [ ] | In parallelo a T6. Se D3 cambia, chiudere senza modifiche |
| T8 | `metrics-modal-threads.html`: *Show/Hide Stacktrace* come `<button type="button" class="btn btn-link p-0 align-baseline">` con lo stesso `(click)` e gli stessi `<span>`; `metrics-modal-threads.spec.ts` verifica il cambio di stato al clic; grep di `javascript:` nei template a zero, riportato nella nota | coder | AC9 | — | [ ] | |
| T9 | `swagger-ui/index.html`: script inline spostato in un file JS nella stessa cartella, comportamento invariato; verifica in dev (pagina API, gruppo predefinito, "Try it out" autenticato). Annotare se `swagger-ui-bundle.js` sotto una CSP senza `'unsafe-eval'` dà errori (solo annotazione) | coder | AC10 | — | [ ] | `npm run lint` copre anche il JS nuovo |
| T10 | `smoke-test.sh` (R9): senza token `/management`, `/management/jhimetrics`, `/management/loggers` → 401 o 404; `swagger-ui/index.html` senza script inline (stesso controllo di `index.html`); shellcheck pulito | coder | AC8, AC10 | T1, T9 | [ ] | Esito nel job `image` della PR |
| T11 | Documentazione (R10): `sicurezza.md` §4 (riga *Actuator*, endpoint mai da esporre, rischi di `loggers`/`threaddump`, menu guidato dalla discovery), §7 (`loggers` per i consumer con dati sensibili); `deploy.md` §1.2 (riga `MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE`, facoltativa, sostituisce la lista e va ripetuta per intero; nel compose va aggiunta alla sezione `environment`) e §1.6 (controlli nuovi); `sviluppo-autonomo.md` §2.1 punto 6 e registro | coder | AC12 | T1, T10 | [ ] | Aggiornare `.claude/skills/leggi-docs/indice.md` solo se cambiano titoli di sezione |
| T12 | Verifica finale (skill `verifica`): backend `verify` (o i test di T2 se a fette), `npm run lint`, test Angular dei file toccati e poi `npm test`, `npm run webapp:build:prod`, `npm run prettier:check`, controllo i18n; rapporto con gli esiti | coder | AC4, AC7, AC9, AC13 | T1–T11 | [ ] | |

## Azioni dell'utente

| Id | Azione | AC | Dipende da | Stato |
|----|--------|----|------------|-------|
| U1 | Prova nel browser con il compose di produzione in locale: login admin, tutte le voci di *Amministrazione*, console senza violazioni CSP né avvisi d'errore; facoltativo: `loggers` aggiunto all'esposizione e voce Logs visibile | AC11, AC5 | T12 | [ ] |

## Verifica finale

- [ ] Comandi della skill `verifica` per le aree toccate, con esito riportato
- [ ] Controllo i18n senza chiavi mancanti
- [ ] Revisione del `revisore` senza punti bloccanti
- [ ] Prova dell'utente nel browser (U1)
