#!/usr/bin/env node
// create-app (B5): crea una webapp consumer da un ref della base, rinominata con le regole di
// JHipster, senza le parti della sola base e con un segreto JWT nuovo. Solo moduli di Node.
//
//   node tools/create-app/create-app.mjs --base-name <nome> --package <package> --repo <owner>/<repo> [--ref <ref>] <cartella>
//   node tools/create-app/create-app.mjs --da-consumer <consumer> [--ref <ref>] <cartella>
//   node tools/create-app/create-app.mjs --verifica-residui <cartella>
//
// Regole, esclusioni, aree e token protetti stanno in regole.json. Guida: docs/create-app.md.
import { spawnSync } from 'node:child_process';
import { randomBytes } from 'node:crypto';
import { chmodSync, existsSync, mkdirSync, readdirSync, readFileSync, rmSync, statSync, symlinkSync, writeFileSync } from 'node:fs';
import { dirname, join, relative, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import { riscrivi } from './riscritture.mjs';

const QUI = dirname(fileURLToPath(import.meta.url));
export const REGOLE = JSON.parse(readFileSync(join(QUI, 'regole.json'), 'utf8'));

/** Errore con codice d'uscita, stampato senza stack. */
export class ErroreCreateApp extends Error {
  constructor(messaggio, codice = 2) {
    super(messaggio);
    this.codice = codice;
  }
}

// ---------------------------------------------------------------------------------------------
// Forme del nome (regole di JHipster 9.5, vedi la tabella dei fatti della spec B5)
// ---------------------------------------------------------------------------------------------

/** Parole di un identificatore, come `words` di lodash per i nomi ASCII ammessi. */
function parole(nome) {
  return nome.match(/[A-Z]?[a-z]+|[A-Z]+(?![a-z])|\d+/g) ?? [];
}

const upperFirst = s => s.charAt(0).toUpperCase() + s.slice(1);

function camelCase(nome) {
  return parole(nome)
    .map((p, i) => (i === 0 ? p.toLowerCase() : upperFirst(p.toLowerCase())))
    .join('');
}

/** Tutte le forme del nome usate dal generatore, più la maiuscola (variabili d'ambiente). */
export function forme(baseName) {
  return {
    baseName,
    capitalizedBaseName: upperFirst(baseName),
    dasherizedBaseName: parole(baseName)
      .map(p => p.toLowerCase())
      .join('-'),
    humanizedBaseName: parole(baseName).map(upperFirst).join(' '),
    lowercaseBaseName: baseName.toLowerCase(),
    upperBaseName: baseName.toUpperCase(),
  };
}

// ---------------------------------------------------------------------------------------------
// Parametri e validazione (R2)
// ---------------------------------------------------------------------------------------------

export function validaParametri({ baseName, packageName, repo }) {
  const base = REGOLE.base;
  if (!baseName) throw new ErroreCreateApp('--base-name è obbligatorio');
  if (!/^[a-zA-Z][a-zA-Z0-9]*$/.test(baseName)) {
    throw new ErroreCreateApp(`--base-name "${baseName}": deve iniziare con una lettera e contenere solo lettere e cifre`);
  }
  if (!/App$/.test(baseName) || baseName === 'App') {
    throw new ErroreCreateApp(`--base-name "${baseName}": deve finire con il suffisso "App" (es. ${baseName}App)`);
  }
  if (camelCase(baseName) !== baseName) {
    throw new ErroreCreateApp(`--base-name "${baseName}": deve essere in camelCase (es. ${camelCase(baseName)})`);
  }
  if (baseName.toLowerCase() === base.baseName.toLowerCase()) {
    throw new ErroreCreateApp(`--base-name "${baseName}": è il nome della base`);
  }
  const residuo = parolaDellaBase(baseName);
  if (residuo) throw new ErroreCreateApp(`--base-name "${baseName}": contiene "${residuo}", il nome della base`);
  if (!packageName) throw new ErroreCreateApp('--package è obbligatorio');
  if (!/^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$/.test(packageName)) {
    throw new ErroreCreateApp(
      `--package "${packageName}": package Java non valido (segmenti minuscoli separati da punti, es. it.example.shop)`,
    );
  }
  if (packageName === base.packageName || packageName.startsWith(`${base.packageName}.`)) {
    throw new ErroreCreateApp(`--package "${packageName}": non può essere il package della base né stare sotto ${base.packageName}`);
  }
  for (const segmento of packageName.split('.')) {
    const parola = parolaDellaBase(segmento);
    if (parola) throw new ErroreCreateApp(`--package "${packageName}": il segmento "${segmento}" contiene "${parola}", il nome della base`);
  }
  if (!repo) throw new ErroreCreateApp('--repo è obbligatorio');
  if (!/^[A-Za-z0-9-]+\/[A-Za-z0-9._-]+$/.test(repo)) {
    throw new ErroreCreateApp(`--repo "${repo}": deve avere la forma owner/nome`);
  }
}

/** Prima parola dei residui (R9) contenuta nel valore: un nome così lascerebbe residui ovunque. */
function parolaDellaBase(valore) {
  const minuscolo = valore.toLowerCase();
  return REGOLE.residui.parole.find(p => minuscolo.includes(p));
}

/** Un ref che inizia con "-" diventerebbe un'opzione di git. */
export function validaRef(ref, parametro) {
  if (ref?.startsWith('-')) throw new ErroreCreateApp(`${parametro} "${ref}": un ref non può iniziare con "-"`);
}

/** Il commit del manifest è sempre uno sha completo (lo scrive create-app, o l'utente in D10). */
export function validaCommitManifest(commit) {
  if (!commit) throw new ErroreCreateApp(`${REGOLE.manifest}: manca base.commit`);
  if (!/^[0-9a-f]{40}$/.test(commit)) {
    throw new ErroreCreateApp(`${REGOLE.manifest}: base.commit "${commit}" non è uno sha completo di 40 caratteri esadecimali`);
  }
}

function validaCartella(cartella) {
  if (!cartella) throw new ErroreCreateApp('manca la cartella di destinazione');
  if (existsSync(cartella)) {
    if (!statSync(cartella).isDirectory() || readdirSync(cartella).length > 0) {
      throw new ErroreCreateApp(`cartella "${cartella}": esiste e non è vuota`);
    }
  }
}

function leggiArgomenti(argv) {
  const opzioni = { posizionali: [] };
  const conValore = new Set([
    '--base-name',
    '--package',
    '--repo',
    '--ref',
    '--da-consumer',
    '--base',
    '--node-modules',
    '--verifica-residui',
  ]);
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    if (conValore.has(a)) {
      if (i + 1 >= argv.length) throw new ErroreCreateApp(`${a} richiede un valore`);
      opzioni[a.slice(2)] = argv[++i];
    } else if (a === '--senza-git' || a === '--residui-come-avviso' || a === '--help') {
      opzioni[a.slice(2)] = true;
    } else if (a.startsWith('--')) {
      throw new ErroreCreateApp(`opzione sconosciuta: ${a}`);
    } else {
      opzioni.posizionali.push(a);
    }
  }
  return opzioni;
}

// ---------------------------------------------------------------------------------------------
// Lettura dei file tracciati del ref (R1)
// ---------------------------------------------------------------------------------------------

export function git(cwd, args, { input, encoding = 'utf8' } = {}) {
  const r = spawnSync('git', args, { cwd, input, encoding: encoding === 'buffer' ? undefined : encoding, maxBuffer: 1024 * 1024 * 1024 });
  if (r.status !== 0) {
    const err = Buffer.isBuffer(r.stderr) ? r.stderr.toString() : r.stderr;
    throw new ErroreCreateApp(`git ${args.join(' ')}: ${(err || '').trim()}`);
  }
  return r.stdout;
}

/**
 * File tracciati di un commit: percorso → { modo, contenuto }. Legge gli oggetti git (come
 * `git archive`, ma senza le conversioni di fine riga della macchina): i file non committati non
 * entrano mai.
 */
export function leggiAlbero(repoBase, commit) {
  const elenco = git(repoBase, ['ls-tree', '-r', '-z', '--full-tree', commit])
    .split('\0')
    .filter(Boolean)
    .map(riga => {
      const [meta, percorso] = riga.split('\t');
      const [modo, tipo, sha] = meta.split(' ');
      return { modo, tipo, sha, percorso };
    })
    .filter(e => e.tipo === 'blob');
  const link = elenco.find(e => e.modo === '120000');
  if (link) throw new ErroreCreateApp(`link simbolico non gestito: ${link.percorso}`);
  const uscita = git(repoBase, ['cat-file', '--batch'], { input: elenco.map(e => e.sha).join('\n') + '\n', encoding: 'buffer' });
  const file = new Map();
  let pos = 0;
  for (const e of elenco) {
    const fineIntestazione = uscita.indexOf(0x0a, pos);
    const [, , dimensione] = uscita.toString('utf8', pos, fineIntestazione).split(' ');
    const inizio = fineIntestazione + 1;
    const fine = inizio + Number(dimensione);
    file.set(e.percorso, { modo: e.modo, contenuto: uscita.subarray(inizio, fine) });
    pos = fine + 1;
  }
  return file;
}

// ---------------------------------------------------------------------------------------------
// Rinomina (R3), esclusioni (R4), segreti (R5)
// ---------------------------------------------------------------------------------------------

function escluso(percorso) {
  const { prefissi, eccezioni } = REGOLE.esclusioni;
  if (eccezioni.includes(percorso)) return false;
  return prefissi.some(p => (p.endsWith('/') ? percorso.startsWith(p) : percorso === p));
}

export function inAreaParziale(percorso) {
  return REGOLE.areeParziali.some(p => (p.endsWith('/') ? percorso.startsWith(p) : percorso === p));
}

export function binario(percorso, contenuto) {
  const minuscolo = percorso.toLowerCase();
  if (REGOLE.estensioniBinarie.some(est => minuscolo.endsWith(est))) return true;
  return contenuto.subarray(0, 8000).includes(0);
}

const escapeRegExp = s => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

/** Sostituisce i token protetti con segnaposto che nessuna regola può toccare. */
function maschera(testo) {
  const protetti = [...REGOLE.tokenProtetti].sort((a, b) => b.length - a.length);
  const valori = [];
  const re = new RegExp(protetti.map(escapeRegExp).join('|'), 'g');
  const mascherato = testo.replace(re, m => {
    valori.push(m);
    return `\uE000${valori.length - 1}\uE001`;
  });
  return { mascherato, ripristina: t => t.replace(/\uE000(\d+)\uE001/g, (_, i) => valori[Number(i)]) };
}

/** Funzione di rinomina per i parametri del consumer: (testo, parziale) → testo. */
export function creaRinomina({ baseName, packageName, repo }) {
  const vecchie = forme(REGOLE.base.baseName);
  const nuove = forme(baseName);
  const pacchetti = [
    [REGOLE.base.packageName, packageName],
    [REGOLE.base.packageName.replaceAll('.', '/'), packageName.replaceAll('.', '/')],
  ];
  const coppie = REGOLE.forme.map(f => [vecchie[f], nuove[f]]);
  const tutte = [...pacchetti, ...coppie];
  const mappa = new Map(tutte);
  const reTutte = new RegExp(tutte.map(([da]) => escapeRegExp(da)).join('|'), 'g');
  const mappaPacchetti = new Map(pacchetti);
  const rePacchetti = new RegExp(pacchetti.map(([da]) => escapeRegExp(da)).join('|'), 'g');
  const preliminari = REGOLE.sostituzioniPreliminari.map(s => [s.da, s.a.replaceAll('{repo}', repo)]);

  return (testo, parziale) => {
    let t = testo;
    if (!parziale) for (const [da, a] of preliminari) t = t.replaceAll(da, a);
    const { mascherato, ripristina } = maschera(t);
    const sostituito = parziale
      ? mascherato.replace(rePacchetti, m => mappaPacchetti.get(m))
      : mascherato.replace(reTutte, m => mappa.get(m));
    return ripristina(sostituito);
  };
}

/** Toglie i blocchi delimitati dai marcatori della sola base (es. lo starter in dependabot.yml). */
export function togliBlocchiSoloBase(testo, percorso) {
  const { inizio, fine } = REGOLE.marcatoriSoloBase;
  if (!testo.includes(inizio) && !testo.includes(fine)) return testo;
  const righe = testo.split('\n');
  const uscita = [];
  let dentro = false;
  for (const riga of righe) {
    if (riga.includes(inizio)) {
      if (dentro) throw new ErroreCreateApp(`${percorso}: marcatore "${inizio}" annidato`);
      dentro = true;
    } else if (riga.includes(fine)) {
      if (!dentro) throw new ErroreCreateApp(`${percorso}: marcatore "${fine}" senza inizio`);
      dentro = false;
    } else if (!dentro) {
      uscita.push(riga);
    }
  }
  if (dentro) throw new ErroreCreateApp(`${percorso}: marcatore "${inizio}" senza fine`);
  // Una sola riga vuota dove c'era il blocco.
  return uscita
    .join('\n')
    .replace(/\n{3,}/g, '\n\n')
    .replace(/\n+$/, testo.endsWith('\n') ? '\n' : '');
}

/** Il file è fra quelli di `npm run prettier:check` (radice, `src/**`, `build-plugins/**`). */
function formattabile(percorso) {
  const { cartelle, estensioni } = REGOLE.formattazione;
  const nellaRadice = !percorso.includes('/');
  return (nellaRadice || cartelle.some(c => percorso.startsWith(c))) && estensioni.some(est => percorso.endsWith(est));
}

/**
 * Riformatta con il Prettier della base i file cambiati dalla rinomina: un nome più lungo può
 * allungare una riga oltre `printWidth`. Prettier e i suoi plugin si risolvono dalla cartella del
 * consumer, quindi `node_modules` della base vi è collegato solo per la durata del comando.
 */
function formatta(cartella, file, nodeModules) {
  if (file.length === 0) return;
  const prettier = percorsoPrettier(nodeModules);
  const collegamento = join(cartella, 'node_modules');
  symlinkSync(nodeModules, collegamento, 'junction');
  try {
    const r = spawnSync(process.execPath, [prettier, '--write', '--log-level', 'warn', '--', ...file], {
      cwd: cartella,
      encoding: 'utf8',
      maxBuffer: 64 * 1024 * 1024,
    });
    if (r.status !== 0) throw new ErroreCreateApp(`Prettier: ${(r.stderr || r.stdout).trim()}`);
  } finally {
    rmSync(collegamento, { force: true });
  }
}

/** Prettier della base: si controlla prima di scrivere qualsiasi file (D2 rivista). */
function percorsoPrettier(nodeModules) {
  const prettier = join(nodeModules, 'prettier', 'bin', 'prettier.cjs');
  if (!existsSync(prettier)) {
    throw new ErroreCreateApp(`Prettier non trovato in ${nodeModules}: eseguire npm ci nella base (o indicare --node-modules <cartella>)`);
  }
  return prettier;
}

/** Avvisa se il Prettier installato non è quello del package-lock.json del ref: il formato potrebbe differire. */
function avvisaVersionePrettier(nodeModules, packageLock) {
  if (!packageLock) return;
  const attesa = JSON.parse(packageLock.contenuto.toString('utf8')).packages?.['node_modules/prettier']?.version;
  const file = join(nodeModules, 'prettier', 'package.json');
  const installata = existsSync(file) ? JSON.parse(readFileSync(file, 'utf8')).version : undefined;
  if (attesa && installata !== attesa) {
    console.error(
      `create-app: avviso: Prettier ${installata ?? '(versione sconosciuta)'} in ${nodeModules}, il ref chiede ${attesa} (package-lock.json): eseguire npm ci nella base`,
    );
  }
}

/** Segreto JWT nuovo: base64 di 64 byte casuali (512 bit, il minimo per HS512). */
export function nuovoSegretoJwt() {
  return randomBytes(64).toString('base64');
}

function segretoDa(yoRc) {
  return JSON.parse(yoRc)['generator-jhipster']?.jwtSecretKey;
}

// ---------------------------------------------------------------------------------------------
// Creazione
// ---------------------------------------------------------------------------------------------

/**
 * Produce in memoria l'albero del consumer: percorso → { eseguibile, contenuto (Buffer) }.
 * Deterministico: stessi parametri, commit e segreto → stessi file.
 */
export function generaAlbero({ repoBase, commit, baseName, packageName, repo, segretoJwt }) {
  const sorgente = leggiAlbero(repoBase, commit);
  const yoRc = sorgente.get('.yo-rc.json');
  if (!yoRc) throw new ErroreCreateApp(`${commit}: manca .yo-rc.json`);
  const segretoBase = segretoDa(yoRc.contenuto.toString('utf8'));
  if (!segretoBase) throw new ErroreCreateApp(`${commit}: .yo-rc.json senza jwtSecretKey`);
  const rinomina = creaRinomina({ baseName, packageName, repo });
  const albero = new Map();

  for (const [percorso, { modo, contenuto }] of sorgente) {
    if (escluso(percorso)) continue;
    const parziale = inAreaParziale(percorso);
    const destinazione = rinomina(percorso, false);
    let dati = contenuto;
    let cambiato = false;
    if (!binario(percorso, contenuto)) {
      const originale = contenuto.toString('utf8');
      let testo = togliBlocchiSoloBase(originale, percorso);
      testo = rinomina(testo, parziale);
      testo = testo.replaceAll(segretoBase, segretoJwt);
      cambiato = testo !== originale;
      dati = Buffer.from(testo, 'utf8');
    }
    albero.set(destinazione, { eseguibile: modo === '100755', contenuto: dati, daFormattare: cambiato && formattabile(destinazione) });
  }

  const contesto = {
    baseName,
    packageName,
    repo,
    forme: forme(baseName),
    repositoryBase: REGOLE.base.repository,
    manifest: REGOLE.manifest,
  };
  for (const [percorso, nome] of Object.entries(REGOLE.riscritture)) {
    const attuale = albero.get(percorso);
    let testo;
    try {
      testo = riscrivi(nome, attuale ? attuale.contenuto.toString('utf8') : null, contesto);
    } catch (e) {
      throw new ErroreCreateApp(`${e.message}: aggiornare tools/create-app/riscritture.mjs`);
    }
    albero.set(percorso, {
      eseguibile: attuale?.eseguibile ?? false,
      contenuto: Buffer.from(testo, 'utf8'),
      daFormattare: formattabile(percorso),
    });
  }

  const manifest = {
    base: { repository: REGOLE.base.repository, commit },
    versioneRegole: REGOLE.versione,
    baseName,
    packageName,
    repo,
  };
  albero.set(REGOLE.manifest, {
    eseguibile: false,
    contenuto: Buffer.from(`${JSON.stringify(manifest, null, 2)}\n`, 'utf8'),
    daFormattare: formattabile(REGOLE.manifest),
  });

  // Fine riga come al checkout (.gitattributes: eol=crlf per gli script di Windows).
  for (const [percorso, voce] of albero) {
    if (REGOLE.fineRigaCrlf.some(est => percorso.toLowerCase().endsWith(est))) {
      voce.contenuto = Buffer.from(voce.contenuto.toString('utf8').replace(/\r?\n/g, '\r\n'), 'utf8');
    }
  }

  // Nessun valore della base resta (R5); ogni file che ripeteva il segreto ora ha quello nuovo.
  for (const [percorso, voce] of albero) {
    if (voce.contenuto.includes(segretoBase)) throw new ErroreCreateApp(`${percorso}: contiene ancora il segreto JWT della base`);
  }
  for (const percorso of REGOLE.segretoJwt.file) {
    const voce = albero.get(percorso);
    if (!voce?.contenuto.includes(segretoJwt)) throw new ErroreCreateApp(`${percorso}: segreto JWT non sostituito`);
  }
  return albero;
}

export function scriviAlbero(albero, cartella) {
  for (const percorso of [...albero.keys()].sort()) {
    const { eseguibile, contenuto } = albero.get(percorso);
    const file = join(cartella, ...percorso.split('/'));
    mkdirSync(dirname(file), { recursive: true });
    writeFileSync(file, contenuto);
    chmodSync(file, eseguibile ? 0o755 : 0o644);
  }
}

/** Parametri e segreto di un consumer esistente (manifest e .yo-rc.json). */
export function leggiConsumer(cartella) {
  const fileManifest = join(cartella, REGOLE.manifest);
  if (!existsSync(fileManifest)) throw new ErroreCreateApp(`--da-consumer "${cartella}": manca ${REGOLE.manifest}`);
  const manifest = JSON.parse(readFileSync(fileManifest, 'utf8'));
  const segretoJwt = segretoDa(readFileSync(join(cartella, '.yo-rc.json'), 'utf8'));
  if (!segretoJwt) throw new ErroreCreateApp(`--da-consumer "${cartella}": .yo-rc.json senza jwtSecretKey`);
  return { manifest, segretoJwt };
}

function radiceGit(cartella) {
  return git(cartella, ['rev-parse', '--show-toplevel']).trim();
}

export function creaConsumer(opzioni) {
  const cartella = opzioni.posizionali[0];
  let { 'base-name': baseName, package: packageName, repo, ref } = opzioni;
  let segretoJwt = nuovoSegretoJwt();
  if (opzioni['da-consumer']) {
    const { manifest, segretoJwt: segreto } = leggiConsumer(opzioni['da-consumer']);
    baseName ??= manifest.baseName;
    packageName ??= manifest.packageName;
    repo ??= manifest.repo;
    if (!ref) {
      validaCommitManifest(manifest.base?.commit);
      ref = manifest.base.commit;
    }
    segretoJwt = segreto;
  }
  validaParametri({ baseName, packageName, repo });
  validaRef(ref, '--ref');
  validaCartella(cartella);
  const repoBase = opzioni.base ? resolve(opzioni.base) : radiceGit(QUI);
  const nodeModules = resolve(opzioni['node-modules'] ?? join(repoBase, 'node_modules'));
  percorsoPrettier(nodeModules);
  const commit = git(repoBase, ['rev-parse', '--verify', `${ref ?? 'HEAD'}^{commit}`]).trim();

  const albero = generaAlbero({ repoBase, commit, baseName, packageName, repo, segretoJwt });
  avvisaVersionePrettier(nodeModules, albero.get('package-lock.json'));
  const creata = !existsSync(cartella);
  mkdirSync(cartella, { recursive: true });
  try {
    scriviAlbero(albero, cartella);
    formatta(resolve(cartella), [...albero.keys()].filter(p => albero.get(p).daFormattare).sort(), nodeModules);

    const residui = trovaResidui(cartella);
    if (residui.length > 0) {
      stampaResidui(residui);
      if (!opzioni['residui-come-avviso']) {
        throw new ErroreCreateApp(`residui del nome della base in ${cartella}: aggiornare tools/create-app/regole.json`, 1);
      }
    }

    if (!opzioni['senza-git']) {
      git(cartella, ['init', '-q', '-b', 'main']);
      stampaPassiSuccessivi({ cartella, baseName, repo, commit });
    }
  } catch (e) {
    // I residui lasciano il consumer per l'analisi (file e riga stampati); ogni altro errore lo toglie.
    if (!(e instanceof ErroreCreateApp && e.codice === 1)) svuota(cartella, creata);
    throw e;
  }
  return { cartella, commit };
}

/** Riporta la cartella com'era: tolta se l'ha creata lo script, altrimenti di nuovo vuota. */
function svuota(cartella, creata) {
  if (creata) {
    rmSync(cartella, { recursive: true, force: true });
    return;
  }
  for (const voce of readdirSync(cartella)) rmSync(join(cartella, voce), { recursive: true, force: true });
}

function stampaPassiSuccessivi({ cartella, baseName, repo, commit }) {
  console.log(`Consumer ${baseName} creato in ${cartella} dal commit ${commit} della base.
Repository git su "main", senza commit. Passi successivi (docs/create-app.md della base, "Dopo la creazione"):
  1. Primo commit, con il tuo nome e la tua firma:
       cd ${cartella} && git add -A && git commit -m "Creazione di ${baseName} da baseWebApp ${commit.slice(0, 7)}"
  2. Crea su GitHub il repository vuoto ${repo} e pubblica:
       git remote add origin https://github.com/${repo}.git && git push -u origin main
  3. Su GitHub: ruleset di main con PR obbligatoria e i check "Backend (unit + integration)" e
     "Frontend (prettier, lint, test, build)"; visibilità del pacchetto GHCR; environment e segreti di deploy.
  4. Verifica locale: npm ci, poi ./mvnw -ntp -Dskip.installnodenpm -Dskip.npm verify (con Docker).
  5. Scegli la licenza del consumer (LICENSE non è copiata; il README riporta l'attribuzione).
  6. Compila la sezione "Consumer" di .claude/skills/leggi-docs/indice.md, le "Convenzioni aggiunte" di
     .claude/skills/stile-codice/SKILL.md e la roadmap (§2) di docs/sviluppo-autonomo.md.
  7. Prime entità in entities.jdl, ognuna con @EntityAuthority(ROLE_ADMIN) (docs/guida-entita-jdl.md §2).`);
}

// ---------------------------------------------------------------------------------------------
// Controllo dei residui (R9)
// ---------------------------------------------------------------------------------------------

function elencaFile(cartella) {
  const ignorate = new Set(REGOLE.residui.cartelleIgnorate);
  const uscita = [];
  const visita = dir => {
    for (const voce of readdirSync(dir, { withFileTypes: true }).sort((a, b) => (a.name < b.name ? -1 : 1))) {
      const pieno = join(dir, voce.name);
      if (voce.isDirectory()) {
        if (!ignorate.has(voce.name)) visita(pieno);
      } else if (voce.isFile()) {
        uscita.push(relative(cartella, pieno).split(sep).join('/'));
      }
    }
  };
  visita(cartella);
  return uscita;
}

/** Occorrenze del nome della base fuori dai token protetti: [{ file, riga, testo }]. */
export function trovaResidui(cartella) {
  const parole = new RegExp(REGOLE.residui.parole.map(escapeRegExp).join('|'), 'i');
  const pacchetto = new RegExp(`${escapeRegExp(REGOLE.base.packageName)}|${escapeRegExp(REGOLE.base.packageName.replaceAll('.', '/'))}`);
  const residui = [];
  for (const percorso of elencaFile(cartella)) {
    const parziale = inAreaParziale(percorso);
    const nomeMascherato = maschera(percorso).mascherato;
    if (!parziale && parole.test(nomeMascherato)) residui.push({ file: percorso, riga: 0, testo: '(nome del file)' });
    const contenuto = readFileSync(join(cartella, percorso));
    if (binario(percorso, contenuto)) continue;
    // Nelle aree a rinomina parziale la parola indica il framework: si controlla solo il package.
    const cerca = parziale ? pacchetto : parole;
    contenuto
      .toString('utf8')
      .split('\n')
      .forEach((riga, i) => {
        if (cerca.test(maschera(riga).mascherato)) residui.push({ file: percorso, riga: i + 1, testo: riga.trim().slice(0, 200) });
      });
  }
  return residui;
}

function stampaResidui(residui) {
  for (const r of residui) console.error(`${r.file}:${r.riga}: ${r.testo}`);
  console.error(`${residui.length} residui del nome della base`);
}

// ---------------------------------------------------------------------------------------------
// Riga di comando
// ---------------------------------------------------------------------------------------------

const USO = `Uso:
  node tools/create-app/create-app.mjs --base-name <nome>App --package <package> --repo <owner>/<repo> [--ref <ref>] <cartella>
  node tools/create-app/create-app.mjs --da-consumer <consumer> [--ref <ref>] <cartella>
  node tools/create-app/create-app.mjs --verifica-residui <cartella>
Prettier (per le righe che la rinomina allunga) viene da node_modules della base: eseguire prima npm ci nella base.
Altre opzioni: --base <repo della base>, --node-modules <cartella>, --senza-git, --residui-come-avviso`;

export function main(argv) {
  const opzioni = leggiArgomenti(argv);
  if (opzioni.help) {
    console.log(USO);
    return 0;
  }
  if (opzioni['verifica-residui']) {
    const residui = trovaResidui(opzioni['verifica-residui']);
    if (residui.length === 0) {
      console.log('Nessun residuo del nome della base');
      return 0;
    }
    stampaResidui(residui);
    return 1;
  }
  if (opzioni.posizionali.length !== 1) throw new ErroreCreateApp(`indicare una sola cartella di destinazione\n${USO}`);
  creaConsumer(opzioni);
  return 0;
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    process.exitCode = main(process.argv.slice(2));
  } catch (e) {
    if (!(e instanceof ErroreCreateApp)) throw e;
    console.error(`create-app: ${e.message}`);
    process.exitCode = e.codice;
  }
}
