---
name: spec-sdd
description: "Formato e ciclo di vita delle specifiche per lo sviluppo guidato da spec (SDD) di baseWebApp e delle webapp consumer — dove stanno, quali file, stati, collegamento fra criteri di accettazione, task e test, e chi può scrivere cosa. Da usare per scrivere una spec (analista), implementarla (coder) o revisionarla (revisore)."
---

# Specifiche (SDD)

Ogni sviluppo parte da una spec approvata dall'utente. Unica eccezione: i **fix piccoli**, con i
criteri della modalità 2 di `.claude/agents/coder.md`; appena un fix richiede una scelta, torna qui. La spec è il contratto fra gli agenti: il coder
implementa i task, il revisore verifica i criteri di accettazione, l'agente etichette installa le
chiavi elencate.

## Dove

```
specs/<ID>-<slug>/
  analisi.md   # cosa e perché: requisiti, criteri di accettazione, impatti, rischi (analista)
  tasks.md     # come: task atomici con proprietario e stato (analista li crea, gli altri li spuntano)
```

- `<ID>`: lo step di roadmap (`B4`, `S0`) o, per le feature dei consumer, `F<n>` progressivo.
- Template in [`template/`](template/): si copiano, non si inventa un formato nuovo.

## Stati (in testa ad `analisi.md`)

`bozza` → `approvata` (solo l'utente) → `in sviluppo` → `in review` → `chiusa` (dopo il merge).
Il coder **non parte** su una spec in `bozza`.

## Regole di tracciabilità

- Ogni criterio di accettazione ha un id (`AC1`, `AC2`, ...) ed è **verificabile**: dice cosa si
  osserva, non cosa si spera.
- Ogni task cita gli AC che soddisfa e ha **un solo proprietario**: `coder` o `etichette`.
- Ogni AC è coperto da almeno un test o da una verifica dichiarata nel task.
- Le chiavi i18n nuove si elencano in `analisi.md` (sezione *Testi e chiavi i18n*) con la proposta di
  testo nelle lingue del progetto: è l'input dell'agente `etichette`.
- Le domande aperte si scrivono nella sezione apposita: **non** si risolvono inventando.

## Framework o consumer?

La spec dichiara dove cade il lavoro: *framework* (baseWebApp: core, starter, convenzioni) o
*consumer* (una webapp che la usa). Se una feature di un consumer richiede di cambiare il framework,
quella parte diventa una spec separata nel repo della base.

## Proprietà dei file (per lavorare in parallelo)

| Agente | Scrive in |
|--------|-----------|
| analista | `specs/**` |
| coder | codice e test (`src/main/java`, `src/test`, `src/main/webapp/app`, `starters/`), configurazione; in `tasks.md` solo lo stato dei propri task |
| etichette | `src/main/webapp/i18n/**`, `src/main/resources/i18n/**`; in `tasks.md` solo lo stato dei propri task |
| revisore | niente: legge e riporta |

Così coder ed etichette lavorano sulla stessa spec **in parallelo** senza toccare gli stessi file. Due
spec diverse in parallelo vanno su branch e worktree separati.
