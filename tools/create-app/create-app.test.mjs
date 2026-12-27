// Test di create-app e update-from-base (B5, T8): `node --test tools/create-app/*.test.mjs`.
// Lavorano su una base temporanea: l'albero di HEAD della base più gli script di questa cartella,
// committati come commit X; gli scenari di aggiornamento aggiungono un commit Y.
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import {
  closeSync,
  cpSync,
  existsSync,
  fstatSync,
  mkdirSync,
  mkdtempSync,
  openSync,
  readFileSync,
  readdirSync,
  rmSync,
  statSync,
  writeFileSync,
} from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { after, before, describe, test } from 'node:test';
import { fileURLToPath } from 'node:url';

const QUI = dirname(fileURLToPath(import.meta.url));
const RADICE = join(QUI, '..', '..');
const REGOLE = JSON.parse(readFileSync(join(QUI, 'regole.json'), 'utf8'));
const PARAMETRI = ['--base-name', 'shopOnlineApp', '--package', 'it.example.shop', '--repo', 'acme/shop-online'];
const IDENTITA = ['-c', 'user.name=Test', '-c', 'user.email=test@example.org', '-c', 'commit.gpgsign=false'];

let tmp;
let base;

function esegui(comando, args, cwd) {
  const r = spawnSync(comando, args, { cwd, encoding: 'utf8', maxBuffer: 256 * 1024 * 1024 });
  if (r.error) throw r.error;
  return { codice: r.status, out: r.stdout, err: r.stderr };
}

function git(cwd, ...args) {
  const r = esegui('git', [...IDENTITA, ...args], cwd);
  assert.equal(r.codice, 0, `git ${args.join(' ')}: ${r.err}`);
  return r.out.trim();
}

/** Esegue uno script della base temporanea (quello committato, non quello di questa cartella). */
function script(nome, ...args) {
  // Prettier della base vera: quella temporanea non ha node_modules.
  const opzioni = args[0] === '--verifica-residui' ? [] : ['--node-modules', join(RADICE, 'node_modules')];
  return esegui(process.execPath, [join(base, 'tools', 'create-app', nome), ...opzioni, ...args], tmp);
}

function creaConsumer(nome, ...extra) {
  const cartella = join(tmp, nome);
  const r = script('create-app.mjs', ...PARAMETRI, ...extra, cartella);
  assert.equal(r.codice, 0, r.err);
  return cartella;
}

/** Consumer creato e con il primo commit, come dopo i passi di docs/create-app.md. */
function consumerCommittato(nome, ...extra) {
  const cartella = creaConsumer(nome, ...extra);
  git(cartella, 'add', '-A');
  git(cartella, 'commit', '-q', '-m', 'Creazione');
  return cartella;
}

function scrivi(radice, percorso, testo) {
  mkdirSync(dirname(join(radice, percorso)), { recursive: true });
  writeFileSync(join(radice, percorso), testo);
}

function leggi(radice, percorso) {
  return readFileSync(join(radice, percorso), 'utf8');
}

/** Sostituisce la prima riga di un file. */
function primaRiga(radice, percorso, nuova) {
  const righe = leggi(radice, percorso).split('\n');
  righe[0] = nuova;
  scrivi(radice, percorso, righe.join('\n'));
}

function albero(cartella) {
  const voci = new Map();
  const visita = dir => {
    for (const v of readdirSync(dir, { withFileTypes: true })) {
      if (v.name === '.git') continue;
      const pieno = join(dir, v.name);
      if (v.isDirectory()) visita(pieno);
      else {
        // Stat e lettura sullo stesso descrittore: niente finestra fra controllo e uso (CodeQL js/file-system-race).
        const fd = openSync(pieno, 'r');
        try {
          voci.set(pieno.slice(cartella.length + 1), `${fstatSync(fd).mode.toString(8)} ${readFileSync(fd).toString('base64')}`);
        } finally {
          closeSync(fd);
        }
      }
    }
  };
  visita(cartella);
  return voci;
}

before(() => {
  tmp = mkdtempSync(join(tmpdir(), 'create-app-test-'));
  base = join(tmp, 'base');
  mkdirSync(base);
  git(base, 'init', '-q', '-b', 'main');
  const archivio = spawnSync('git', ['archive', '--format=tar', 'HEAD'], { cwd: RADICE, maxBuffer: 256 * 1024 * 1024 });
  assert.equal(archivio.status, 0, archivio.stderr?.toString());
  assert.equal(spawnSync('tar', ['-x', '-C', base], { input: archivio.stdout }).status, 0);
  rmSync(join(base, 'tools', 'create-app'), { recursive: true, force: true });
  cpSync(QUI, join(base, 'tools', 'create-app'), { recursive: true });
  git(base, 'add', '-A');
  git(base, 'commit', '-q', '-m', 'X');
});

after(() => rmSync(tmp, { recursive: true, force: true }));

describe('validazione dei parametri (AC2)', () => {
  const casi = [
    ['--base-name senza suffisso App', ['--base-name', 'shop'], '--base-name'],
    ['--base-name della base', ['--base-name', 'baseWebApp'], '--base-name'],
    ['--base-name non camelCase', ['--base-name', 'ShopApp'], '--base-name'],
    ['--base-name con il nome della base', ['--base-name', 'myBaseWebAppApp'], '--base-name'],
    ['--package con il nome della base', ['--package', 'it.basewebapp.shop'], '--package'],
    ['--package sotto quello della base', ['--package', 'com.basewebapp.shop'], '--package'],
    ['--package non minuscolo', ['--package', 'It.Example'], '--package'],
    ['--repo senza owner', ['--repo', 'acme'], '--repo'],
  ];
  for (const [nome, sostituzione, parametro] of casi) {
    test(nome, () => {
      const args = [...PARAMETRI];
      args[args.indexOf(sostituzione[0]) + 1] = sostituzione[1];
      const cartella = join(tmp, `invalido-${parametro.slice(2)}-${sostituzione[1]}`);
      const r = script('create-app.mjs', ...args, cartella);
      assert.notEqual(r.codice, 0);
      assert.match(r.err, new RegExp(parametro));
      assert.equal(existsSync(cartella), false);
    });
  }

  test('cartella non vuota', () => {
    const cartella = join(tmp, 'non-vuota');
    scrivi(cartella, 'presente.txt', 'x');
    const r = script('create-app.mjs', ...PARAMETRI, cartella);
    assert.notEqual(r.codice, 0);
    assert.match(r.err, /non è vuota/);
    assert.deepEqual(readdirSync(cartella), ['presente.txt']);
  });

  test('ref che inizia con "-"', () => {
    const cartella = join(tmp, 'ref-opzione');
    const r = script('create-app.mjs', ...PARAMETRI, '--ref', '--output=x', cartella);
    assert.equal(r.codice, 2, r.err);
    assert.match(r.err, /--ref "--output=x"/);
    assert.equal(existsSync(cartella), false);
  });

  test('--da-consumer con base.commit non valido nel manifest', () => {
    const finto = join(tmp, 'consumer-finto');
    scrivi(finto, '.basewebapp.json', JSON.stringify({ base: { commit: '--output=x' }, baseName: 'shopOnlineApp' }));
    scrivi(finto, '.yo-rc.json', JSON.stringify({ 'generator-jhipster': { jwtSecretKey: 'segreto' } }));
    const cartella = join(tmp, 'da-finto');
    const r = script('create-app.mjs', '--da-consumer', finto, cartella);
    assert.equal(r.codice, 2, r.err);
    assert.match(r.err, /base\.commit "--output=x"/);
    assert.equal(existsSync(cartella), false);
  });
});

describe('Prettier della base (D2 rivista)', () => {
  test('senza node_modules: uscita 2 e nessun file creato', () => {
    const cartella = join(tmp, 'senza-node-modules');
    const r = script('create-app.mjs', ...PARAMETRI, '--node-modules', join(tmp, 'non-esiste'), cartella);
    assert.equal(r.codice, 2, r.err);
    assert.match(r.err, /Prettier non trovato .*npm ci/);
    assert.equal(existsSync(cartella), false);
  });

  test("Prettier che fallisce: la cartella torna com'era", () => {
    const finto = join(tmp, 'node-modules-finto');
    scrivi(finto, 'prettier/package.json', '{"version":"0.0.0"}\n');
    scrivi(finto, 'prettier/bin/prettier.cjs', "console.error('rotto'); process.exit(1);\n");
    const nuova = join(tmp, 'prettier-rotto');
    let r = script('create-app.mjs', ...PARAMETRI, '--node-modules', finto, nuova);
    assert.equal(r.codice, 2, r.err);
    assert.match(r.err, /avviso: Prettier 0\.0\.0/);
    assert.match(r.err, /Prettier: rotto/);
    assert.equal(existsSync(nuova), false);
    const vuota = join(tmp, 'prettier-rotto-vuota');
    mkdirSync(vuota);
    r = script('create-app.mjs', ...PARAMETRI, '--node-modules', finto, vuota);
    assert.equal(r.codice, 2, r.err);
    assert.deepEqual(readdirSync(vuota), []);
  });
});

describe('creazione', () => {
  let consumer;
  before(() => {
    consumer = creaConsumer('consumer');
  });

  test('repository git senza commit, manifest, package e permessi (AC1)', () => {
    assert.equal(git(consumer, 'symbolic-ref', '--short', 'HEAD'), 'main');
    assert.notEqual(esegui('git', ['rev-parse', '--verify', '-q', 'HEAD'], consumer).codice, 0);
    const manifest = JSON.parse(leggi(consumer, '.basewebapp.json'));
    assert.equal(manifest.base.commit, git(base, 'rev-parse', 'HEAD'));
    assert.deepEqual([manifest.baseName, manifest.packageName, manifest.repo], ['shopOnlineApp', 'it.example.shop', 'acme/shop-online']);
    assert.ok(existsSync(join(consumer, 'src/main/java/it/example/shop/ShopOnlineApp.java')));
    assert.ok(existsSync(join(consumer, 'src/test/java/it/example/shop')));
    assert.equal(existsSync(join(consumer, 'src/main/java/com')), false);
    for (const f of REGOLE.eseguibiliAttesi) assert.equal(statSync(join(consumer, f)).mode & 0o111, 0o111, f);
  });

  test('rinomina e token protetti (AC3)', () => {
    const pom = leggi(consumer, 'pom.xml');
    assert.match(pom, /<groupId>it\.example\.shop<\/groupId>/);
    assert.match(pom, /<artifactId>shop-online-app<\/artifactId>/);
    assert.match(pom, /<name>Shop Online App<\/name>/);
    assert.match(pom, /<start-class>it\.example\.shop\.ShopOnlineApp<\/start-class>/);
    assert.match(pom, /<groupId>io\.github\.salvatorevallone\.basewebapp<\/groupId>\s*<artifactId>ai-ml-integration-starter/);
    for (const lingua of ['en', 'it']) {
      assert.equal(JSON.parse(leggi(consumer, `src/main/webapp/i18n/${lingua}/global.json`)).global.title, 'ShopOnlineApp');
      assert.ok(JSON.parse(leggi(consumer, `src/main/webapp/i18n/${lingua}/adminAuthority.json`)).shopOnlineApp);
    }
    assert.match(leggi(consumer, '.github/workflows/image.yml'), /ghcr\.io\/\$\{OWNER,,\}\/shoponlineapp/);
    assert.match(leggi(consumer, 'src/main/resources/config/application-dev.yml'), /localhost:5432\/shopOnlineApp/);
    const yo = JSON.parse(leggi(consumer, '.yo-rc.json'))['generator-jhipster'];
    assert.deepEqual([yo.baseName, yo.packageName], ['shopOnlineApp', 'it.example.shop']);
    // B8: changelog incrementali, quelli già applicati non si riscrivono.
    assert.equal(yo.incrementalChangelog, true);
    assert.equal(script('create-app.mjs', '--verifica-residui', consumer).codice, 0);
  });

  test('esclusioni e riscritture (AC5)', () => {
    for (const f of [
      'starters',
      'tools/create-app',
      'LICENSE',
      '.github/workflows/starter-ci.yml',
      '.github/workflows/starter-release.yml',
    ]) {
      assert.equal(existsSync(join(consumer, f)), false, f);
    }
    assert.deepEqual(readdirSync(join(consumer, 'specs')), ['README.md']);
    assert.doesNotMatch(leggi(consumer, '.github/dependabot.yml'), /starters\//);
    assert.doesNotMatch(leggi(consumer, '.github/workflows/ci.yml'), /tools\/create-app|starters\//);
    // B8: il controllo append-only arriva al consumer, script e passo del job Backend.
    assert.ok(existsSync(join(consumer, 'tools/liquibase/controlla-append-only.mjs')));
    assert.ok(existsSync(join(consumer, 'tools/liquibase/eccezioni-append-only.json')));
    assert.match(leggi(consumer, '.github/workflows/ci.yml'), /node tools\/liquibase\/controlla-append-only\.mjs --base "\$BASE_REF"/);
    // B12: regole Java e script per il codice generato.
    assert.ok(existsSync(join(consumer, 'checkstyle-java.xml')));
    assert.ok(existsSync(join(consumer, 'tools/regole-java/completa-generato.mjs')));
    assert.match(leggi(consumer, '.github/workflows/ci.yml'), /checkstyle:check@regole-java/);
    // Rinomina parziale: descrive il framework, cambia solo il package Java dell'app.
    const piattaforma = leggi(base, 'docs/piattaforma-base.md');
    const solaRinominaPackage = piattaforma.replace(/com\.basewebapp(?!\.platform\.ai)/g, 'it.example.shop');
    assert.equal(leggi(consumer, 'docs/piattaforma-base.md'), solaRinominaPackage);
    assert.match(leggi(consumer, '.claude/README.md'), /baseWebApp/);
    assert.ok(existsSync(join(consumer, 'entities.jdl')));
    assert.match(leggi(consumer, 'README.md'), /^# shopOnlineApp\n/);
    const sviluppo = leggi(consumer, 'docs/sviluppo-autonomo.md');
    const sviluppoBase = leggi(base, 'docs/sviluppo-autonomo.md');
    const titoli = t => t.split('\n').filter(r => /^#{2,3} /.test(r));
    assert.deepEqual(titoli(sviluppo), titoli(sviluppoBase));
    const sezione = (t, da, a) => t.slice(t.indexOf(da), t.indexOf(a));
    assert.doesNotMatch(sezione(sviluppo, '## 2. ', '### 2.3 '), /B0|B7/);
    assert.doesNotMatch(sezione(sviluppo, '## 6. ', '## 7. '), /B0|B7/);
    assert.equal(
      sezione(sviluppo, '## 3. ', '## 6. '),
      sezione(sviluppoBase, '## 3. ', '## 6. ').replaceAll('SalvatoreVallone/baseWebApp', 'acme/shop-online'),
    );
  });

  test('residuo intercettato con file e riga (AC4)', () => {
    const copia = join(tmp, 'consumer-residuo');
    cpSync(consumer, copia, { recursive: true });
    scrivi(copia, 'src/main/resources/nuovo.txt', 'prima riga\nservizio basewebapp\n');
    const r = script('create-app.mjs', '--verifica-residui', copia);
    assert.equal(r.codice, 1);
    assert.match(r.err, /src\/main\/resources\/nuovo\.txt:2: servizio basewebapp/);
  });

  test('segreti (AC6)', () => {
    const segreto = JSON.parse(leggi(consumer, '.yo-rc.json'))['generator-jhipster'].jwtSecretKey;
    const segretoBase = JSON.parse(leggi(base, '.yo-rc.json'))['generator-jhipster'].jwtSecretKey;
    assert.notEqual(segreto, segretoBase);
    assert.equal(Buffer.from(segreto, 'base64').length, 64);
    for (const f of REGOLE.segretoJwt.file) assert.ok(leggi(consumer, f).includes(segreto), f);
    for (const [f, contenuto] of albero(consumer)) {
      assert.ok(!Buffer.from(contenuto.split(' ')[1], 'base64').includes(segretoBase), f);
    }
    assert.ok(!leggi(consumer, '.basewebapp.json').includes(segreto));
    const altro = creaConsumer('consumer-altro');
    assert.notEqual(JSON.parse(leggi(altro, '.yo-rc.json'))['generator-jhipster'].jwtSecretKey, segreto);
  });

  test('determinismo con --da-consumer (AC7)', () => {
    const r = script('create-app.mjs', '--da-consumer', consumer, join(tmp, 'consumer-bis'));
    assert.equal(r.codice, 0, r.err);
    assert.deepEqual(albero(join(tmp, 'consumer-bis')), albero(consumer));
  });
});

describe('aggiornamento dalla base (AC14, AC15, AC16)', () => {
  const F1 = 'docs/guida-entita-jdl.md';
  const F2 = 'docs/convenzioni-api.md';
  const F3 = 'docs/deploy.md';
  let commitX;
  let commitY;
  let consumerConflitto;

  /** Consumer da X con una modifica committata in F1 e, se richiesto, in F2. */
  function consumerModificato(nome, conF2) {
    const c = consumerCommittato(nome, '--ref', commitX);
    primaRiga(c, F1, '# Guida del consumer');
    if (conF2) primaRiga(c, F2, '# Convenzioni del consumer');
    git(c, 'commit', '-q', '-am', 'Modifiche locali');
    return c;
  }

  before(() => {
    commitX = git(base, 'rev-parse', 'HEAD');
    primaRiga(base, F2, '# Convenzioni della base, nuova versione');
    scrivi(base, F3, `${leggi(base, F3)}\nRiga nuova della base: immagine ghcr.io/<owner>/basewebapp di baseWebApp.\n`);
    scrivi(base, 'starters/ai-ml-integration-starter/NUOVO.md', 'solo base\n');
    scrivi(base, 'specs/B99-prova/analisi.md', 'spec della base\n');
    const sviluppo = leggi(base, 'docs/sviluppo-autonomo.md');
    scrivi(
      base,
      'docs/sviluppo-autonomo.md',
      sviluppo.replace('### 2.1 Prossimi passi', '| B99 — Prova | riga della base | ⬜ | — | — |\n\n### 2.1 Prossimi passi'),
    );
    git(base, 'add', '-A');
    git(base, 'commit', '-q', '-m', 'Y');
    commitY = git(base, 'rev-parse', 'HEAD');
    consumerConflitto = consumerModificato('consumer-conflitto', true);
  });

  /** Verifica lo scenario con conflitto su F2 (AC14) e l'assenza dei contenuti della base (AC15). */
  function verificaConflitto(c, testaPrima, r) {
    assert.equal(r.codice, 1, r.err);
    assert.match(r.out, new RegExp(`^  ${F2}$`, 'm'));
    assert.match(leggi(c, F2), /^<<<<<<< /m);
    assert.equal(leggi(c, F1).split('\n')[0], '# Guida del consumer');
    assert.match(leggi(c, F3), /Riga nuova della base: immagine ghcr\.io\/<owner>\/shoponlineapp di shopOnlineApp\./);
    assert.equal(JSON.parse(leggi(c, '.basewebapp.json')).base.commit, commitY);
    assert.equal(git(c, 'rev-parse', 'HEAD'), testaPrima);
    assert.equal(existsSync(join(c, 'starters')), false);
    assert.equal(existsSync(join(c, 'specs/B99-prova')), false);
    assert.doesNotMatch(leggi(c, 'docs/sviluppo-autonomo.md'), /B99/);
  }

  test('con conflitto: F3 aggiornato e rinominato, F1 intatto, F2 in conflitto, uscita 1 (AC14, AC15)', () => {
    const testa = git(consumerConflitto, 'rev-parse', 'HEAD');
    verificaConflitto(consumerConflitto, testa, script('update-from-base.mjs', '--consumer', consumerConflitto, '--to', commitY));
  });

  test('senza conflitti: uscita 0', () => {
    const c = consumerModificato('consumer-pulito', false);
    const r = script('update-from-base.mjs', '--consumer', c, '--to', commitY);
    assert.equal(r.codice, 0, r.err);
    assert.equal(leggi(c, F2).split('\n')[0], '# Convenzioni della base, nuova versione');
    assert.equal(leggi(c, F1).split('\n')[0], '# Guida del consumer');
  });

  test('working tree non pulito: errore senza toccare nulla (AC15)', () => {
    const c = consumerModificato('consumer-sporco', false);
    scrivi(c, F3, 'modifica non committata\n');
    const r = script('update-from-base.mjs', '--consumer', c, '--to', commitY);
    assert.notEqual(r.codice, 0);
    assert.match(r.err, /non pulito/);
    assert.equal(leggi(c, F3), 'modifica non committata\n');
    assert.equal(JSON.parse(leggi(c, '.basewebapp.json')).base.commit, commitX);
  });

  test('--to che non discende dal commit del manifest: errore senza --forza', () => {
    const c = consumerCommittato('consumer-indietro', '--ref', commitY);
    const r = script('update-from-base.mjs', '--consumer', c, '--to', commitX);
    assert.equal(r.codice, 2, r.err);
    assert.match(r.err, /non discende .*--forza/);
    assert.equal(JSON.parse(leggi(c, '.basewebapp.json')).base.commit, commitY);
  });

  test('ref che iniziano con "-" e base.commit non valido: errore', () => {
    for (const opzione of ['--to', '--genera-vecchio-con']) {
      const args = ['--consumer', join(tmp, 'qualsiasi'), '--to', commitY, opzione, '--output=x'];
      const r = script('update-from-base.mjs', ...args);
      assert.equal(r.codice, 2, r.err);
      assert.match(r.err, new RegExp(`${opzione} "--output=x"`));
    }
    const c = join(tmp, 'consumer-manifest-invalido');
    mkdirSync(c);
    git(c, 'init', '-q', '-b', 'main');
    scrivi(c, '.basewebapp.json', JSON.stringify({ base: { commit: 'HEAD' } }));
    git(c, 'add', '-A');
    git(c, 'commit', '-q', '-m', 'Manifest');
    const r = script('update-from-base.mjs', '--consumer', c, '--to', commitY);
    assert.equal(r.codice, 2, r.err);
    assert.match(r.err, /base\.commit "HEAD" non è uno sha completo/);
  });

  test('aggancio con manifest scritto a mano e --genera-vecchio-con (AC16)', () => {
    const c = consumerModificato('consumer-agganciato', true);
    rmSync(join(c, '.basewebapp.json'));
    git(c, 'commit', '-q', '-am', 'Senza manifest');
    // Manifest scritto a mano come in docs/create-app.md: commit della base copiata e parametri.
    scrivi(
      c,
      '.basewebapp.json',
      JSON.stringify({
        base: { repository: REGOLE.base.repository, commit: commitX },
        versioneRegole: 1,
        baseName: 'shopOnlineApp',
        packageName: 'it.example.shop',
        repo: 'acme/shop-online',
      }),
    );
    git(c, 'add', '.basewebapp.json');
    git(c, 'commit', '-q', '-m', 'Manifest a mano');
    const testa = git(c, 'rev-parse', 'HEAD');
    verificaConflitto(c, testa, script('update-from-base.mjs', '--consumer', c, '--to', commitY, '--genera-vecchio-con', commitY));
  });
});
