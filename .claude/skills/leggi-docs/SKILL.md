---
name: leggi-docs
description: "Leggere la documentazione del progetto (docs/, specs/, README dello starter) spendendo pochi token. Indice dei documenti, estrazione della sola sezione che serve, grep mirati invece che espansivi. Da usare prima di aprire qualunque documento in docs/ o specs/, e ogni volta che serve una regola, una decisione o lo stato della roadmap."
---

# Leggere la documentazione senza sprecare contesto

La documentazione è l'unica fonte di verità (`docs/`, `specs/`): questa skill non la duplica, insegna
a raggiungerne **solo il pezzo che serve**.

## Procedura

1. **Quale documento, quale sezione** → apri [`indice.md`](indice.md) (in questa cartella). Dice cosa
   contiene ogni documento e quando leggerlo.
2. **Struttura viva del documento** (titoli, numeri di riga, lunghezza delle sezioni):
   ```bash
   bash .claude/skills/leggi-docs/sezione.sh docs/sicurezza.md
   ```
3. **Solo la sezione utile** — il titolo è una sottostringa, senza distinzione di maiuscole:
   ```bash
   bash .claude/skills/leggi-docs/sezione.sh docs/sicurezza.md "4.1"
   bash .claude/skills/leggi-docs/sezione.sh docs/convenzioni-api.md "checklist"
   ```
   Estrae fino al titolo successivo di pari livello. Esempio reale: la §4.1 di `sicurezza.md` sono 48
   righe su 256.
4. **Non sai in che sezione sta?** grep su **un solo file noto**, poi estrai la sezione trovata:
   ```bash
   grep -n -i "rate limit" docs/sicurezza.md
   ```

## Regole

- Niente `Read` o `cat` di un documento intero sopra le ~80 righe: indice → sezione.
- Niente grep su tutto il repo per cercare un concetto della documentazione: i documenti sono pochi e
  l'indice dice dove guardare.
- Per una spec (`specs/<id>/`) vale lo stesso: `sezione.sh specs/<id>/analisi.md "criteri"`.
- Le sezioni citate nel codice (es. "vedi docs/sicurezza.md §5.2") si estraggono col numero: `"5.2"`.
- Se un'informazione **non c'è** nei documenti, dichiaralo: non dedurla e non inventarla.
- Quando un documento cambia struttura (nuovo documento, sezione rinominata), aggiorna `indice.md`
  nello stesso step.
