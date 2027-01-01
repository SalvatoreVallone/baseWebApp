---
name: verifica
description: "Controlli che uno sviluppo deve superare prima della PR — Definition of Done, gate di sicurezza e comandi esatti di verifica per backend, frontend, starter e i18n, con cosa ciascuno intercetta e cosa si può verificare solo in CI. Da usare a fine implementazione (coder) e in revisione (revisore)."
---

# Verifica di uno sviluppo

Riassume la Definition of Done di `docs/sviluppo-autonomo.md` §4 in comandi eseguibili. Si eseguono
**solo i controlli delle aree toccate**, e si riporta l'esito vero, rosso compreso.

## Comandi, per area

| Area toccata | Comando | Cosa intercetta |
|--------------|---------|-----------------|
| Backend | `./mvnw -ntp -Dskip.installnodenpm -Dskip.npm verify` | Compilazione, test unitari, **modernizer**, enforcer, repackage, IT. Usare `verify`, **non** `test`: modernizer gira solo qui (lezione di B2c1) |
| Backend, solo IT eseguibili senza Docker | aggiungere `-Dit.test='TokenAuthenticationIT,TokenAuthenticationSecurityMetersIT,ApiAuthorizationDefaultsIT,ApiAuthorizationCustomizerIT,ApiAuthorizationMatrixSelfTestIT' -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false` | I contesti a fette, gli unici IT verificabili su questa macchina |
| Backend, nohttp | `./mvnw -ntp checkstyle:check` | URL `http://` vietati |
| Regole Java | `./mvnw -ntp checkstyle:check@regole-java` | Javadoc assenti o incompleti nel codice di produzione e nomi di classe qualificati, starter compresi; i nomi anche nei test (B12). Gira anche in `verify` |
| Script `tools/regole-java` | `node --test tools/regole-java/*.test.mjs` | Il completamento del codice generato da JHipster (B12) |
| `smoke-test.sh` | `node --test tools/deploy/*.test.mjs` | Il controllo sugli script inline, dati strutturati ammessi, e quelli sull'accesso con provider esterni (B13) |
| Liquibase (changelog, `master.xml`, entità o JDL toccati) | `node tools/liquibase/controlla-append-only.mjs --base origin/main`; se si tocca lo script, `node --test tools/liquibase/*.test.mjs` | Changelog o CSV già in `main` modificati, cancellati o rinominati, righe tolte da `master.xml` (B8; in CI è un passo del job *Backend*). La coerenza fra schema ed entità la verificano `SchemaEntitaCoerenzaIT` e `hbm2ddl validate` dentro `verify` (`docs/guida-entita-jdl.md` §3.4) |
| Lint (sempre, se si tocca un file JS/TS ovunque nel repo) | `npm run lint` | È `eslint .` sull'**intero repo**, lo stesso che la CI esegue come `pretest`: regole TS strict **e Prettier** sui file JS/TS, anche fuori da `src/` (es. gli script in `.claude/`). Non sostituirlo con `npx eslint <cartella>`: lezione di B3c, la CI è fallita su un file che quel comando non copriva |
| Frontend | `npx ng test --no-watch --include "**/<nome>.spec.ts"` | I test del componente toccato; tutta la suite con `npm test` |
| Frontend | `npm run webapp:build:prod` | Build di produzione |
| Formattazione | `npm run prettier:check` | Copre `src/**` e i `*.md` di radice, **non** `docs/` né `.claude/`: lì i Markdown sono scritti a mano, e il JS/TS lo controlla `npm run lint` |
| i18n | `node .claude/skills/etichette-i18n/controlla-i18n.mjs --rigoroso` | Chiavi mancanti in una lingua, disparità, chiavi dinamiche; con `--rigoroso` (come il passo "Controllo i18n" della CI) anche valori `it` identici a `en` senza eccezione motivata ed eccezioni rifiutate o non più valide |
| Starter | `./mvnw -ntp -f starters/ai-ml-integration-starter/pom.xml verify` | Test dello starter, jar dei sorgenti e del javadoc (doclint attivo) |
| Starter, release (pom, profilo `release`, script o workflow di release toccati) | `bash starters/ai-ml-integration-starter/release-dry-run.sh <dir>` poi `bash starters/consumer-check/consumer-check.sh <versione> <dir>`; shellcheck dei tre script (`release-check.sh`, `release-dry-run.sh`, `consumer-check.sh`) | Come il job `Starter AI/ML (prova della release)` di `ci.yml`: bundle firmato con chiave effimera e non caricato, metadati del pom pubblicato, consumer con `.m2` vuoto. Serve `gpg`. La pubblicazione vera si verifica solo dopo il merge, dal tag (README dello starter, `Procedura di una release`) |

Node: sulla macchina locale non è nel PATH di default (`export NVM_DIR="$HOME/.nvm"; . "$NVM_DIR/nvm.sh"; nvm use --lts`);
nella sessione cloud Node 22 è già nel PATH e `node_modules` si installa con `npm ci --ignore-scripts`.

## Cosa si verifica solo in CI

Gli IT con Testcontainers (`*IT` con `@IntegrationTest`) richiedono Docker.

- **Macchina locale:** Docker assente, `verify` si ferma lì. Va **dichiarato** nella PR, e l'esito si
  legge nel run della PR (`docs/sviluppo-autonomo.md` §4).
- **Sessione cloud:** il client Docker c'è ma il daemon va avviato (`dockerd` in background, poi
  `docker info`); dopo, `verify` completo, compose e smoke test girano in locale. Strumenti non
  installati (shellcheck, actionlint) si usano dalle loro immagini (`koalaman/shellcheck:stable`,
  `rhysd/actionlint`).
- **Solo in CI, ovunque:** run sul runner di GitHub, scansione Trivy dell'immagine della PR (in locale
  serve Trivy installato, vedi `docs/sicurezza.md` §5), pubblicazione dell'immagine su GHCR (dopo il merge),
  pubblicazione dello starter su Maven Central (dopo il merge, dal tag `starter-vX.Y.Z`).

## Gate di sicurezza (da `docs/sicurezza.md` §8, più le lezioni degli step)

- [ ] Nessuna query nativa o concatenata.
- [ ] `SecurityRulesTest` verde: corpi validati, `@PreAuthorize` su tutti gli endpoint del controller o su
      nessuno, niente SQL grezzo, niente cookie (B12).
- [ ] Endpoint con `Sort`/`Pageable` aperto a non admin: elenco ammesso delle proprietà.
- [ ] Ogni endpoint nuovo ha un controllo d'accesso esplicito; default `ROLE_ADMIN` su `/api/**`
      e `/api/v1/admin/**` (B12), autenticato sul resto di `/api/v1/**` (B7). Ogni endpoint con accesso diverso dal default (aperto con un
      customizer o chiuso con `@PreAuthorize`) è dichiarato in `exceptions()` della sottoclasse di
      `AbstractApiAuthorizationMatrixIT`, e il test della matrice è verde (`ApiAuthorizationMatrixIT`
      richiede Docker; la prova a fette `ApiAuthorizationMatrixSelfTestIT` no).
- [ ] Ogni entità del JDL ha `@EntityAuthority(ROLE_ADMIN)`: `JdlEntityAuthorityTest` verde (B7).
- [ ] Nessun `innerHTML` / `bypassSecurityTrust` alimentato da input utente (ESLint li vieta, B12):
      un `eslint-disable` nuovo ha un motivo valido.
- [ ] Nessun segreto committato; valori di produzione da variabili d'ambiente.
- [ ] Nessun token, key, password, email o PII nei messaggi di log.
- [ ] Se si introduce autenticazione via cookie, CSRF riattivato.
- [ ] Dati sensibili: isolamento per utente verificato da test.
- [ ] Dipendenze nuove: nessuna vulnerabilità High/Critical (`npm audit --omit=dev --audit-level=high`).
- [ ] Dipendenze Maven o immagine toccate: nel run della PR la scansione Trivy dell'immagine è verde
      (bloccante su CRITICAL/HIGH con fix) e il riepilogo di dependency-check non mostra High/Critical
      nuove (informativo). Comandi locali in `docs/sicurezza.md` §5.

## Formato del rapporto di verifica

```
Verifiche eseguite
- <comando>: <esito> (<numeri: test, violazioni>)
Non eseguibili qui
- <cosa>: <perché> → <dove si verifica>
Gate di sicurezza: <ok | punti aperti>
```
