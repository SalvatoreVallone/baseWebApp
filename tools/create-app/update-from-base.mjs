#!/usr/bin/env node
// update-from-base (B5, D3-B): porta in un consumer le modifiche della base fra il commit del suo
// manifest e un ref nuovo, con un merge a 3 vie come in B6. Solo moduli di Node.
//
//   node tools/create-app/update-from-base.mjs --consumer <cartella> --to <ref> [--genera-vecchio-con <ref>] [--forza]
//
// I due lati si generano con create-app (ciascuno con lo script del proprio ref, o del ref di
// --genera-vecchio-con per il lato vecchio), si committano in un repository temporaneo e il
// secondo si applica al consumer con `git cherry-pick --no-commit`: base del merge = generato
// vecchio, nostro = consumer, loro = generato nuovo. Nessun commit: le modifiche e gli eventuali
// conflitti restano nel working tree. Uscita: 0 delta pulito, 1 conflitti, 2 errore.
import { spawnSync } from 'node:child_process';
import { existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { ErroreCreateApp, REGOLE, git, validaCommitManifest, validaRef } from './create-app.mjs';

const QUI = dirname(fileURLToPath(import.meta.url));
const SCRIPT = 'tools/create-app/create-app.mjs';
const IDENTITA = ['-c', 'user.name=create-app', '-c', 'user.email=create-app@localhost', '-c', 'commit.gpgsign=false'];

function leggiArgomenti(argv) {
  const opzioni = {};
  const conValore = new Set(['--consumer', '--to', '--genera-vecchio-con', '--base', '--node-modules']);
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    if (a === '--forza') {
      opzioni.forza = true;
      continue;
    }
    if (!conValore.has(a)) throw new ErroreCreateApp(`opzione sconosciuta: ${a}`);
    if (i + 1 >= argv.length) throw new ErroreCreateApp(`${a} richiede un valore`);
    opzioni[a.slice(2)] = argv[++i];
  }
  if (!opzioni.consumer) throw new ErroreCreateApp('--consumer è obbligatorio');
  if (!opzioni.to) throw new ErroreCreateApp('--to è obbligatorio');
  validaRef(opzioni.to, '--to');
  validaRef(opzioni['genera-vecchio-con'], '--genera-vecchio-con');
  return opzioni;
}

/** Estrae `tools/create-app/` di un ref in una cartella (lo script con cui si genera quel lato). */
function estraiScript(repoBase, ref, cartella) {
  const r = spawnSync('git', ['ls-tree', '--name-only', ref, SCRIPT], { cwd: repoBase, encoding: 'utf8' });
  if (r.status !== 0 || r.stdout.trim() === '') {
    throw new ErroreCreateApp(
      `il ref ${ref} non ha ${SCRIPT}: per un consumer creato prima di create-app usare --genera-vecchio-con <ref>`,
    );
  }
  const archivio = spawnSync('git', ['archive', '--format=tar', ref, 'tools/create-app'], { cwd: repoBase, maxBuffer: 256 * 1024 * 1024 });
  if (archivio.status !== 0) throw new ErroreCreateApp(`git archive ${ref}: ${archivio.stderr.toString().trim()}`);
  mkdirSync(cartella, { recursive: true });
  const tar = spawnSync('tar', ['-x', '-C', cartella], { input: archivio.stdout });
  if (tar.status !== 0) throw new ErroreCreateApp(`tar: ${tar.stderr.toString().trim()}`);
  return join(cartella, SCRIPT);
}

/** Genera un lato del delta con lo script indicato. */
function generaLato({ script, repoBase, nodeModules, commit, consumer, cartella, residuiComeAvviso }) {
  const args = [script, '--base', repoBase, '--node-modules', nodeModules, '--ref', commit, '--da-consumer', consumer, '--senza-git'];
  if (residuiComeAvviso) args.push('--residui-come-avviso');
  args.push(cartella);
  const r = spawnSync(process.execPath, args, { encoding: 'utf8' });
  if (r.status !== 0) throw new ErroreCreateApp(`generazione del lato ${commit.slice(0, 7)} fallita:\n${r.stderr.trim()}`);
  if (r.stderr.trim()) console.error(r.stderr.trim());
}

/** Committa una cartella generata nel repository temporaneo (git-dir separato). */
function committa(gitDir, cartella, messaggio) {
  const g = args => git(cartella, ['--git-dir', gitDir, '--work-tree', cartella, '-c', 'core.autocrlf=false', ...IDENTITA, ...args]);
  g(['add', '-A', '-f', '.']);
  g(['commit', '-q', '--allow-empty', '-m', messaggio]);
  return g(['rev-parse', 'HEAD']).trim();
}

export function aggiorna(opzioni) {
  const consumer = resolve(opzioni.consumer);
  const repoBase = opzioni.base ? resolve(opzioni.base) : git(QUI, ['rev-parse', '--show-toplevel']).trim();
  // Prettier della base per entrambi i lati (create-app.mjs, formatta): stessa versione, stesso formato.
  const nodeModules = resolve(opzioni['node-modules'] ?? join(repoBase, 'node_modules'));
  const fileManifest = join(consumer, REGOLE.manifest);
  // Lettura diretta, senza existsSync prima: niente finestra fra controllo e uso (CodeQL js/file-system-race).
  let testoManifest;
  try {
    testoManifest = readFileSync(fileManifest, 'utf8');
  } catch {
    throw new ErroreCreateApp(`--consumer "${consumer}": manca ${REGOLE.manifest} (docs/create-app.md, "Agganciare")`);
  }
  if (git(consumer, ['status', '--porcelain', '--untracked-files=all']).trim() !== '') {
    throw new ErroreCreateApp(`--consumer "${consumer}": working tree non pulito, committare o mettere da parte le modifiche`);
  }
  const manifest = JSON.parse(testoManifest);
  const vecchio = manifest.base?.commit;
  validaCommitManifest(vecchio);
  const risolvi = ref => {
    try {
      return git(repoBase, ['rev-parse', '--verify', '-q', `${ref}^{commit}`]).trim();
    } catch {
      throw new ErroreCreateApp(`ref ${ref} non trovato nella base ${repoBase} (git fetch?)`);
    }
  };
  const commitVecchio = risolvi(vecchio);
  const commitNuovo = risolvi(opzioni.to);
  const generatoreVecchio = opzioni['genera-vecchio-con'] ? risolvi(opzioni['genera-vecchio-con']) : commitVecchio;
  const avanti = spawnSync('git', ['merge-base', '--is-ancestor', commitVecchio, commitNuovo], { cwd: repoBase });
  if (avanti.status !== 0 && !opzioni.forza) {
    throw new ErroreCreateApp(
      `--to ${opzioni.to}: ${commitNuovo.slice(0, 7)} non discende dal commit del manifest ${commitVecchio.slice(0, 7)} ` +
        '(ref sbagliato o tornare indietro?); usare --forza per applicare comunque il delta',
    );
  }

  const tmp = mkdtempSync(join(tmpdir(), 'update-from-base-'));
  try {
    const scriptVecchio = estraiScript(repoBase, generatoreVecchio, join(tmp, 'script-vecchio'));
    const scriptNuovo = estraiScript(repoBase, commitNuovo, join(tmp, 'script-nuovo'));
    const lato = (script, commit, nome, residuiComeAvviso) => {
      const cartella = join(tmp, nome);
      generaLato({ script, repoBase, nodeModules, commit, consumer, cartella, residuiComeAvviso });
      return cartella;
    };
    // Il lato vecchio generato con uno script più recente (--genera-vecchio-con) può avere residui:
    // si segnalano senza fermarsi, il delta resta corretto per i file che li contengono.
    const latoVecchio = lato(scriptVecchio, commitVecchio, 'vecchio', true);
    const latoNuovo = lato(scriptNuovo, commitNuovo, 'nuovo', false);

    const gitDir = join(tmp, 'delta.git');
    git(tmp, ['init', '-q', '--bare', gitDir]);
    committa(gitDir, latoVecchio, `base ${commitVecchio.slice(0, 7)}`);
    const delta = committa(gitDir, latoNuovo, `Aggiornamento dalla base ${commitVecchio.slice(0, 7)} → ${commitNuovo.slice(0, 7)}`);

    git(consumer, ['fetch', '-q', '--no-tags', gitDir, delta]);
    const pick = spawnSync('git', ['-c', 'core.autocrlf=false', 'cherry-pick', '--no-commit', delta], { cwd: consumer, encoding: 'utf8' });
    const conflitti = git(consumer, ['diff', '--name-only', '--diff-filter=U'])
      .split('\n')
      .filter(Boolean)
      .filter(f => f !== REGOLE.manifest);
    if (
      pick.status !== 0 &&
      conflitti.length === 0 &&
      !existsSync(resolve(consumer, git(consumer, ['rev-parse', '--git-path', 'MERGE_MSG']).trim()))
    ) {
      throw new ErroreCreateApp(`cherry-pick fallito: ${pick.stderr.trim()}`);
    }
    spawnSync('git', ['cherry-pick', '--quit'], { cwd: consumer });

    // Il manifest punta sempre al ref nuovo, anche se scritto a mano (D10) o in conflitto.
    writeFileSync(fileManifest, readFileSync(join(latoNuovo, REGOLE.manifest)));
    git(consumer, ['add', REGOLE.manifest]);

    console.log(`Delta della base ${commitVecchio.slice(0, 7)} → ${commitNuovo.slice(0, 7)} applicato in ${consumer}, senza commit.`);
    if (conflitti.length > 0) {
      console.log(`File in conflitto (${conflitti.length}), da risolvere prima del commit (docs/create-app.md, "Conflitti ricorrenti"):`);
      for (const f of conflitti) console.log(`  ${f}`);
      return 1;
    }
    console.log('Nessun conflitto. Verificare, poi committare e aprire la PR di aggiornamento.');
    return 0;
  } finally {
    rmSync(tmp, { recursive: true, force: true });
  }
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    process.exitCode = aggiorna(leggiArgomenti(process.argv.slice(2)));
  } catch (e) {
    if (!(e instanceof ErroreCreateApp)) throw e;
    console.error(`update-from-base: ${e.message}`);
    process.exitCode = 2;
  }
}
