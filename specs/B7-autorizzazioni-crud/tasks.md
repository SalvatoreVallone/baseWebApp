# B7 — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

Spec **approvata** il 2026-12-19 con D1–D4 come raccomandato: i task valgono così come sono.

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | Interfaccia `ApiAuthorizationCustomizer` in `com.basewebapp.security`, con Javadoc su posizione delle regole, divieto di `anyRequest()` ed esempio | coder | AC5, AC6 | — | [ ] | |
| T2 | `SecurityConfiguration.filterChain`: matcher espliciti `/api/account/**` autenticato e `GET /api/users` `ROLE_ADMIN` (D2); applicazione dei bean `ApiAuthorizationCustomizer` (`ObjectProvider`, `orderedStream()`) dopo le regole di framework; `/api/v1/**` autenticato; `/api/**` da `authenticated()` a `hasAuthority(ADMIN)`. Commenti nello stile esistente (`Hardening B7 — vedi docs/sicurezza.md`). Aggiornare `SecurityConfigurationSlice` se cambia l'elenco dei collaboratori | coder | AC1–AC4, AC6, AC8 | T1 | [ ] | Ordine esatto nella sezione *Design* di `analisi.md` |
| T3 | Controller di test in `src/test` (sul modello di `ExceptionTranslatorTestController`): `TestEntityResource` su `/api/test-entities` con i cinque metodi e nessuna annotazione di sicurezza; `TestPublicApi` `@ApiV1` su `/test-public` | coder | AC1, AC4, AC5 | — | [ ] | Esclusi dall'app: solo nel contesto di test |
| T4 | IT di sicurezza: AC1 (matrice anonimo/user/admin sul CRUD di test), AC4, AC5 con un customizer di test, AC6 con un customizer che prova ad aprire `/api/admin/**`, test d'avvio che fallisce con un customizer che usa `anyRequest()`. Senza database se il contesto a fette basta | coder | AC1, AC4, AC5, AC6 | T2, T3 | [ ] | Nella nota: esito con la riga `/api/**` riportata ad `authenticated()`, che deve far fallire AC1 |
| T5 | `AbstractApiAuthorizationMatrixIT` riusabile (enumerazione di `RequestMappingHandlerMapping`, valori fittizi per le variabili di percorso, tabella framework + eccezioni + default) e sottoclasse concreta della base | coder | AC7 | T2, T3 | [ ] | Nella nota: prova con un customizer che apre un endpoint non dichiarato → il test fallisce con metodo e percorso |
| T6 | Verifica di non regressione: `AccountResourceIT`, `AuthenticateControllerIT`, `PublicUserResourceIT`, `UserResourceIT`, `AuthorityResourceIT`, `VersionResourceTest`, `LoginRateLimitIT` verdi senza modifiche | coder | AC2, AC3, AC8 | T2 | [ ] | Se uno va toccato, motivarlo qui |
| T7 | Frontend: guard con `authorities: [Authority.ADMIN]` sul ramo `entities/entity.routes` in `app.routes.ts` (provare `canMatch` e `canActivate`, scegliere quella che non interferisce con home ed `errorRoute`, motivare nella nota); menu *Entities* in `navbar.html` con `*jhiHasAnyAuthority="'ROLE_ADMIN'"`; test Vitest su route e navbar | coder | AC9 | — | [ ] | `entity.routes.ts` e `<entità>.routes.ts` non toccati |
| T8 | Prova di rigenerazione (non in CI): su una copia del repo, `jhipster jdl` con un'entità di prova (es. `Customer` della guida), poi AC1 sulla sua rotta `/api/customers` e AC9 su `/customer`; esito nella nota | coder | AC10 | T2, T7 | [ ] | |
| T9 | Documentazione: `convenzioni-api.md` §1.2 (CRUD generati admin-only), §6 (checklist: aprire con un customizer o `@PreAuthorize`), §7 (access control); `guida-entita-jdl.md` §4 (sostituire "coperto dai matcher di sicurezza esistenti") e §5 (eccezioni nel test di matrice); `sicurezza.md` §2 (riga access control), §8 (voce di checklist sul test di matrice); `sviluppo-autonomo.md` riga B7, §2.1 e registro; `piattaforma-base.md` §4 riga B7 | coder | AC11 | T1–T8 | [ ] | Aggiornare `.claude/skills/leggi-docs/indice.md` solo se cambiano titoli di sezione |
| T10 | Skill `stile-codice` (*Convenzioni aggiunte*) e `verifica`: nuovo endpoint → regola esplicita o eccezione nel test di matrice | coder | AC11 | T5 | [ ] | Solo se l'utente approva l'aggiunta alle convenzioni |
| T11 | Verifica finale (skill `verifica`): `./mvnw -Dskip.installnodenpm -Dskip.npm verify`, `npm run lint`, `npm run prettier:check`, `npm test`; prova nel browser con utente `user` (menu *Entities* assente, `/authority` → accesso negato) e `admin` (tutto come prima) | coder | AC1–AC9 | T1–T10 | [ ] | |

## Verifica finale

- [ ] Comandi della skill `verifica` per le aree toccate, con esito riportato
- [ ] Controllo i18n senza chiavi mancanti (nessuna chiave nuova attesa)
- [ ] Revisione del `revisore` senza punti bloccanti
