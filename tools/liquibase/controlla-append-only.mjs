#!/usr/bin/env node
// Controllo append-only dei changelog Liquibase (B8): fallisce se il ramo, rispetto al ref di
// confronto, modifica, cancella o rinomina un file già presente sotto config/liquibase/ (changelog, CSV e
// qualunque altro, in ogni sottocartella), o se toglie o cambia righe di master.xml. I file nuovi e le righe aggiunte a master.xml, in qualunque punto, sono
// ammessi. Solo moduli di Node.
//
//   node tools/liquibase/controlla-append-only.mjs --base <ref>
//
// Il confronto è col merge-base (diff a tre punti): un changelog aggiunto nel ramo e corretto dopo
// è ammesso. Si confronta il contenuto: un cambio dei soli permessi non conta. Un changelog incluso da
// fuori config/liquibase/ non è controllato: tenerli tutti lì sotto.
// Le deroghe stanno in tools/liquibase/eccezioni-append-only.json, con il motivo e il blob git del
// file in HEAD: valgono solo per quella versione del file, e una voce che non deroga niente dà solo un avviso.
// Uscita: 0 nessuna violazione, 1 violazioni, 2 errore d'uso o di git. Guida: docs/guida-entita-jdl.md §3.
import { spawnSync } from 'node:child_process';
import { existsSync, readFileSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const LIQUIBASE = 'src/main/resources/config/liquibase';
export const CARTELLA_PROTETTA = `${LIQUIBASE}/`;
/** L'unico file che si può modificare, aggiungendo righe. */
export const MASTER = `${LIQUIBASE}/master.xml`;
export const FILE_ECCEZIONI = 'tools/liquibase/eccezioni-append-only.json';

const MOTIVI = { M: 'modificato', D: 'cancellato', R: 'rinominato', T: 'cambiato di tipo' };
/** Valore di `blob` per un file che in HEAD non c'è più (cancellato o rinominato). */
export const BLOB_CANCELLATO = 'cancellato';

/** Errore con codice d'uscita 2, stampato senza stack. */
export class ErroreControllo extends Error {
  constructor(messaggio) {
    super(messaggio);
    this.codice = 2;
  }
}

function git(cartella, ...args) {
  const r = spawnSync('git', args, { cwd: cartella, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 });
  if (r.error) throw new ErroreControllo(`git non eseguibile: ${r.error.message}`);
  return { codice: r.status, out: r.stdout, err: r.stderr.trim() };
}

function gitOk(cartella, ...args) {
  const r = git(cartella, ...args);
  if (r.codice !== 0) throw new ErroreControllo(`git ${args.join(' ')}: ${r.err}`);
  return r.out;
}

/**
 * Deroghe versionate:
 * `{ "eccezioni": [{ "file": "<percorso>", "blob": "<git rev-parse HEAD:<percorso>>", "motivo": "<perché>" }] }`.
 * `blob` è l'hash del file nella versione derogata, o `"cancellato"` se in HEAD il file non c'è più.
 */
export function leggiEccezioni(radice) {
  const percorso = join(radice, FILE_ECCEZIONI);
  if (!existsSync(percorso)) return [];
  let dati;
  try {
    dati = JSON.parse(readFileSync(percorso, 'utf8'));
  } catch (e) {
    throw new ErroreControllo(`${FILE_ECCEZIONI}: JSON non valido (${e.message})`);
  }
  if (!Array.isArray(dati?.eccezioni)) throw new ErroreControllo(`${FILE_ECCEZIONI}: manca l'elenco "eccezioni"`);
  return dati.eccezioni.map(e => {
    if (typeof e?.file !== 'string' || typeof e?.motivo !== 'string' || !e.motivo.trim()) {
      throw new ErroreControllo(`${FILE_ECCEZIONI}: ogni eccezione ha "file" e un "motivo" non vuoto`);
    }
    if (typeof e.blob !== 'string' || !(e.blob === BLOB_CANCELLATO || /^[0-9a-f]{40}([0-9a-f]{24})?$/.test(e.blob))) {
      throw new ErroreControllo(
        `${FILE_ECCEZIONI}: "${e.file}": "blob" è l'hash del file in HEAD (git rev-parse HEAD:${e.file}) o "${BLOB_CANCELLATO}"`,
      );
    }
    return { file: e.file, blob: e.blob, motivo: e.motivo.trim() };
  });
}

/** Blob del file in HEAD, o `"cancellato"` se non c'è. */
function blobInHead(radice, file) {
  const r = git(radice, 'rev-parse', '--verify', '--quiet', `HEAD:${file}`);
  return r.codice === 0 ? r.out.trim() : BLOB_CANCELLATO;
}

/**
 * Applica le deroghe: una violazione è derogata solo se una voce ha lo stesso file e il blob del file
 * in HEAD. Una voce su un file toccato ma con blob diverso è una violazione (la deroga era per un'altra
 * versione); una voce su un file non toccato dal ramo è solo un avviso: di norma è la deroga di una PR
 * già mergiata, innocua perché legata al blob, e si toglie quando capita.
 */
export function applicaEccezioni(radice, tutte, eccezioni) {
  const blob = new Map();
  const usate = new Set();
  const violazioni = [];
  const derogate = [];
  const avvisi = [];
  for (const v of tutte) {
    if (!blob.has(v.file)) blob.set(v.file, blobInHead(radice, v.file));
    const voce = eccezioni.find(e => e.file === v.file && e.blob === blob.get(v.file));
    if (voce) {
      usate.add(voce);
      derogate.push({ ...v, eccezione: voce.motivo });
    } else {
      violazioni.push(v);
    }
  }
  for (const e of eccezioni) {
    if (usate.has(e)) continue;
    if (blob.has(e.file)) {
      const motivo = `eccezione con blob ${e.blob}, ma in HEAD il file è ${blob.get(e.file)}: la deroga vale solo per la versione indicata`;
      violazioni.push({ file: e.file, motivo });
    } else {
      avvisi.push({ file: e.file, motivo: `eccezione che non deroga nessuna violazione: si può togliere da ${FILE_ECCEZIONI}` });
    }
  }
  return { violazioni, derogate, avvisi };
}

/**
 * File protetti modificati, cancellati, rinominati o cambiati di tipo fra il merge-base e HEAD. Con --raw git dà anche
 * i blob: uno stato M con lo stesso blob è un cambio dei soli permessi.
 */
function fileToccati(radice, base) {
  const args = ['--raw', '--no-abbrev', '-z', '-M', '--diff-filter=MDRT', `${base}...HEAD`, '--', CARTELLA_PROTETTA, `:(exclude)${MASTER}`];
  const out = gitOk(radice, 'diff', ...args);
  const campi = out.split('\0').filter(Boolean);
  const violazioni = [];
  for (let i = 0; i < campi.length;) {
    // ":<permessi> <permessi> <blob> <blob> <stato>"
    const [, , blobPrima, blobDopo, codice] = campi[i++].split(' ');
    const stato = codice.charAt(0);
    const file = campi[i++];
    if (stato === 'R') {
      const nuovo = campi[i++];
      violazioni.push({ file, motivo: `${MOTIVI.R} in ${nuovo}` });
    } else if (stato !== 'M' || blobPrima !== blobDopo) {
      violazioni.push({ file, motivo: MOTIVI[stato] });
    }
  }
  return violazioni;
}

/** Righe di master.xml tolte o cambiate fra il merge-base e HEAD (nel diff sono righe `-`). */
function righeMasterTolte(radice, base) {
  const out = gitOk(radice, 'diff', '--no-color', '--no-ext-diff', '-U0', `${base}...HEAD`, '--', MASTER);
  const tolte = [];
  let dentroHunk = false;
  for (const riga of out.split('\n')) {
    if (riga.startsWith('@@')) dentroHunk = true;
    else if (riga.startsWith('diff --git')) dentroHunk = false;
    else if (dentroHunk && riga.startsWith('-')) tolte.push(riga.slice(1).trim());
  }
  return tolte.map(testo => ({ file: MASTER, motivo: `riga tolta o cambiata: ${testo || '(vuota)'}` }));
}

/** Esegue il controllo nella cartella del repository; ritorna violazioni e deroghe applicate. */
export function controlla(cartella, base) {
  // Un ref che inizia con "-" verrebbe letto da git come opzione.
  if (base.startsWith('-')) throw new ErroreControllo(`--base "${base}": un ref non può iniziare con "-"`);
  const radiceGit = git(cartella, 'rev-parse', '--show-toplevel');
  if (radiceGit.codice !== 0) throw new ErroreControllo(`"${cartella}" non è un repository git`);
  const radice = radiceGit.out.trim();
  if (git(radice, 'rev-parse', '--verify', '--quiet', `${base}^{commit}`).codice !== 0) {
    throw new ErroreControllo(`--base "${base}": ref inesistente`);
  }
  if (git(radice, 'merge-base', base, 'HEAD').codice !== 0) {
    throw new ErroreControllo(`--base "${base}": nessun antenato comune con HEAD (storia troncata? serve fetch-depth: 0)`);
  }
  const tutte = [...fileToccati(radice, base), ...righeMasterTolte(radice, base)];
  return applicaEccezioni(radice, tutte, leggiEccezioni(radice));
}

// ---------------------------------------------------------------------------------------------
// Riga di comando
// ---------------------------------------------------------------------------------------------

const USO = `Uso:
  node tools/liquibase/controlla-append-only.mjs --base <ref>
Esempio in locale: node tools/liquibase/controlla-append-only.mjs --base origin/main`;

export function main(argv, cartella = process.cwd()) {
  if (argv.includes('--help') || argv.includes('-h')) {
    console.log(USO);
    return 0;
  }
  if (argv.length !== 2 || argv[0] !== '--base' || !argv[1]) throw new ErroreControllo(`indicare il ref di confronto\n${USO}`);
  const base = argv[1];
  const { violazioni, derogate, avvisi } = controlla(cartella, base);
  for (const a of avvisi) console.log(`::warning::${a.file}: ${a.motivo}`);
  for (const d of derogate) console.log(`${d.file}: ${d.motivo} (eccezione: ${d.eccezione})`);
  if (violazioni.length === 0) {
    console.log(`Changelog Liquibase append-only rispetto a ${base}: nessuna violazione`);
    return 0;
  }
  for (const v of violazioni) console.error(`${v.file}: ${v.motivo}`);
  console.error(
    `${violazioni.length} violazioni: i changelog già in ${base} non si modificano, si aggiunge un changelog nuovo ` +
      '(docs/guida-entita-jdl.md §3)',
  );
  return 1;
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    process.exitCode = main(process.argv.slice(2));
  } catch (e) {
    if (!(e instanceof ErroreControllo)) throw e;
    console.error(`controlla-append-only: ${e.message}`);
    process.exitCode = e.codice;
  }
}
