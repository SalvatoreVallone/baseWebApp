# B12 — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

Divisione in due PR secondo D3 = A. Prima di T4 e T8 va unito `claude/fix-difetti-ristowebapp`.

## B12a — Strumenti, sicurezza, agenti

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | `checkstyle-java.xml` con il solo controllo dei nomi qualificati, esecuzione `regole-java` in `pom.xml`, passo in `ci.yml` | coder | AC1, AC2 | — | [x] | Allegato A con una correzione all'XPath: un commento subito sopra la dichiarazione nascondeva il nome qualificato. l'Allegato A ora riporta quella corretta |
| T2 | Togliere i 23 nomi qualificati secondo R4 | coder | AC1, AC3 | T1 | [x] | 23 → 0. `CacheConfiguration` cambia struttura: stesse cache e durate |
| T3 | S1: sanificazione in `translate.directive.ts` con test; regole ESLint di R9 con le tre eccezioni | coder | AC7, AC11 | — | [x] | Le eccezioni ESLint nei template funzionano con `eslint-disable-next-line` e il motivo |
| T4 | S3 e S4: `@Valid` e vincoli su `KeyAndPasswordVM` e `PasswordChangeDTO`, nessuna ricerca con email nulla in `AccountResource` e `UserResource`; IT | coder | AC8, AC9 | — | [x] | Il limite della password resta a B11. Corretto anche `PUT /api/admin/users` senza email, stessa causa. Dopo la revisione `@NotEmpty` in `PasswordChangeDTO`: una password di soli spazi si può cambiare |
| T5 | `SecurityRulesTest` con le quattro regole e le prove negative; IT sul CSRF | coder | AC10, AC12 | T4 | [x] | Prove negative permanenti in `SecurityRulesSelfTest`; vietati anche `@NativeQuery`, JDBC di Spring, JPQL di Hibernate, method reference e `@CookieValue` |
| T6 | `tools/regole-java/completa-generato.mjs` con test `node --test` nel job *Backend*; script in `verifica-consumer.sh` | coder | AC5, AC6 | T1 | [x] | D1, S2. Dopo la revisione non tocca i metodi scritti a mano. Provato su un consumer: `verify` verde, rigenerazione senza differenze. L'AC5 si chiude in B12b, col controllo Javadoc attivo |
| T7 | Testi dell'Allegato B in agenti e skill; `guida-entita-jdl.md` §3 e §5, `create-app.md` §5, `sicurezza.md` §3 e §8 | coder | AC13 | T5, T6 | [x] | I testi sul Javadoc dicono che il controllo automatico arriva con B12b |
| T8 | Se D2 = A: default `/api/v1/admin/**` in `SecurityConfiguration`, `DEFAULT_RULES`, `ApiAuthorizationDefaultsIT` con una facciata di prova, `convenzioni-api.md` §7 | coder | AC14 | — | [x] | D2 = A. La matrice fallisce se un customizer troppo largo apre l'area admin |

## B12b — Javadoc

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T9 | Javadoc di `config`, `aop`, `management`, `security`, classe principale | coder | AC1, AC4 | T2 | [x] | Un commit |
| T10 | Javadoc di `domain`, `repository`, `service` con `dto` e `mapper` | coder | AC1, AC4 | T2, T4 | [x] | Un commit. Nei repository il Javadoc dice cosa succede con un argomento `null` |
| T11 | Javadoc di `web` | coder | AC1, AC4 | T2, T4 | [x] | Un commit. Corretti anche testi non veri: gli errori di `AccountResource` sono 400, non 500; `GET /api/users` è solo admin |
| T12 | Javadoc di starter e `consumer-check` | coder | AC1, AC4 | T1 | [x] | Un commit, nessuna release |
| T13 | Moduli Javadoc in `checkstyle-java.xml`; prove negative; confronto del bytecode | coder | AC1, AC2, AC4 | T9–T12 | [x] | 183 violazioni → 0. Dopo la revisione rifiuta anche i Javadoc vuoti, di soli tag o con `{@inheritDoc}` fuori da un override. Prove negative per ogni tipo, in produzione, interfacce, starter e test. 103 classi con `-g:none` identiche a quelle di B12a. Aggiornati anche CI, agenti, skill e documenti |
| T14 | Prova completa su un consumer: `create-app`, entità, script, `verify`, rigenerazione | coder | AC5, AC6, AC10 | T6, T13 | [x] | JDL di *Prove eseguite*: 54 violazioni → 0 dopo lo script, senza interventi a mano; `verify` verde (121 + 318 test, `SecurityRulesTest` compreso); rigenerazione senza differenze. Con il controllo più severo della revisione ancora 0 violazioni |

Nessun task per `etichette`: non ci sono chiavi nuove.

## Verifica finale (per ogni PR)

- [x] Comandi della skill `verifica` per le aree toccate, con esito riportato (B12a, 2026-12-27)
- [x] Controllo i18n senza chiavi mancanti (B12a, 2026-12-27)
- [x] Revisione del `revisore` senza punti bloccanti (B12a: nessun bloccante, punti segnalati corretti); in B12b legge i Javadoc, non solo l'esito del controllo

Per B12b:

- [x] Comandi della skill `verifica` per le aree toccate, con esito riportato (2026-12-27)
- [x] Controllo i18n senza chiavi mancanti (2026-12-27)
- [x] Revisione del `revisore`, che legge i Javadoc e non solo l'esito del controllo (2026-12-27: approvata, punti segnalati corretti)
