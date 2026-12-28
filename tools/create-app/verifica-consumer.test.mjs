// Pulizia della configurazione di prova di verifica-consumer.sh (B9b), con un consumer finto e un mvnw che risponde come serve.
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { existsSync, mkdirSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { test } from 'node:test';

const SCRIPT = path.join(import.meta.dirname, 'verifica-consumer.sh');
const CONFIG = 'src/main/java/it/example/shop/config/ProvaPermessiConfiguration.java';
const TEST = ['RoleResourceIT', 'InitialRolesIT', 'UserAccessIT', 'ManagedUserResourceIT', 'ApiAuthorizationMatrixIT'];

for (const esito of [0, 1]) {
  test(`la fase permessi toglie la configurazione di prova se mvnw esce con ${esito}`, () => {
    const consumer = mkdtempSync(path.join(tmpdir(), 'verifica-consumer-'));
    try {
      mkdirSync(path.join(consumer, path.dirname(CONFIG)), { recursive: true });
      mkdirSync(path.join(consumer, 'target/failsafe-reports'), { recursive: true });
      writeFileSync(path.join(consumer, '.basewebapp.json'), JSON.stringify({ baseName: 'shop', packageName: 'it.example.shop' }));
      for (const nome of TEST) {
        const report = `<testsuite name="${nome}" tests="1" errors="0" failures="0">\n`;
        writeFileSync(path.join(consumer, `target/failsafe-reports/TEST-it.example.shop.${nome}.xml`), report);
      }
      // `test -f`: durante i test la configurazione c'è, altrimenti la sua assenza alla fine non prova nulla.
      writeFileSync(path.join(consumer, 'mvnw'), `#!/bin/sh\ntest -f ${CONFIG} && touch usata\nexit ${esito}\n`, { mode: 0o755 });

      const r = spawnSync('bash', [SCRIPT, consumer], { encoding: 'utf8', env: { ...process.env, FASI: 'permessi' } });

      assert.equal(r.status, esito, r.stderr);
      assert.ok(existsSync(path.join(consumer, 'usata')));
      assert.ok(!existsSync(path.join(consumer, CONFIG)));
    } finally {
      rmSync(consumer, { recursive: true, force: true });
    }
  });
}
