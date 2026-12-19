# Changelog

Tutte le modifiche rilevanti di `ai-ml-integration-starter` sono registrate in questo file.

Il formato segue [Keep a Changelog](https://keepachangelog.com/it-IT/1.1.0/) e il progetto adotta il
[Versionamento Semantico](https://semver.org/lang/it/). Finché la versione è `0.x` l'API non è ancora
stabile: anche una versione minor può contenere modifiche incompatibili, sempre segnalate qui.

## [Unreleased]

### Modificato

- Parent Spring Boot da 4.1.3 a 4.2.1, la stessa versione dell'applicazione base aggiornata a
  JHipster 9.5. Nessun cambio di API dello starter.

## [0.1.0] - 2026-12-08

Prima release pubblicata su Maven Central, con coordinate
`io.github.salvatorevallone.basewebapp:ai-ml-integration-starter:0.1.0`.

### Aggiunto

- Contratto dei provider di inferenza pluggable: `InferenceProvider`, `InferenceRequest`,
  `InferenceResponse`, `Prediction` e `InferenceProviderRegistry` (scelta per task o per nome, con
  provider di default).
- Adapter REST verso servizi di inferenza (`RestInferenceProvider`), uno per ogni chiave sotto
  `platform.ai.rest`, con timeout e header della chiave API configurabili.
- Provider mock (`MockInferenceProvider`), attivo per default e da spegnere in produzione con
  `platform.ai.mock.enabled=false`.
- Auto-configuration di Spring Boot con le proprietà `platform.ai.*` e i relativi metadati per gli IDE.
- Jar dei sorgenti e del javadoc, artefatti firmati con GPG, licenza Apache-2.0.

[Unreleased]: https://github.com/SalvatoreVallone/baseWebApp/compare/starter-v0.1.0...main
[0.1.0]: https://github.com/SalvatoreVallone/baseWebApp/tree/starter-v0.1.0
