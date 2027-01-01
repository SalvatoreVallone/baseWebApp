// Test dei controlli di smoke-test.sh che non richiedono un'istanza vera: `node --test tools/deploy/*.test.mjs`.
// Nel primo gruppo un server locale serve la pagina principale; lo script si ferma al controllo successivo, HSTS, che qui manca.
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { createServer } from 'node:http';
import { dirname, join } from 'node:path';
import { after, before, describe, test } from 'node:test';
import { fileURLToPath } from 'node:url';

const RADICE = join(dirname(fileURLToPath(import.meta.url)), '..', '..');
const SCRIPT = join(RADICE, 'src/main/docker/prod/smoke-test.sh');
const CSP = /content-security-policy: *"(.*)"/.exec(
  readFileSync(join(RADICE, 'src/main/resources/config/application-prod.yml'), 'utf8'),
)[1];

let server;
let pagina;

/** Esegue lo script su una pagina con questi tag nell'head e ne restituisce le righe. */
const esegui = async head => {
  pagina = `<!doctype html><html><head>${head}<script src="main.js" type="module"></script></head><body></body></html>`;
  const processo = spawn('bash', [SCRIPT, `http://localhost:${server.address().port}`, '--no-http-redirect']);
  let uscita = '';
  processo.stdout.on('data', dati => (uscita += dati));
  processo.stderr.on('data', dati => (uscita += dati));
  await new Promise(fatto => processo.on('close', fatto));
  return uscita;
};

describe('smoke-test.sh, script inline nella pagina principale', () => {
  before(async () => {
    server = createServer((_, risposta) => {
      risposta.setHeader('Content-Security-Policy', CSP);
      risposta.end(pagina);
    });
    await new Promise(pronto => server.listen(0, pronto));
  });

  after(() => server.close());

  // Un blocco di dati non è codice: il browser non lo esegue e la CSP non lo blocca.
  for (const [nome, head] of [
    ['solo script con src', ''],
    ['dati strutturati', '<script type="application/ld+json">{"@type":"Restaurant"}</script>'],
    ['dati strutturati su più righe', '<script\n  id="seo"\n  type="application/ld+json"\n>\n{"@type":"Restaurant"}\n</script>'],
    ['tipo senza virgolette e in maiuscolo', '<SCRIPT TYPE=application/LD+JSON>{}</SCRIPT>'],
    ['stato in JSON di Angular', "<script id='ng-state' type='application/json'>{}</script>"],
  ]) {
    test(`ammessi: ${nome}`, async () => {
      assert.match(await esegui(head), /^OK {4}index\.html senza script inline/m);
    });
  }

  for (const [nome, head] of [
    ['senza tipo', '<script>alert(1)</script>'],
    ['modulo', '<script type="module">alert(1)</script>'],
    ['import map', '<script type="importmap">{"imports":{}}</script>'],
    ['tag su più righe', '<script\n  type="module"\n>alert(1)</script>'],
    ['tipo dei dati in un altro attributo', '<script data-type="application/ld+json">alert(1)</script>'],
    ['tipo che comincia allo stesso modo', '<script type="application/json-altro" >{}</script>'],
    ['accanto a dati strutturati', '<script type="application/ld+json">{}</script><script>alert(1)</script>'],
  ]) {
    test(`rifiutati: ${nome}`, async () => {
      assert.match(await esegui(head), /^FAIL {2}index\.html senza script inline/m);
    });
  }
});

describe('smoke-test.sh, accesso con provider esterni (B13)', () => {
  const HSTS = 'max-age=31536000 ; includeSubDomains';
  let risposte;
  let sito;

  /** Esegue lo script su un sito corretto, con le risposte cambiate da chi chiama. Si ferma al login, che qui risponde 404. */
  const esegui = async cambiate => {
    risposte = {
      'GET /': { corpo: '<!doctype html><html><head><script src="main.js"></script></head></html>' },
      'GET /swagger-ui/index.html': { corpo: '<!doctype html>' },
      'GET /management/health': { corpo: '{"status":"UP"}' },
      'GET /management/info': { corpo: '{"activeProfiles":["prod"]}' },
      'GET /management/prometheus': { stato: 401 },
      'GET /api/v1/external-login/providers': { corpo: '[]' },
      ...cambiate,
    };
    const processo = spawn('bash', [SCRIPT, `http://localhost:${sito.address().port}`, '--no-http-redirect']);
    let uscita = '';
    processo.stdout.on('data', dati => (uscita += dati));
    processo.stderr.on('data', dati => (uscita += dati));
    await new Promise(fatto => processo.on('close', fatto));
    return uscita;
  };

  before(async () => {
    sito = createServer((richiesta, risposta) => {
      const { stato = 200, corpo = '', cookie } = risposte[`${richiesta.method} ${richiesta.url}`] ?? { stato: 404 };
      risposta.statusCode = stato;
      risposta.setHeader('Content-Security-Policy', CSP);
      risposta.setHeader('Strict-Transport-Security', HSTS);
      if (cookie) {
        risposta.setHeader('Set-Cookie', cookie);
      }
      risposta.end(corpo);
    });
    await new Promise(pronto => sito.listen(0, pronto));
  });

  after(() => sito.close());

  for (const elenco of ['[]', '[{"id":"google"}]', '[{"id":"google"},{"id":"apple"}]']) {
    test(`ammesso: ${elenco}`, async () => {
      const uscita = await esegui({ 'GET /api/v1/external-login/providers': { corpo: elenco } });

      assert.match(uscita, /^OK {4}GET \/ senza cookie/m);
      assert.match(uscita, /^OK {4}elenco dei provider esterni leggibile/m);
      assert.match(uscita, /^OK {4}avvio con un provider sconosciuto: 404, senza cookie/m);
    });
  }

  for (const [nome, cambiate, messaggio] of [
    ['cookie sulla pagina principale', { 'GET /': { corpo: '<!doctype html>', cookie: 'a=b' } }, 'GET / senza cookie'],
    [
      'elenco riservato',
      { 'GET /api/v1/external-login/providers': { stato: 401 } },
      'elenco dei provider esterni risponde 200 (ricevuto 401)',
    ],
    [
      'elenco con altri dati',
      { 'GET /api/v1/external-login/providers': { corpo: '[{"id":"google","clientId":"x"}]' } },
      'elenco dei provider esterni con i soli identificatori',
    ],
    [
      'provider sconosciuto accettato',
      { 'POST /api/v1/external-login/smoke-test/start': { corpo: '{}' } },
      'avvio con un provider sconosciuto risponde 404 (ricevuto 200)',
    ],
    [
      'cookie con un provider sconosciuto',
      { 'POST /api/v1/external-login/smoke-test/start': { stato: 404, cookie: 'a=b' } },
      'avvio con un provider sconosciuto senza cookie',
    ],
  ]) {
    test(`rifiutato: ${nome}`, async () => {
      assert.ok((await esegui(cambiate)).includes(`FAIL  ${messaggio}`));
    });
  }
});
