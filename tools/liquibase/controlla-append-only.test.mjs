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

  test('deroga versionata: il file è ammesso e la deroga si stampa', () => {
    scrivi(CHANGELOG, leggi(CHANGELOG).replace('varchar(10)', 'varchar(30)'));
    scrivi('tools/liquibase/eccezioni-append-only.json', JSON.stringify({ eccezioni: [{ file: CHANGELOG, motivo: 'prova' }] }));
    commit('riscrive con deroga');
    const r = controlla();
    assert.equal(r.codice, 0, r.err);
    assert.match(r.out, new RegExp(`${CHANGELOG}: modificato \\(eccezione: prova\\)`));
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

  test('argomenti mancanti', () => {
    const r = spawnSync(process.execPath, [SCRIPT], { cwd: repo, encoding: 'utf8' });
    assert.equal(r.status, 2);
    assert.match(r.stderr, /Uso:/);
  });
});
