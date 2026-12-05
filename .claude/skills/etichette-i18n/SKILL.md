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
```

Exit code 1 se manca qualcosa. L'avviso "valori identici a 'en'" segnala testi probabilmente non
tradotti (frasi di almeno 3 parole uguali in due lingue): non blocca, va valutato.

Le voci lasciate identiche di proposito (termini tecnici) vanno in
[`eccezioni-i18n.json`](eccezioni-i18n.json), nella forma `{ "<lingua>": { "<chiave>": "<motivo>" } }`,
con un motivo scritto. Lo script le esclude dall'avviso e dichiara quante ne ha applicate. Rifiuta,
con un errore, le voci senza motivo (che quindi restano nell'avviso), e segnala in un avviso le
eccezioni non più valide: chiave sparita o valore non più identico a `en`, da rimuovere dal file.
Nessuno dei due casi cambia l'exit code.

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
  Eccezione da correggere: `login.messages.error.ratelimited` ("Attendi qualche minuto e riprova"),
  introdotta in B2b.
- Avvisi brevi con titolo in grassetto, come i messaggi esistenti: `<strong>Accesso non riuscito!</strong> ...`.
- Terminologia: riusare le parole già presenti (cercarle nel file della feature) invece di sinonimi.
