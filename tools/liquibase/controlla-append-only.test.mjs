// Test del controllo append-only (B8, T2): `node --test tools/liquibase/*.test.mjs`.
// Ogni test lavora su un repository git temporaneo: `main` con un changelog, un CSV e master.xml,
// poi un ramo con le modifiche dello scenario.
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { after, beforeEach, describe, test } from 'node:test';
import { fileURLToPath } from 'node:url';

const SCRIPT = join(dirname(fileURLToPath(import.meta.url)), 'controlla-append-only.mjs');
const IDENTITA = ['-c', 'user.name=Test', '-c', 'user.email=test@example.org', '-c', 'commit.gpgsign=false'];
const LIQUIBASE = 'src/main/resources/config/liquibase';
const CHANGELOG = `${LIQUIBASE}/changelog/20261220074728_added_entity_Prodotto.xml`;
const CSV = `${LIQUIBASE}/fake-data/prodotto.csv`;
const MASTER = `${LIQUIBASE}/master.xml`;
const DATI = `${LIQUIBASE}/data/authority.csv`;
const ECCEZIONI = 'tools/liquibase/eccezioni-append-only.json';
const MASTER_INIZIALE = `<?xml version="1.0" encoding="utf-8"?>
<databaseChangeLog>
    <include file="config/liquibase/changelog/00000000000000_initial_schema.xml" relativeToChangelogFile="false"/>
    <include file="config/liquibase/changelog/20261220074728_added_entity_Prodotto.xml" relativeToChangelogFile="false"/>
    <!-- jhipster-needle-liquibase-add-changelog - JHipster will add liquibase changelogs here -->
    <!-- jhipster-needle-liquibase-add-incremental-changelog - JHipster will add incremental liquibase changelogs here -->
</databaseChangeLog>
`;

const radice = mkdtempSync(join(tmpdir(), 'append-only-test-'));
let repo;
let contatore = 0;

function git(...args) {
  const r = spawnSync('git', [...IDENTITA, ...args], { cwd: repo, encoding: 'utf8' });
  assert.equal(r.status, 0, `git ${args.join(' ')}: ${r.stderr}`);
  return r.stdout.trim();
}

function scrivi(percorso, testo) {
  mkdirSync(dirname(join(repo, percorso)), { recursive: true });
  writeFileSync(join(repo, percorso), testo);
}

function leggi(percorso) {
  return readFileSync(join(repo, percorso), 'utf8');
}

/** Blob del file nell'indice (dopo `git add`) o in un ref. */
function blob(percorso, ref = '') {
  return git('rev-parse', `${ref}:${percorso}`);
}

function deroga(eccezioni) {
  scrivi(ECCEZIONI, JSON.stringify({ eccezioni }));
}

function commit(messaggio) {
  git('add', '-A');
  git('commit', '-q', '-m', messaggio);
}

function controlla(base = 'main') {
  const r = spawnSync(process.execPath, [SCRIPT, '--base', base], { cwd: repo, encoding: 'utf8' });
  return { codice: r.status, out: r.stdout, err: r.stderr };
}

beforeEach(() => {
  repo = join(radice, `repo${++contatore}`);
  mkdirSync(repo);
  git('init', '-q', '-b', 'main');
  scrivi(CHANGELOG, '<databaseChangeLog>\n    <column name="nome" type="varchar(10)"/>\n</databaseChangeLog>\n');
  scrivi(CSV, 'id;nome\n1;uno\n');
  scrivi(MASTER, MASTER_INIZIALE);
  scrivi(DATI, 'name\nROLE_ADMIN\nROLE_USER\n');
  scrivi('tools/liquibase/eccezioni-append-only.json', '{ "eccezioni": [] }\n');
  commit('main');
  git('switch', '-q', '-c', 'ramo');
});

after(() => rmSync(radice, { recursive: true, force: true }));

describe('violazioni: uscita 1 con file e motivo', () => {
  test('changelog modificato', () => {
    scrivi(CHANGELOG, leggi(CHANGELOG).replace('varchar(10)', 'varchar(30)'));
    commit('riscrive');
    const r = controlla();
    assert.equal(r.codice, 1, r.out);
    assert.match(r.err, new RegExp(`${CHANGELOG}: modificato`));
    assert.match(r.err, /1 violazioni/);
  });

  test('CSV modificato e changelog cancellato, entrambi elencati', () => {
    scrivi(CSV, 'id;nome\n1;unouno\n');
    rmSync(join(repo, CHANGELOG));
    commit('modifica e cancella');
    const r = controlla();
    assert.equal(r.codice, 1);
    assert.match(r.err, new RegExp(`${CSV}: modificato`));
    assert.match(r.err, new RegExp(`${CHANGELOG}: cancellato`));
    assert.match(r.err, /2 violazioni/);
  });

  test('changelog rinominato', () => {
    git('mv', CHANGELOG, `${LIQUIBASE}/changelog/20261220074728_added_entity_Articolo.xml`);
    commit('rinomina');
    const r = controlla();
    assert.equal(r.codice, 1);
    assert.match(r.err, new RegExp(`${CHANGELOG}: rinominato in .*_added_entity_Articolo\\.xml`));
  });

  test('riga tolta da master.xml', () => {
    scrivi(MASTER, MASTER_INIZIALE.replace(/.*added_entity_Prodotto.*\n/, ''));
    commit('toglie');
    const r = controlla();
    assert.equal(r.codice, 1);
    assert.match(
      r.err,
      new RegExp(`${MASTER}: riga tolta o cambiata: <include file="config/liquibase/changelog/20261220074728_added_entity_Prodotto\\.xml"`),
    );
  });

  test('riga cambiata in master.xml', () => {
    scrivi(
      MASTER,
      MASTER_INIZIALE.replace(
        'relativeToChangelogFile="false"/>\n    <!-- jhipster-needle-liquibase-add-changelog',
        'relativeToChangelogFile="true"/>\n    <!-- jhipster-needle-liquibase-add-changelog',
      ),
    );
    commit('cambia');
    const r = controlla();
    assert.equal(r.codice, 1);
    assert.match(r.err, /master\.xml: riga tolta o cambiata: .*added_entity_Prodotto\.xml" relativeToChangelogFile="false"\/>/);
  });

  test('CSV di config/liquibase/data modificato', () => {
    scrivi(DATI, 'name\nROLE_ADMIN\nROLE_USER\nROLE_NUOVO\n');
    commit('ruolo nel CSV');
    const r = controlla();
    assert.equal(r.codice, 1);
    assert.match(r.err, new RegExp(`${DATI}: modificato`));
  });

  test('changelog fuori da changelog/, data/ e fake-data/', () => {
    for (const altro of [`${LIQUIBASE}/extra/x.xml`, `${LIQUIBASE}/base.xml`]) {
      git('switch', '-q', 'main');
      scrivi(altro, '<databaseChangeLog/>\n');
      commit(`main con ${altro}`);
      git('switch', '-q', '-c', `ramo-${altro.length}`);
      scrivi(altro, '<databaseChangeLog><changeSet/></databaseChangeLog>\n');
      commit('modifica');
      const r = controlla();
      assert.equal(r.codice, 1, r.out);
      assert.match(r.err, new RegExp(`${altro}: modificato`));
      assert.match(r.err, /1 violazioni/);
    }
  });

  test('permessi e contenuto cambiati insieme', () => {
    scrivi(CHANGELOG, leggi(CHANGELOG).replace('varchar(10)', 'varchar(30)'));
    commit('riscrive');
    git('update-index', '--chmod=+x', CHANGELOG);
    git('commit', '-q', '-m', 'permessi');
    const r = controlla();
    assert.equal(r.codice, 1, r.out);
    assert.match(r.err, new RegExp(`${CHANGELOG}: modificato`));
  });

  test('deroga già in main, nuova modifica: violazione', () => {
    scrivi(CHANGELOG, leggi(CHANGELOG).replace('varchar(10)', 'varchar(30)'));
    git('add', '-A');
    deroga([{ file: CHANGELOG, blob: blob(CHANGELOG), motivo: 'prova' }]);
    commit('riscrive con deroga');
    git('switch', '-q', 'main');
    git('merge', '-q', '--ff-only', 'ramo');
    git('switch', '-q', '-c', 'ramo2');
    scrivi(CHANGELOG, leggi(CHANGELOG).replace('varchar(30)', 'varchar(40)'));
    commit('riscrive ancora');
    const r = controlla();
    assert.equal(r.codice, 1, r.out);
    assert.match(r.err, new RegExp(`${CHANGELOG}: modificato\n`));
    assert.match(r.err, new RegExp(`${CHANGELOG}: eccezione con blob [0-9a-f]+, ma in HEAD il file è [0-9a-f]+`));
  });

  test('voce con blob sbagliato: violazione', () => {
    scrivi(CHANGELOG, leggi(CHANGELOG).replace('varchar(10)', 'varchar(30)'));
    deroga([{ file: CHANGELOG, blob: '0'.repeat(40), motivo: 'prova' }]);
    commit('deroga col blob sbagliato');
    const r = controlla();
    assert.equal(r.codice, 1);
    assert.match(r.err, new RegExp(`${CHANGELOG}: modificato\n`));
    assert.match(r.err, /eccezione con blob 0{40}/);
  });

  test('voce che non deroga niente: solo avviso, uscita 0', () => {
    deroga([{ file: CSV, blob: blob(CSV, 'main'), motivo: 'prova' }]);
    commit('deroga inutile');
    const r = controlla();
    assert.equal(r.codice, 0);
    assert.match(r.out, new RegExp(`::warning::${CSV}: eccezione che non deroga nessuna violazione`));
  });
});

describe('deroghe valide: uscita 0', () => {
  test('file modificato con la deroga del suo blob in HEAD', () => {
    scrivi(CHANGELOG, leggi(CHANGELOG).replace('varchar(10)', 'varchar(30)'));
    git('add', '-A');
    deroga([{ file: CHANGELOG, blob: blob(CHANGELOG), motivo: 'prova' }]);
    commit('riscrive con deroga');
    const r = controlla();
    assert.equal(r.codice, 0, r.err);
    assert.match(r.out, new RegExp(`${CHANGELOG}: modificato \\(eccezione: prova\\)`));
  });

  test('file cancellato con la deroga "cancellato"', () => {
    rmSync(join(repo, CSV));
    deroga([{ file: CSV, blob: 'cancellato', motivo: 'prova' }]);
    commit('cancella con deroga');
    assert.equal(controlla().codice, 0);
  });
});

describe('modifiche ammesse: uscita 0', () => {
  test('file nuovi e righe aggiunte in mezzo a master.xml', () => {
    const nuovo = `${LIQUIBASE}/changelog/20261221090000_added_entity_Cliente.xml`;
    scrivi(nuovo, '<databaseChangeLog/>\n');
    scrivi(`${LIQUIBASE}/fake-data/20261221090000_entity_cliente.csv`, 'id\n1\n');
    scrivi(
      MASTER,
      MASTER_INIZIALE.replace(
        '    <!-- jhipster-needle-liquibase-add-changelog ',
        `    <include file="config/liquibase/changelog/20261221090000_added_entity_Cliente.xml" relativeToChangelogFile="false"/>\n    <!-- jhipster-needle-liquibase-add-changelog `,
      ),
    );
    commit('nuova entità');
    const r = controlla();
    assert.equal(r.codice, 0, r.err);
    assert.match(r.out, /nessuna violazione/);
  });

  test('cambio dei soli permessi, anche di master.xml', () => {
    git('update-index', '--chmod=+x', CHANGELOG, MASTER);
    git('commit', '-q', '-m', 'permessi');
    const r = controlla();
    assert.equal(r.codice, 0, r.err);
    assert.match(r.out, /nessuna violazione/);
  });

  test('changelog aggiunto nel ramo e corretto dopo', () => {
    const nuovo = `${LIQUIBASE}/changelog/20261221090000_added_entity_Prodotto_note.xml`;
    scrivi(nuovo, '<addColumn/><dropColumn/>\n');
    commit('generato');
    scrivi(nuovo, '<renameColumn/>\n');
    commit('corretto');
    assert.equal(controlla().codice, 0);
  });

  test('main avanzato dopo il ramo: conta solo il ramo (merge-base)', () => {
    git('switch', '-q', 'main');
    scrivi(CHANGELOG, leggi(CHANGELOG).replace('varchar(10)', 'varchar(20)'));
    commit('main cambia');
    git('switch', '-q', 'ramo');
    assert.equal(controlla().codice, 0);
  });
});

describe('errori: uscita 2', () => {
  test('ref inesistente', () => {
    const r = controlla('non-esiste');
    assert.equal(r.codice, 2);
    assert.match(r.err, /--base "non-esiste": ref inesistente/);
  });

  test('eccezione senza motivo', () => {
    scrivi('tools/liquibase/eccezioni-append-only.json', JSON.stringify({ eccezioni: [{ file: CHANGELOG }] }));
    commit('deroga incompleta');
    const r = controlla();
    assert.equal(r.codice, 2);
    assert.match(r.err, /motivo/);
  });

  test('eccezione senza blob', () => {
    deroga([{ file: CHANGELOG, motivo: 'prova' }]);
    commit('deroga senza blob');
    const r = controlla();
    assert.equal(r.codice, 2);
    assert.match(r.err, /"blob" è l'hash del file in HEAD/);
  });

  test('ref che inizia con "-"', () => {
    const r = controlla('--output=/tmp/x');
    assert.equal(r.codice, 2);
    assert.match(r.err, /un ref non può iniziare con "-"/);
  });

  test('argomenti mancanti', () => {
    const r = spawnSync(process.execPath, [SCRIPT], { cwd: repo, encoding: 'utf8' });
    assert.equal(r.status, 2);
    assert.match(r.stderr, /Uso:/);
  });
});
