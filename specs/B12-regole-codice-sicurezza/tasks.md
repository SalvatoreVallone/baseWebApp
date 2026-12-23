# B12 — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

Divisione in due PR secondo D3 = A. Prima di T4 e T8 va unito `claude/fix-difetti-ristowebapp`.

## B12a — Strumenti, sicurezza, agenti

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | `checkstyle-java.xml` con il solo controllo dei nomi qualificati, esecuzione `regole-java` in `pom.xml`, passo in `ci.yml` | coder | AC1, AC2 | — | [ ] | Allegato A |
| T2 | Togliere i 23 nomi qualificati secondo R4 | coder | AC1, AC3 | T1 | [ ] | `CacheConfiguration` cambia struttura: stesse cache e durate |
| T3 | S1: sanificazione in `translate.directive.ts` con test; regole ESLint di R9 con le tre eccezioni | coder | AC7, AC11 | — | [ ] | |
| T4 | S3 e S4: `@Valid` e vincoli su `KeyAndPasswordVM` e `PasswordChangeDTO`, nessuna ricerca con email nulla in `AccountResource` e `UserResource`; IT | coder | AC8, AC9 | — | [ ] | Il limite della password resta a B11 |
| T5 | `SecurityRulesTest` con le quattro regole e le prove negative; IT sul CSRF | coder | AC10, AC12 | T4 | [ ] | La regola 1 fallisce finché manca T4 |
| T6 | `tools/regole-java/completa-generato.mjs` con test `node --test` nel job *Backend*; script in `verifica-consumer.sh` | coder | AC5, AC6 | T1 | [ ] | D1. S2 compreso. L'AC5 si chiude in B12b, col controllo Javadoc attivo |
| T7 | Testi dell'Allegato B in agenti e skill; `guida-entita-jdl.md` §3 e §5, `create-app.md` §5, `sicurezza.md` §3 e §8 | coder | AC13 | T5, T6 | [ ] | Se la PR di B12b non segue subito, i testi sul Javadoc vanno lì |
| T8 | Se D2 = A: default `/api/v1/admin/**` in `SecurityConfiguration`, `DEFAULT_RULES`, `ApiAuthorizationDefaultsIT` con una facciata di prova, `convenzioni-api.md` §7 | coder | AC14 | — | [ ] | |

## B12b — Javadoc

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T9 | Javadoc di `config`, `aop`, `management`, `security`, classe principale | coder | AC1, AC4 | T2 | [ ] | un commit |
| T10 | Javadoc di `domain`, `repository`, `service` con `dto` e `mapper` | coder | AC1, AC4 | T2, T4 | [ ] | un commit |
| T11 | Javadoc di `web` | coder | AC1, AC4 | T2, T4 | [ ] | un commit; metà è `ExceptionTranslator` |
| T12 | Javadoc di starter e `consumer-check` | coder | AC1, AC4 | T1 | [ ] | un commit; nessuna release |
| T13 | Moduli Javadoc in `checkstyle-java.xml`; prove negative; confronto del bytecode | coder | AC1, AC2, AC4 | T9–T12 | [ ] | |
| T14 | Prova completa su un consumer: `create-app`, entità, script, `verify`, rigenerazione | coder | AC5, AC6, AC10 | T6, T13 | [ ] | Con il JDL di *Prove eseguite*, più ricco di quello della guida |

Nessun task per `etichette`: non ci sono chiavi nuove.

## Verifica finale (per ogni PR)

- [ ] Comandi della skill `verifica` per le aree toccate, con esito riportato
- [ ] Controllo i18n senza chiavi mancanti
- [ ] Revisione del `revisore` senza punti bloccanti; in B12b legge i Javadoc, non solo l'esito del controllo
