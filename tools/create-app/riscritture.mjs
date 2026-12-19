// Riscritture mirate di create-app (B5, D6-A, R8): i file che nella base descrivono la base stessa.
// Ogni riscrittura riceve il testo già rinominato (o null se il file non esiste nel ref) e il
// contesto del consumer. Se un'ancora attesa manca, fallisce: la base è cambiata e la regola va
// aggiornata (meglio un errore in CI che un consumer con la roadmap della base).

/** Errore di una riscrittura: l'ancora non c'è più nel documento della base. */
function ancora(testo, cerca, file) {
  const i = testo.indexOf(cerca);
  if (i < 0) throw new Error(`riscrittura di ${file}: ancora "${cerca}" non trovata`);
  return i;
}

/** Sostituisce il testo da `inizio` (compreso) a `fine` (escluso). */
function sostituisciTratto(testo, inizio, fine, nuovo, file) {
  const a = ancora(testo, inizio, file);
  const b = testo.indexOf(fine, a + inizio.length);
  if (b < 0) throw new Error(`riscrittura di ${file}: ancora "${fine}" non trovata dopo "${inizio}"`);
  return testo.slice(0, a) + nuovo + testo.slice(b);
}

/** Prima riga che inizia con `prefisso`, a partire da `da`. */
function riga(testo, prefisso, file, da = 0) {
  const righe = testo.slice(da).split('\n');
  const trovata = righe.find(r => r.startsWith(prefisso));
  if (trovata === undefined) throw new Error(`riscrittura di ${file}: riga "${prefisso}…" non trovata`);
  return trovata;
}

/** Riga di separazione di una tabella Markdown con le colonne dell'intestazione. */
function separatore(intestazione) {
  const colonne = intestazione.split('|').length - 2;
  return `|${Array(colonne).fill('---').join('|')}|`;
}

/**
 * `docs/sviluppo-autonomo.md`: §2 (tabella, §2.1, §2.2) e §6 diventano sezioni vuote del consumer
 * con gli stessi titoli; il resto del processo resta, già rinominato.
 */
function sviluppoAutonomo(testo, { baseName, repositoryBase, manifest }) {
  const file = 'docs/sviluppo-autonomo.md';
  if (testo === null) throw new Error(`riscrittura di ${file}: file assente`);
  let t = testo;

  t = sostituisciTratto(
    t,
    '> **Modello:**',
    "> Qui c'è solo il *processo*",
    `> **Modello:** ${baseName} è una webapp **consumer** della piattaforma
> [baseWebApp](${repositoryBase}), creata con \`create-app\` (commit della base in \`${manifest}\`) e
> aggiornata con \`update-from-base\`. Architettura della base: [\`piattaforma-base.md\`](piattaforma-base.md).
`,
    file,
  );

  const titolo2 = riga(t, '## 2. ', file);
  const inizio2 = ancora(t, titolo2, file);
  const legenda = riga(t, 'Legenda stato:', file, inizio2);
  const titolo21 = riga(t, '### 2.1 ', file, inizio2);
  const titolo22 = riga(t, '### 2.2 ', file, inizio2);
  const intestazione = riga(t, '| Step |', file, inizio2);
  t = sostituisciTratto(
    t,
    titolo2,
    '### 2.3 ',
    `${titolo2}

${legenda}

Roadmap di ${baseName}: gli step del consumer, decisi dall'utente. Quella della base è in
[\`piattaforma-base.md\`](piattaforma-base.md) §4.

${intestazione}
${separatore(intestazione)}

${titolo21}

_Da compilare: gli step di §2 in ordine, ciascuno con "Fatto quando"._

${titolo22}

_Da compilare._

`,
    file,
  );

  const titolo6 = riga(t, '## 6. ', file);
  const inizio6 = ancora(t, titolo6, file);
  const intestazione6 = riga(t, '| Data |', file, inizio6);
  t = sostituisciTratto(
    t,
    titolo6,
    '\n---\n',
    `${titolo6}

Cronologia degli step di ${baseName} (il più recente in alto). Ogni voce: data, fase, branch, esito.

${intestazione6}
${separatore(intestazione6)}
`,
    file,
  );
  return t;
}

/**
 * `README.md`: intestazione del consumer, poi le sezioni generate da JHipster della base (già
 * rinominate), che restano valide per lo sviluppo quotidiano.
 */
function readme(testo, { baseName, repo, repositoryBase, manifest }) {
  const file = 'README.md';
  if (testo === null) throw new Error(`riscrittura di ${file}: file assente`);
  const generato = testo.slice(ancora(testo, '\n## Project Structure', file) + 1);
  return `# ${baseName}

Webapp consumer della piattaforma [baseWebApp](${repositoryBase}), creata con \`create-app\`. Repository:
\`${repo}\`. Il commit della base da cui deriva e i parametri della creazione sono in \`${manifest}\`.

- Processo di sviluppo (step, branch, PR, Definition of Done): [\`docs/sviluppo-autonomo.md\`](docs/sviluppo-autonomo.md).
- Regole del framework: [\`docs/convenzioni-api.md\`](docs/convenzioni-api.md),
  [\`docs/guida-entita-jdl.md\`](docs/guida-entita-jdl.md), [\`docs/sicurezza.md\`](docs/sicurezza.md),
  [\`docs/deploy.md\`](docs/deploy.md).
- Entità di dominio: [\`entities.jdl\`](entities.jdl), ognuna con \`@EntityAuthority(ROLE_ADMIN)\`.
- Aggiornamenti dalla base: \`update-from-base\`, come in \`docs/create-app.md\` della base
  ([guida](${repositoryBase}/blob/main/docs/create-app.md)).

**Prima di trattare dati reali:** dati sensibili e isolamento per utente in
[\`docs/sicurezza.md\`](docs/sicurezza.md) §7. L'immagine pubblicata su GHCR è un pacchetto **pubblico**
(\`docs/deploy.md\` §1): renderlo privato, se serve, dalle impostazioni del pacchetto.

**Requisiti:** Java 21 o successivo, Node 24, Docker per gli IT con Testcontainers e per il compose.

**Avvio rapido in sviluppo:**

\`\`\`bash
./npmw install
./npmw run backend:start
./npmw run start
\`\`\`

**Verifica prima di una PR:** \`./mvnw -Dskip.installnodenpm -Dskip.npm verify\`, \`npm run lint\`,
\`npm run prettier:check\`, \`npm test\`.

**Licenza:** da scegliere. Deriva da [baseWebApp](${repositoryBase}), distribuita con licenza Apache-2.0.

${generato}`;
}

/** Sezione *Consumer* dell'indice della skill `leggi-docs`, pronta da compilare. */
function indiceConsumer(testo, { baseName }) {
  const file = '.claude/skills/leggi-docs/indice.md';
  if (testo === null) throw new Error(`riscrittura di ${file}: file assente`);
  return sostituisciTratto(
    testo,
    '## Consumer',
    '## Mappa rapida',
    `## Consumer (${baseName})

Documenti di dominio di questo consumer. Le regole del framework restano quelle della sezione sopra:
il consumer non le ridefinisce, le estende. I documenti di dominio lunghi vanno letti **solo** per
sezioni.

| Documento | Contiene | Aprilo quando | Sezioni chiave |
|-----------|----------|---------------|----------------|
| \`entities.jdl\` | Entità di dominio (JDL), ognuna con \`@EntityAuthority(ROLE_ADMIN)\` | Si aggiunge o modifica un'entità | — |
| _da compilare_ | | | |

`,
    file,
  );
}

/** `entities.jdl` del consumer: solo commenti, la prima entità la scrive il consumer. */
function entitiesJdl(testo, { baseName }) {
  if (testo !== null) return testo;
  return `/*
 * Entità di dominio di ${baseName}, separate da app.jdl (che descrive l'applicazione).
 *
 * Come scriverle: docs/guida-entita-jdl.md §2. Come generarle (§3):
 *
 *   jhipster jdl entities.jdl --force --skip-install --no-insight
 *
 * Obbligatorio (B7): ogni entità porta @EntityAuthority(ROLE_ADMIN); senza, i test generati
 * ricevono 403 e JdlEntityAuthorityTest fallisce nominando l'entità. Per aprirne le letture:
 * @EntityReadAuthority(<ruolo>) più un ApiAuthorizationCustomizer (guida §4).
 *
 * Esempio:
 *
 *   @EntityAuthority(ROLE_ADMIN)
 *   entity Customer {
 *     firstName String required
 *   }
 */
`;
}

const RISCRITTURE = { sviluppoAutonomo, readme, indiceConsumer, entitiesJdl };

export function riscrivi(nome, testo, contesto) {
  const f = RISCRITTURE[nome];
  if (!f) throw new Error(`riscrittura sconosciuta: ${nome}`);
  return f(testo, contesto);
}
