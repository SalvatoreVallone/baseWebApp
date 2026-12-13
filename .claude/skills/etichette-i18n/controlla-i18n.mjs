#!/usr/bin/env node
// Controllo deterministico delle etichette i18n, senza dipendenze.
//
//   node controlla-i18n.mjs [radice-progetto] [--inutilizzate] [--rigoroso]
//
// Riporta, in forma compatta:
//   1. chiavi usate nel frontend ma assenti in qualche lingua (src/main/webapp/i18n/<lingua>/*.json)
//   2. chiavi presenti in una lingua e non nelle altre (parità delle traduzioni)
//   3. chiavi del backend (template Thymeleaf e Java) assenti nei messages_<lingua>.properties
//   4. chiavi dinamiche ('prefisso.' + variabile): non verificabili staticamente, vanno controllate a mano
//   5. con --inutilizzate: chiavi mai usate staticamente (rumoroso: JHipster ne usa molte in modo dinamico)
//
// Le lingue si leggono da .yo-rc.json. Exit code 1 se manca almeno una chiave.
//
// Eccezioni motivate all'avviso sui valori identici: <radice>/src/main/webapp/i18n/eccezioni-i18n.json,
// cioè nel progetto analizzato, nella forma { "<lingua>": { "<chiave>": "<motivo>" } }. Le voci senza
// motivo sono rifiutate, quelle con chiave sparita o valore non più identico sono segnalate.
// Senza opzioni nessuna delle due, né l'avviso sui valori identici, cambia l'exit code; con --rigoroso
// (usato in CI) sì: exit code 1 anche se l'avviso, le eccezioni rifiutate o quelle non più valide non
// sono vuoti. Le chiavi dinamiche non incidono mai sull'exit code.
import { existsSync, readFileSync, readdirSync, statSync } from 'node:fs';
import { join, relative } from 'node:path';

const args = process.argv.slice(2);
const root = args.find(a => !a.startsWith('--')) ?? process.cwd();
const showUnused = args.includes('--inutilizzate');
const strict = args.includes('--rigoroso');
const rel = p => relative(root, p);

const jhipster = JSON.parse(readFileSync(join(root, '.yo-rc.json'), 'utf8'))['generator-jhipster'];
const langs = jhipster.languages;

function walk(dir, accept, out = []) {
  if (!existsSync(dir)) return out;
  for (const name of readdirSync(dir)) {
    const p = join(dir, name);
    if (statSync(p).isDirectory()) walk(p, accept, out);
    else if (accept(name)) out.push(p);
  }
  return out;
}

function flatten(obj, prefix, out) {
  for (const [k, v] of Object.entries(obj)) {
    const key = prefix ? `${prefix}.${k}` : k;
    if (v !== null && typeof v === 'object') flatten(v, key, out);
    else out.add(key);
  }
  return out;
}

const KEY = /^[A-Za-z0-9_-]+(\.[A-Za-z0-9_-]+)+$/;
const lineOf = (text, index) => text.slice(0, index).split('\n').length;

// ---------------------------------------------------------------- frontend
const webapp = join(root, 'src/main/webapp');
const frontKeys = Object.fromEntries(
  langs.map(lang => {
    const keys = new Set();
    for (const f of walk(join(webapp, 'i18n', lang), n => n.endsWith('.json'))) {
      flatten(JSON.parse(readFileSync(f, 'utf8')), '', keys);
    }
    return [lang, keys];
  }),
);

const used = new Map(); // chiave -> primo uso "file:riga"
const dynamic = []; // { prefix, where }
const addUse = (key, where) => KEY.test(key) && !used.has(key) && used.set(key, where);

const sources = walk(join(webapp, 'app'), n => /\.(ts|html)$/.test(n) && !n.endsWith('.spec.ts'));
for (const file of sources) {
  const text = readFileSync(file, 'utf8');
  const at = i => `${rel(file)}:${lineOf(text, i)}`;
  const patterns = [
    /jhiTranslate="([^"]+)"/g, // statica, o con interpolazione {{ }}
    /\[jhiTranslate\]="'([^']+)'\s*"/g, // binding con letterale
    /['"]([A-Za-z0-9_.-]+)['"]\s*\|\s*translate\b/g, // pipe
    /translate(?:Service)?\.(?:instant|get|stream)\(\s*['"]([^'"]+)['"]/g, // servizio
    /translationKey:\s*['"]([^'"]+)['"]/g, // alert
  ];
  if (file.endsWith('.route.ts')) patterns.push(/\btitle:\s*['"]([^'"]+)['"]/g); // titoli di pagina
  for (const re of patterns) {
    for (const m of text.matchAll(re)) {
      if (m[1].includes('{{')) dynamic.push({ prefix: m[1], where: at(m.index) });
      else addUse(m[1], at(m.index));
    }
  }
  for (const m of text.matchAll(/\[jhiTranslate\]="'([^']+)'\s*\+/g)) {
    dynamic.push({ prefix: m[1], where: at(m.index) });
  }
}

// ---------------------------------------------------------------- backend
const resources = join(root, 'src/main/resources');
const parseProps = f =>
  new Set(
    existsSync(f)
      ? readFileSync(f, 'utf8')
          .split('\n')
          .map(l => l.trim())
          .filter(l => l && !l.startsWith('#') && !l.startsWith('!') && l.includes('='))
          .map(l => l.slice(0, l.indexOf('=')).trim())
      : [],
  );
const backKeys = Object.fromEntries(langs.map(lang => [lang, parseProps(join(resources, `i18n/messages_${lang}.properties`))]));
const backPrefixes = new Set([...Object.values(backKeys)].flatMap(s => [...s]).map(k => k.split('.')[0]));

const backUsed = new Map();
for (const file of walk(join(resources, 'templates'), n => n.endsWith('.html'))) {
  const text = readFileSync(file, 'utf8');
  for (const m of text.matchAll(/#\{([A-Za-z0-9_.-]+)/g)) {
    if (!backUsed.has(m[1])) backUsed.set(m[1], `${rel(file)}:${lineOf(text, m.index)}`);
  }
}
for (const file of walk(join(root, 'src/main/java'), n => n.endsWith('.java'))) {
  const text = readFileSync(file, 'utf8');
  // Le chiavi in web/rest/errors (ErrorConstants, eccezioni) viaggiano nel problem+json e le traduce
  // il client Angular: sono chiavi del frontend anche se scritte in Java.
  const errorKeysFile = /[\\/]web[\\/]rest[\\/]errors[\\/]/.test(file);
  for (const m of text.matchAll(/"([A-Za-z0-9_-]+(?:\.[A-Za-z0-9_-]+)+)"/g)) {
    const key = m[1];
    const where = `${rel(file)}:${lineOf(text, m.index)}`;
    if (langs.some(l => frontKeys[l].has(key)) || (errorKeysFile && key.startsWith('error.'))) {
      addUse(key, where);
    } else if (backPrefixes.has(key.split('.')[0]) && !backUsed.has(key)) {
      // Solo i letterali che iniziano con un prefisso dei .properties (es. "email."): evita di scambiare
      // per chiavi nomi di package, proprietà o percorsi.
      backUsed.set(key, where);
    }
  }
}

// ---------------------------------------------------------------- report
let missing = 0;
const out = [];
const section = (title, lines) => lines.length && out.push(`\n## ${title} (${lines.length})`, ...lines.map(l => `  ${l}`));

for (const lang of langs) {
  const absent = [...used].filter(([k]) => !frontKeys[lang].has(k)).map(([k, w]) => `${k}   ← ${w}`);
  missing += absent.length;
  section(`Frontend: usate ma assenti in '${lang}'`, absent);
}
for (const lang of langs) {
  const others = langs.filter(l => l !== lang);
  const onlyHere = [...frontKeys[lang]].filter(k => others.some(o => !frontKeys[o].has(k)));
  missing += onlyHere.length;
  section(`Frontend: presenti in '${lang}' ma non in ${others.map(o => `'${o}'`).join(', ')}`, onlyHere);
}
for (const lang of langs) {
  const absent = [...backUsed].filter(([k]) => !backKeys[lang].has(k)).map(([k, w]) => `${k}   ← ${w}`);
  missing += absent.length;
  section(`Backend: usate ma assenti in messages_${lang}.properties`, absent);
}
for (const lang of langs) {
  const others = langs.filter(l => l !== lang);
  const onlyHere = [...backKeys[lang]].filter(k => others.some(o => !backKeys[o].has(k)));
  missing += onlyHere.length;
  section(`Backend: presenti in messages_${lang} ma non nelle altre lingue`, onlyHere);
}
section(
  'Chiavi dinamiche da verificare a mano',
  dynamic.map(({ prefix, where }) => {
    const p = prefix.replace(/\{\{.*$/, '');
    const covered = langs.map(l => `${l}:${[...frontKeys[l]].filter(k => k.startsWith(p)).length}`).join(' ');
    return `${prefix}…   ← ${where}   [chiavi col prefisso → ${covered}]`;
  }),
);
// Valori probabilmente non tradotti: stesso testo in tutte le lingue, di qualunque lunghezza. Quelli
// legittimi ("ID", "Email", "p95") si dichiarano fra le eccezioni motivate. Incide sull'exit code solo
// con --rigoroso.
const values = Object.fromEntries(
  langs.map(lang => {
    const map = new Map();
    const walkValues = (obj, prefix) => {
      for (const [k, v] of Object.entries(obj)) {
        const key = prefix ? `${prefix}.${k}` : k;
        if (v !== null && typeof v === 'object') walkValues(v, key);
        else map.set(key, String(v));
      }
    };
    for (const f of walk(join(webapp, 'i18n', lang), n => n.endsWith('.json'))) walkValues(JSON.parse(readFileSync(f, 'utf8')), '');
    return [lang, map];
  }),
);
const native = jhipster.nativeLanguage ?? langs[0];

// Eccezioni motivate: voci lasciate identiche di proposito (termini tecnici), con il motivo scritto.
const exceptionsFile = join(webapp, 'i18n', 'eccezioni-i18n.json');
const exceptions = new Map(); // "lingua chiave" -> motivo
const rejected = [];
const obsolete = [];
if (existsSync(exceptionsFile)) {
  let declared = {};
  try {
    declared = JSON.parse(readFileSync(exceptionsFile, 'utf8'));
  } catch (e) {
    rejected.push(`${rel(exceptionsFile)}: JSON non valido (${e.message})`);
  }
  for (const [lang, entries] of Object.entries(declared ?? {})) {
    if (!langs.includes(lang) || lang === native || entries === null || typeof entries !== 'object') {
      rejected.push(`[${lang}] lingua non tradotta o voci non in forma { "<chiave>": "<motivo>" }`);
      continue;
    }
    for (const [key, reason] of Object.entries(entries)) {
      if (typeof reason !== 'string' || !reason.trim()) rejected.push(`[${lang}] ${key}: manca il motivo`);
      else if (!values[lang].has(key)) obsolete.push(`[${lang}] ${key}: chiave inesistente`);
      else if (values[lang].get(key) !== values[native].get(key)) obsolete.push(`[${lang}] ${key}: valore non più identico a '${native}'`);
      else exceptions.set(`${lang} ${key}`, reason);
    }
  }
}
const applied = [];

const untranslated = langs
  .filter(l => l !== native)
  .flatMap(l =>
    [...values[l]]
      .filter(([k]) => !k.includes('jhipster-needle')) // segnaposto del generatore: "do not translate!"
      .filter(([k, v]) => values[native].get(k) === v)
      .filter(([k]) => !(exceptions.has(`${l} ${k}`) && applied.push(`[${l}] ${k}`)))
      .map(([k, v]) => `[${l}] ${k} = "${v.length > 70 ? `${v.slice(0, 67)}...` : v}"`),
  );
section(`Avviso: valori identici a '${native}' (probabilmente non tradotti)`, untranslated);
section(`Errore: eccezioni rifiutate in ${rel(exceptionsFile)} (non applicate)`, rejected);
section(`Avviso: eccezioni non più valide in ${rel(exceptionsFile)} (da rimuovere)`, obsolete);

if (showUnused) {
  const prefixes = dynamic.map(d => d.prefix.replace(/\{\{.*$/, ''));
  const unused = [...frontKeys[langs[0]]].filter(k => !used.has(k) && !prefixes.some(p => k.startsWith(p)));
  section(`Frontend: mai usate staticamente in '${langs[0]}' (verifica prima di cancellare)`, unused);
}

console.log(
  `i18n — lingue: ${langs.join(', ')} | frontend: ${used.size} chiavi usate, ${frontKeys[langs[0]].size} definite | ` +
    `backend: ${backUsed.size} usate, ${backKeys[langs[0]].size} definite | dinamiche: ${dynamic.length}`,
);
if (applied.length) console.log(`Eccezioni motivate applicate all'avviso sui valori identici: ${applied.length} (${applied.join(', ')})`);
console.log(out.length ? out.join('\n') : '\nNessuna chiave mancante.');

const failed = [];
if (missing > 0) failed.push(`${missing} chiavi mancanti o in disparità`);
if (strict) {
  if (untranslated.length) failed.push(`${untranslated.length} valori identici a '${native}' senza eccezione motivata`);
  if (rejected.length) failed.push(`${rejected.length} eccezioni rifiutate`);
  if (obsolete.length) failed.push(`${obsolete.length} eccezioni non più valide`);
}
if (failed.length) console.log(`\nControllo fallito${strict ? ' (--rigoroso)' : ''}: ${failed.join('; ')}.`);
process.exit(failed.length ? 1 : 0);
