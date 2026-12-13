---
name: etichette-i18n
description: "Controllo e installazione delle etichette e dei messaggi i18n di baseWebApp e delle webapp consumer — script deterministico che trova chiavi mancanti, disparità fra lingue, chiavi dinamiche e testi non tradotti, più le regole per aggiungere le traduzioni nel posto e nel tono giusti. Da usare quando uno sviluppo introduce testi visibili o messaggi."
---

# Etichette e messaggi i18n

## Dove stanno

- **Frontend**: `src/main/webapp/i18n/<lingua>/<feature>.json`, un file per area (`login.json`,
  `user-management.json`, ...), unito per lingua in fase di build. Lingue da `.yo-rc.json`
  (`en` nativa, `it`).
- **Backend**: `src/main/resources/i18n/messages_<lingua>.properties` (più `messages.properties` di
  fallback), usati da template Thymeleaf (`#{email.activation.title}`) e mail.
- Le chiavi `error.*` restituite dal backend nel problem+json (es. `ErrorConstants`) sono chiavi del
  **frontend**: le traduce Angular.

## Controllo (sempre per primo, costa poche righe di output)

```bash
node .claude/skills/etichette-i18n/controlla-i18n.mjs            # mancanti, parità, dinamiche, non tradotte
node .claude/skills/etichette-i18n/controlla-i18n.mjs --inutilizzate   # in più: chiavi mai usate (rumoroso)
node .claude/skills/etichette-i18n/controlla-i18n.mjs --rigoroso       # come in CI: blocca anche gli avvisi
```

Exit code 1 se manca qualcosa. L'avviso "valori identici a 'en'" segnala testi probabilmente non
tradotti: **ogni** valore uguale in due lingue, di qualunque lunghezza ("Refresh list" come "ID").
Senza opzioni non blocca, va valutato: o si traduce, o si registra un'eccezione motivata.

Le voci lasciate identiche di proposito vanno nel file di eccezioni **del progetto analizzato**,
`src/main/webapp/i18n/eccezioni-i18n.json` (accanto ai testi, non finisce nel bundle), nella forma
`{ "<lingua>": { "<chiave>": "<motivo>" } }`, nell'ordine dei file `it`. Lo script le esclude
dall'avviso e dichiara quante ne ha applicate. Rifiuta, con un errore, le voci senza motivo (che quindi
restano nell'avviso), e segnala in un avviso le eccezioni non più valide: chiave sparita o valore non
più identico a `en`, da rimuovere dal file. Un progetto senza il file non ha eccezioni: vede l'avviso
completo.

Motivi standard (stesso testo per tutte le voci dello stesso gruppo, da
`specs/B3e2-testi-brevi/analisi.md`):

- Nome proprio di prodotto o servizio
- Sigla o abbreviazione uguale in italiano
- Parola inglese d'uso corrente in italiano, già usata negli altri testi italiani
- Termine tecnico lasciato in inglese, coerente con le voci vicine dello stesso blocco
- Termine di dominio di Spring Security, lasciato in inglese e al maschile come deciso in B3e
- Nome di uno stato o di un campo dei thread della JVM (Thread.State, ThreadInfo)
- Percentile, notazione statistica uguale in italiano

Con `--rigoroso` l'exit code è 1 anche se l'avviso sui valori identici, le eccezioni rifiutate o
quelle non più valide non sono vuoti; l'ultima riga dice quale regola ha fallito. Le chiavi dinamiche
non incidono mai sull'exit code. La CI (job `frontend` di `.github/workflows/ci.yml`, passo
"Controllo i18n") lo esegue con `--rigoroso`: una chiave nuova con valore identico a `en` va tradotta
o registrata prima della PR.

## Come si aggiunge una chiave

1. Nel file della **feature** giusta, nella stessa posizione in **tutte** le lingue.
2. Struttura annidata come le chiavi vicine (`login.messages.error.ratelimited`).
3. Valore inglese = il testo di fallback scritto nel template.
4. Mai rinominare o cancellare chiavi esistenti senza che la spec lo chieda: altri template (o la
   rigenerazione di JHipster) possono usarle.
5. Chiavi dinamiche: aggiungere **tutte** le varianti possibili e dirlo nel rapporto.
6. Rieseguire il controllo: deve tornare a zero mancanti.

## Tono dell'italiano (ricavato dalle traduzioni esistenti)

- Possessivi in seconda persona: "il **tuo** account", "la **tua** password".
- Istruzioni in forma **impersonale**: "Si prega di controllare le credenziali e riprovare."
  **Niente imperativo** ("Controlla", "Attendi").
- Avvisi brevi con titolo in grassetto, come i messaggi esistenti: `<strong>Accesso non riuscito!</strong> ...`.
- Terminologia: riusare le parole già presenti (cercarle nel file della feature) invece di sinonimi.
