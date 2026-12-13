# B4f — Task

Legenda stato: `[ ]` da fare · `[~]` in corso · `[x]` fatto · `[!]` bloccato (motivo nella nota)

La spec è in **bozza**: i task valgono per l'opzione A con D2 = disattivare `build` (raccomandazioni
dell'analista). Se l'utente sceglie altrimenti, si riscrivono prima di partire.

| Id | Task | Proprietario | AC | Dipende da | Stato | Nota |
|----|------|--------------|----|------------|-------|------|
| T1 | `application-prod.yml`, sezione `management`: `info.git.enabled: false` e `info.build.enabled: false`, con un commento su perché (commit e branch pubblici), su `activeProfiles` e `display-ribbon-on-profiles` che restano per il frontend e sulla riattivazione dal deploy (`MANAGEMENT_INFO_GIT_ENABLED`), sconsigliata, con rimando a `sicurezza.md` §4. `application.yml` invariato | coder | AC1, AC2, AC4 | — | [ ] | |
| T2 | Test backend a fette, senza database, come `ProdManagementExposureIT`: estenderlo o creare `ProdManagementInfoIT`. Proprietà `management.info.*` lette da `application-prod.yml`; `git.properties` e `build-info.properties` di prova in `src/test/resources`, indicati con `spring.info.git.location` e `spring.info.build.location`; auto-configurazioni dell'endpoint `info` e dei contributor più `JHipsterInfoContributorConfiguration`. Casi: anonimo 200 con le sole chiavi `activeProfiles` e `display-ribbon-on-profiles` (AC1, AC2); configurazione comune senza override con `git` e `build` presenti (AC4) | coder | AC1, AC2, AC3, AC4 | T1 | [ ] | Nella nota: esito del test con l'override di T1 rimosso, che deve fallire (AC3) |
| T3 | `smoke-test.sh`: controllo nuovo, `/management/info` senza token → 200, il corpo contiene `"activeProfiles"` e non contiene `"git"` né `"build"`; messaggi `ok`/`fail` nello stile esistente; shellcheck pulito | coder | AC6 | T1 | [ ] | Esito: in locale sul compose di prod (18/18) e nel job `image` della PR |
| T4 | Documentazione: `sicurezza.md` §4 (cosa pubblica `/management/info` in prod; rischi residui: profili attivi, proprietà `info.*`/`INFO_*` pubbliche, riattivazione con `MANAGEMENT_INFO_*_ENABLED`); `deploy.md` §1.2 (variabili facoltative, sconsigliate, e versione in esecuzione dal tag `sha-<7>` o dal digest) e §1.6 (controllo nuovo); `sviluppo-autonomo.md` riga B4f e registro | coder | AC7 | T1, T3 | [ ] | Aggiornare `.claude/skills/leggi-docs/indice.md` solo se cambiano titoli di sezione |
| T5 | Verifica finale (skill `verifica`): test di T2 (o `verify`), `npm test` per confermare che il frontend non cambia; prova nel browser sull'immagine `-Pprod` col compose di produzione: home da anonimo senza redirect a `/login` né avvisi, nessun nastro, navbar `v<project.version>`; login admin con il menu *Amministrazione* come in B4d; `curl` anonimo di `/management/info` riportato nella nota | coder | AC5, AC6 | T1–T4 | [ ] | `git diff --stat src/main/webapp/app` vuoto (AC5) |

## Verifica finale

- [ ] Comandi della skill `verifica` per le aree toccate, con esito riportato
- [ ] Controllo i18n senza chiavi mancanti (nessuna chiave nuova attesa)
- [ ] Revisione del `revisore` senza punti bloccanti
