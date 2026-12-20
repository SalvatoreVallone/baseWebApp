#!/usr/bin/env node
// Controllo append-only dei changelog Liquibase (B8): fallisce se il ramo, rispetto al ref di
// confronto, modifica, cancella o rinomina un changelog o un CSV già presente, o se toglie o cambia
// righe di master.xml. I file nuovi e le righe aggiunte a master.xml, in qualunque punto, sono
// ammessi. Solo moduli di Node.
//
//   node tools/liquibase/controlla-append-only.mjs --base <ref>
//
// Il confronto è col merge-base (diff a tre punti): un changelog aggiunto nel ramo e corretto dopo
// è ammesso. Le deroghe stanno in tools/liquibase/eccezioni-append-only.json, con il motivo.
// Uscita: 0 nessuna violazione, 1 violazioni, 2 errore d'uso o di git. Guida: docs/guida-entita-jdl.md §3.
import { spawnSync } from 'node:child_process';
import { existsSync, readFileSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const LIQUIBASE = 'src/main/resources/config/liquibase';
export const CARTELLE_PROTETTE = [`${LIQUIBASE}/changelog/`, `${LIQUIBASE}/fake-data/`];
export const MASTER = `${LIQUIBASE}/master.xml`;
export const FILE_ECCEZIONI = 'tools/liquibase/eccezioni-append-only.json';

const MOTIVI = { M: 'modificato', D: 'cancellato', R: 'rinominato', T: 'cambiato di tipo' };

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

/** Deroghe versionate: `{ "eccezioni": [{ "file": "<percorso>", "motivo": "<perché>" }] }`. */
export function leggiEccezioni(radice) {
  const percorso = join(radice, FILE_ECCEZIONI);
  if (!existsSync(percorso)) return new Map();
  let dati;
  try {
    dati = JSON.parse(readFileSync(percorso, 'utf8'));
  } catch (e) {
    throw new ErroreControllo(`${FILE_ECCEZIONI}: JSON non valido (${e.message})`);
  }
  if (!Array.isArray(dati?.eccezioni)) throw new ErroreControllo(`${FILE_ECCEZIONI}: manca l'elenco "eccezioni"`);
  const eccezioni = new Map();
  for (const e of dati.eccezioni) {
    if (typeof e?.file !== 'string' || typeof e?.motivo !== 'string' || !e.motivo.trim()) {
      throw new ErroreControllo(`${FILE_ECCEZIONI}: ogni eccezione ha "file" e un "motivo" non vuoto`);
    }
    eccezioni.set(e.file, e.motivo.trim());
  }
  return eccezioni;
}

/** File protetti modificati, cancellati, rinominati o cambiati di tipo fra il merge-base e HEAD. */
function fileToccati(radice, base) {
  const out = gitOk(radice, 'diff', '--name-status', '-z', '-M', '--diff-filter=MDRT', `${base}...HEAD`, '--', ...CARTELLE_PROTETTE);
  const campi = out.split('\0').filter(Boolean);
  const violazioni = [];
  for (let i = 0; i < campi.length;) {
    const stato = campi[i++].charAt(0);
    const file = campi[i++];
    if (stato === 'R') {
      const nuovo = campi[i++];
      violazioni.push({ file, motivo: `${MOTIVI.R} in ${nuovo}` });
    } else {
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
  const radiceGit = git(cartella, 'rev-parse', '--show-toplevel');
  if (radiceGit.codice !== 0) throw new ErroreControllo(`"${cartella}" non è un repository git`);
  const radice = radiceGit.out.trim();
  if (git(radice, 'rev-parse', '--verify', '--quiet', `${base}^{commit}`).codice !== 0) {
    throw new ErroreControllo(`--base "${base}": ref inesistente`);
  }
  if (git(radice, 'merge-base', base, 'HEAD').codice !== 0) {
    throw new ErroreControllo(`--base "${base}": nessun antenato comune con HEAD (storia troncata? serve fetch-depth: 0)`);
  }
  const eccezioni = leggiEccezioni(radice);
  const tutte = [...fileToccati(radice, base), ...righeMasterTolte(radice, base)];
  return {
    violazioni: tutte.filter(v => !eccezioni.has(v.file)),
    derogate: tutte.filter(v => eccezioni.has(v.file)).map(v => ({ ...v, eccezione: eccezioni.get(v.file) })),
  };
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
  const { violazioni, derogate } = controlla(cartella, base);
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
