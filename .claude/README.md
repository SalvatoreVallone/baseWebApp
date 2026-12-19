# Agenti e skill per lo sviluppo guidato da spec (SDD)

Questa cartella organizza il lavoro su **baseWebApp** e sulle **webapp che la usano come framework**
in agenti con ruoli separati, che possono lavorare in parallelo. La documentazione resta in `docs/`
(unica fonte di verità): qui ci sono gli strumenti per usarla bene.

## Flusso

```
richiesta ──► analista ──► specs/<ID>-<slug>/ (bozza) ──► approvazione dell'utente
                                                             │
                                        ┌────────────────────┴────────────────────┐
                                        ▼                                         ▼
                                      coder                                  etichette
                               codice e test                        traduzioni (in parallelo)
                                        └────────────────────┬────────────────────┘
                                                             ▼
                                                         revisore ──► correzioni ──► PR
```

Il workflow del repo non cambia (`docs/sviluppo-autonomo.md`): un branch per step, PR revisionata e
mergiata dall'utente. Gli agenti non fanno commit, push né PR: li fa la sessione principale.

## Agenti (`agents/`)

| Agente | Ruolo | Scrive in | Skill che usa |
|--------|-------|-----------|---------------|
| `analista` | Dalla richiesta alla spec: requisiti, criteri di accettazione, impatti, task | `specs/**` | `leggi-docs`, `spec-sdd`, `etichette-i18n` (tono) |
| `coder` | Implementa i task della spec approvata, o un fix piccolo senza spec | codice, test, configurazione | `stile-codice`, `leggi-docs`, `verifica` |
| `etichette` | Controlla e installa le chiavi i18n in tutte le lingue | `src/main/webapp/i18n/**`, `src/main/resources/i18n/**` | `etichette-i18n` |
| `revisore` | Revisiona rispetto a spec, stile e verifiche; non modifica nulla | — | `stile-codice`, `verifica`, `etichette-i18n` |

## Skill (`skills/`)

| Skill | A cosa serve |
|-------|--------------|
| `leggi-docs` | Leggere la documentazione per sezioni: indice dei documenti + `sezione.sh`, invece di file interi e grep sul repo |
| `stile-codice` | Convenzioni Java e Angular ricavate dal codice reale; si estende con le convenzioni che approvi |
| `verifica` | Definition of Done in comandi eseguibili, gate di sicurezza, cosa si verifica solo in CI |
| `spec-sdd` | Formato, stati e tracciabilità delle spec; chi scrive cosa |
| `etichette-i18n` | Script di controllo i18n + regole per aggiungere traduzioni nel tono giusto |

## Come si usa

- **Partire da un'idea**: "usa l'agente analista per <feature>". Rivedi la spec, rispondi alle domande
  aperte e porta lo stato ad `approvata`.
- **Implementare**: "usa il coder sui task T1–T3 di specs/<id>" e, in parallelo, "usa l'agente etichette
  su specs/<id>".
- **Rivedere**: "usa il revisore sul branch corrente per specs/<id>".
- **Fix piccolo, senza spec**: "usa il coder per <problema>" (CI rossa, bug con causa chiara,
  refuso, patch di una dipendenza). Criteri e punto di uscita verso l'analista in
  [`agents/coder.md`](agents/coder.md); la revisione è facoltativa ma consigliata se il fix tocca
  sicurezza o codice generato.
- Le skill si caricano da sole quando la descrizione corrisponde al lavoro; si possono anche citare.

## Parallelismo: la regola che evita i conflitti

Ogni agente ha i **suoi** file (tabella sopra): coder ed etichette lavorano sulla stessa spec senza
toccare gli stessi file. Due spec diverse in parallelo vanno su **branch e worktree separati**, una
sessione ciascuna.

## Consumer

Una webapp che usa la base nasce con `tools/create-app/create-app.mjs` (B5), che copia anche questa
cartella (rinominando solo il package Java) e prepara la sezione *Consumer* di
`skills/leggi-docs/indice.md`. Il consumer adatta poi solo quella sezione (i suoi documenti di
dominio) e, se servono, le *Convenzioni aggiunte* di `stile-codice`. Agenti, script e regole del
framework restano gli stessi, e i loro aggiornamenti arrivano con
`tools/create-app/update-from-base.mjs`, lanciato dal checkout della base. Procedura:
[`docs/create-app.md`](https://github.com/SalvatoreVallone/baseWebApp/blob/main/docs/create-app.md) della base.

## Limiti noti

- Gli script girano con Node (`nvm use --lts`) e Bash; la prima esecuzione può chiedere il permesso:
  per gli agenti in parallelo conviene pre-autorizzarli nelle impostazioni del progetto.
- Gli IT con Testcontainers si verificano solo in CI (skill `verifica`).
