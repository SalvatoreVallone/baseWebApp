#!/usr/bin/env node
// Completa il codice Java generato da JHipster secondo le regole del progetto (B12), da eseguire dopo ogni
// `jhipster jdl`. Solo moduli di Node.
//
//   node tools/regole-java/completa-generato.mjs [cartella del progetto]
//   npx prettier --write <file cambiati>
//
// - Import al posto dei nomi qualificati che JHipster scrive: @ParameterObject e le voci di CacheConfiguration,
//   dove toglie anche le voci che la rigenerazione ripete.
// - Javadoc dei soli metodi che JHipster genera sempre uguali, il @param pageable e il
//   @throws BadRequestAlertException mancanti. In inglese, come il resto del generato.
// - @PreAuthorize dell'elenco su GET /count (opzione `filter`), che nasce senza.
//
// Lavora sui file delle entità in .jhipster/, su EntityMapper e su CacheConfiguration: il codice scritto a mano
// non cambia. Un metodo che non riconosce resta com'è: lo segnala Checkstyle e lo completa il coder.
// Ripetibile: una seconda esecuzione non cambia nulla. Guida: docs/guida-entita-jdl.md §3.
import { existsSync, readFileSync, readdirSync, writeFileSync } from 'node:fs';
import { basename, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const JAVA = 'src/main/java';
/** Nome di classe qualificato, con package in minuscolo. */
const QUALIFICATO = String.raw`(?:[a-z_][a-z0-9_]*\.){2,}([A-Z]\w*)`;
/** Metodo di primo livello: modificatori, tipo, nome, parametri; il corpo o il punto e virgola seguono. */
const METODO =
  /^ {4}(?! )((?:(?:public|protected|private|default|static|final) )*)(?:<[^>\n]+> )?([\w<>, ?[\]]+?) (\w+)\(((?:[^()]|\([^()]*\))*)\)(?:\s+throws [\w, ]+)?\s*[{;]/gm;

/** Corpo generato di `updateIfPresent(setter, value)`. */
const CORPO_UPDATE = /^if \((\w+) != null\) \{ \w+\.accept\(\1\); \}$/;

const minuscola = s => s[0].toLowerCase() + s.slice(1);

/** File generati per un'entità, relativi al package dell'app. */
const fileEntita = e => [
  `domain/${e}.java`,
  `repository/${e}Repository.java`,
  `repository/${e}RepositoryWithBagRelationships.java`,
  `repository/${e}RepositoryWithBagRelationshipsImpl.java`,
  `service/${e}Service.java`,
  `service/${e}QueryService.java`,
  `service/impl/${e}ServiceImpl.java`,
  `service/mapper/${e}Mapper.java`,
  `web/rest/${e}Resource.java`,
];

/** Sostituisce col nome semplice i nomi qualificati trovati da `cerca` (gruppo 1 il nome intero, 2 quello semplice). */
export function importa(testo, cerca) {
  const pacchetto = /^package ([\w.]+);/m.exec(testo)?.[1];
  const noti = new Map([...testo.matchAll(/^import ([\w.]+\.(\w+));/gm)].map(m => [m[2], m[1]]));
  for (const m of testo.matchAll(/^\s*(?!\*).*\b(?:class|interface|record|enum) (\w+)/gm)) noti.set(m[1], `${pacchetto}.${m[1]}`);
  const nuovi = [];
  const risultato = testo.replace(cerca, (tutto, qualificato, nome) => {
    if (!noti.has(nome)) {
      noti.set(nome, qualificato);
      nuovi.push(qualificato);
    }
    // Un'omonima già importata o dichiarata: il nome resta qualificato, e Checkstyle lo accetta.
    return noti.get(nome) === qualificato ? tutto.replace(qualificato, nome) : tutto;
  });
  if (nuovi.length === 0) return risultato;
  const riga = /^import (?!static )([\w.*]+);\n/gm;
  const tutti = [...[...risultato.matchAll(riga)].map(m => m[1]), ...nuovi].sort();
  const blocco = `${tutti.map(i => `import ${i};`).join('\n')}\n`;
  const primo = risultato.search(/^import (?!static )/m);
  if (primo === -1) return risultato.replace(/^package .*;\n/m, riga2 => `${riga2}\n${blocco}`);
  return risultato.slice(0, primo) + blocco + risultato.slice(primo).replace(riga, '');
}

/** Le voci della cache per le entità: import, e una sola volta ciascuna. */
export function completaCache(testo) {
  const viste = new Set();
  return importa(testo, new RegExp(String.raw`(?<=createCache\(\s*cm,\s*)(${QUALIFICATO})(?=\.class\b)`, 'g')).replace(
    /^ *createCache\(\s*cm,[^;]*\);\n/gm,
    voce => {
      const chiave = voce.replace(/\s/g, '');
      if (viste.has(chiave)) return '';
      viste.add(chiave);
      return voce;
    },
  );
}

/** Parametri di una firma, senza annotazioni né `final`. */
function parametri(firma) {
  const pezzi = [];
  let livello = 0;
  let pezzo = '';
  for (const c of firma) {
    if ('<('.includes(c)) livello++;
    if ('>)'.includes(c)) livello--;
    if (c === ',' && livello === 0) {
      pezzi.push(pezzo);
      pezzo = '';
    } else pezzo += c;
  }
  if (pezzo.trim()) pezzi.push(pezzo);
  return pezzi.map(p => {
    const parole = p
      .replace(/@\w+(\([^)]*\))?/g, ' ')
      .trim()
      .split(/\s+/)
      .filter(parola => parola !== 'final');
    return { nome: parole.pop(), tipo: parole.join(' ') };
  });
}

/** Testo del Javadoc di un metodo del mapper: quelli scritti da MapStruct, e la versione per insiemi di un toDto generato. */
function docMapper({ nome, param, tipo, corpo }) {
  const [p, q] = param;
  const parziale = nome === 'partialUpdate';
  if (param.length !== (parziale ? 2 : 1)) return undefined;
  const insieme = new RegExp(String.raw`^return ${p.nome}\.stream\(\)\.map\(this::toDto\w+\)\.collect\(Collectors\.toSet\(\)\);$`);
  if (corpo !== undefined && !(/^toDto\w+Set$/.test(nome) && insieme.test(corpo))) return undefined;
  const elenco = /^(List|Set)</.test(p?.tipo ?? '');
  if (nome === 'toEntity') {
    return elenco
      ? ['Converts a list of DTOs to entities.', `@param ${p.nome} the DTOs to convert.`, '@return the entities, in the same order.']
      : [
          'Converts a DTO to a new entity.',
          `@param ${p.nome} the DTO to convert.`,
          '@return the entity, not attached to the persistence context.',
        ];
  }
  if (nome === 'toDto') {
    return elenco
      ? ['Converts a list of entities to DTOs.', `@param ${p.nome} the entities to convert.`, '@return the DTOs, in the same order.']
      : ['Converts an entity to its DTO.', `@param ${p.nome} the entity to convert.`, '@return the DTO.'];
  }
  if (parziale) {
    return [
      'Copies to the entity the DTO fields that are not null.',
      `@param ${p.nome} the entity to update.`,
      `@param ${q.nome} the DTO with the new values.`,
    ];
  }
  if (/^toDto\w+$/.test(nome)) {
    return tipo.startsWith('Set<')
      ? [
          'Converts the related entities to DTOs with only the fields needed here.',
          `@param ${p.nome} the related entities.`,
          '@return the reduced DTOs.',
        ]
      : [
          'Converts a related entity to a DTO with only the fields needed here.',
          `@param ${p.nome} the related entity.`,
          '@return the reduced DTO.',
        ];
  }
  return undefined;
}

/** Testo del Javadoc di un metodo del repository. */
function docRepository({ nome, param, tipo, classe, corpo }) {
  const [p] = param;
  const entita = classe.replace(/Repository.*$/, '');
  const tanti = /^(List|Page)</.test(tipo);
  const pagina = p?.tipo === 'Pageable' ? [`@param ${p.nome} the page and sort to apply.`] : [];
  const uno = [`@param id the id to look for.`, `@return the ${entita}, empty if it does not exist.`];
  const caricato = tanti ? `@param ${p?.nome} the ${entita} entities already loaded.` : `@param ${p?.nome} the ${entita} already loaded.`;
  const reso = quali => (tanti ? `@return the same entities with ${quali} loaded.` : `@return the same ${entita} with ${quali} loaded.`);
  const correnti = /^findBy(\w+)IsCurrentUser$/.exec(nome);
  if (correnti && param.length === 0 && corpo === undefined) {
    return [
      `Finds every ${entita} whose {@code ${minuscola(correnti[1])}} is the authenticated user.`,
      `@return the ${entita} entities of the current user.`,
    ];
  }
  // Solo le firme generate: `Long id`, un caricamento già fatto, niente o una pagina.
  if (param.length > 1 || (nome.startsWith('findOne') && p?.nome !== 'id') || (nome.startsWith('fetch') && !p)) return undefined;
  if (nome.startsWith('findAll') && p && pagina.length === 0) return undefined;
  switch (nome) {
    case 'findOneWithEagerRelationships':
      return [`Finds one ${entita} with all its relationships loaded.`, ...uno];
    case 'findOneWithToOneRelationships':
      return [`Finds one ${entita} with its to-one relationships loaded.`, ...uno];
    case 'findAllWithEagerRelationships':
      return [`Finds every ${entita} with all its relationships loaded.`, ...pagina, `@return the ${entita} entities found.`];
    case 'findAllWithToOneRelationships':
      return [`Finds every ${entita} with its to-one relationships loaded.`, ...pagina, `@return the ${entita} entities found.`];
    case 'fetchBagRelationships':
      return ['Loads the many-to-many relationships, one query each, to avoid a cartesian product.', caricato, reso('the relationships')];
  }
  if (
    classe.endsWith('WithBagRelationshipsImpl') &&
    /^fetch\w+$/.test(nome) &&
    param.length === 1 &&
    corpo?.includes(' left join fetch ')
  ) {
    return [`Loads the {@code ${minuscola(nome.slice(5))}} relationship.`, caricato, reso('the relationship')];
  }
  return undefined;
}

/**
 * Testo del Javadoc di un metodo dell'entità: solo quelli delle relazioni, gli altri sono getter e setter. Il corpo
 * dev'essere esattamente quello generato: se è stato cambiato a mano, il testo non sarebbe più vero.
 */
function docEntita({ nome, param, tipo, classe, corpo = '' }) {
  if (param.length !== 1) return undefined;
  const [p] = param;
  const [, verbo, altra] = /^(add|remove)(\w+)$/.exec(nome) ?? [];
  if (verbo && tipo === classe) {
    const altroLato = String.raw`${p.nome}\.(?:get\w+\(\)\.${verbo}\(this\)|set\w+\(${verbo === 'add' ? 'this' : 'null'}\)); `;
    const generato = new RegExp(String.raw`^this\.\w+\.${verbo}\(${p.nome}\); (${altroLato})?return this;$`).exec(corpo);
    if (!generato) return undefined;
    return [
      `${verbo === 'add' ? 'Links' : 'Unlinks'} the given ${altra} ${generato[1] ? 'on both sides of the relationship' : 'on this side of the relationship only'}.`,
      `@param ${p.nome} the ${altra} to ${verbo === 'add' ? 'link' : 'unlink'}.`,
      '@return this entity, to chain calls.',
    ];
  }
  if (!nome.startsWith('set')) return undefined;
  const campo = minuscola(nome.slice(3));
  const lato = (oggetto, valore) =>
    String.raw`${oggetto}\.(?:forEach\(i -> i\.(?:set\w+\(${valore}\)|(?:add|remove)\w+\(this\))\)|set\w+\(${valore}\));`;
  const generato = new RegExp(
    String.raw`^if \(this\.${campo} != null\) \{ ${lato(String.raw`this\.${campo}`, 'null')} \} ` +
      String.raw`if \(${p.nome} != null\) \{ ${lato(p.nome, 'this')} \} this\.${campo} = ${p.nome};$`,
  );
  if (!generato.test(corpo)) return undefined;
  return [
    `Replaces the {@code ${campo}}, updating the other side of the relationship.`,
    `@param ${p.nome} the new ${p.tipo.startsWith('Set<') ? 'values' : 'value'}, null for none.`,
  ];
}

/** Testo del Javadoc, prima riga e tag, dei metodi che JHipster genera sempre uguali; undefined per gli altri. */
function testoJavadoc(metodo) {
  if (metodo.nome === 'updateIfPresent' && metodo.param.length === 2 && CORPO_UPDATE.test(metodo.corpo)) {
    const [setter, valore] = metodo.param;
    return [
      'Sets a value unless it is null: a null field in a PATCH means "not changed".',
      `@param ${setter.nome} the setter of the existing entity.`,
      `@param ${valore.nome} the new value, null to keep the current one.`,
      '@param <T> the type of the value.',
    ];
  }
  if (metodo.classe.endsWith('Mapper')) return docMapper(metodo);
  if (/Repository(WithBagRelationships(Impl)?)?$/.test(metodo.classe)) return docRepository(metodo);
  if (metodo.cartella === 'domain') return docEntita(metodo);
  return undefined;
}

function javadoc([testo, ...tag]) {
  const righe = [testo, ...(tag.length ? ['', ...tag] : [])];
  return `    /**\n${righe.map(r => `     * ${r}`.trimEnd()).join('\n')}\n     */\n`;
}

/** Inizio delle annotazioni di un metodo, che comincia a `inizio`: si risale fino a una riga che non è loro. */
function inizioAnnotazioni(testo, inizio) {
  let da = inizio;
  while (da > 0) {
    const precedente = testo.lastIndexOf('\n', da - 2) + 1;
    const riga = testo.slice(precedente, da - 1);
    if (/^ {4}\/\//.test(riga)) {
      da = precedente;
      continue;
    }
    if (!/^ {4}/.test(riga) || /(\*\/|;)$/.test(riga) || riga === '    }') break;
    da = precedente;
  }
  return da;
}

/** Aggiunge al Javadoc esistente i tag che JHipster dimentica. */
function completaTag(doc, metodo) {
  let nuovo = doc;
  if (metodo.param.some(p => p.tipo === 'Pageable' && p.nome === 'pageable') && !nuovo.includes('@param pageable')) {
    nuovo = nuovo.replace(/^( {5}\* @(?:return|throws)| {5}\*\/)/m, '     * @param pageable the page and sort to apply.\n$1');
  }
  // Solo i tre metodi generati: in uno scritto a mano la condizione è un'altra.
  const entita = metodo.classe.replace(/Resource$/, '');
  const generato = [`create${entita}`, `update${entita}`, `partialUpdate${entita}`].includes(metodo.nome);
  if (generato && metodo.corpo?.includes('throw new BadRequestAlertException(') && !nuovo.includes('@throws BadRequestAlertException')) {
    const quando = metodo.nome.startsWith('create')
      ? 'if the new entity already has an id'
      : 'if the id is missing, does not match the path or does not exist';
    nuovo = nuovo.replace(/ {5}\*\/\n$/, `     * @throws BadRequestAlertException {@code 400 (Bad Request)} ${quando}.\n     */\n`);
  }
  return nuovo;
}

/** Metodi di una classe: posizione della firma, inizio delle annotazioni e testo di queste senza i commenti. */
function metodi(testo) {
  return [...testo.matchAll(METODO)]
    .filter(m => testo.lastIndexOf('/*', m.index) <= testo.lastIndexOf('*/', m.index))
    .map(m => {
      const inizio = inizioAnnotazioni(testo, m.index);
      const annotazioni = testo.slice(inizio, m.index).replace(/^ *\/\/.*\n/gm, '');
      return { m, inizio, annotazioni };
    });
}

/** Corpo di un metodo con gli spazi ridotti a uno; undefined se non lo ha. */
function corpoDi(testo, m) {
  if (!m[0].endsWith('{')) return undefined;
  const dopo = m.index + m[0].length;
  const fine = testo.indexOf('\n    }\n', dopo);
  return fine === -1 ? '' : testo.slice(dopo, fine).replace(/\s+/g, ' ').replace(/ \./g, '.').trim();
}

/** Javadoc dei metodi di una classe generata; `cartella` è quella del file nel package dell'app. */
export function completaJavadoc(testo, classe, cartella) {
  let risultato = testo;
  // Dall'ultimo al primo: gli inserimenti non spostano i metodi ancora da vedere.
  for (const { m, inizio, annotazioni } of metodi(testo).reverse()) {
    if (annotazioni.includes('@Override')) continue;
    const metodo = { classe, cartella, tipo: m[2], nome: m[3], param: parametri(m[4]), corpo: corpoDi(testo, m) };
    const prima = risultato.slice(0, inizio);
    if (prima.endsWith('*/\n')) {
      // Il Javadoc è solo il blocco subito sopra: con un commento /* */ in mezzo non si tocca nulla.
      const inizioDoc = prima.lastIndexOf('/*');
      if (!prima.startsWith('/**', inizioDoc)) continue;
      risultato = prima.slice(0, inizioDoc) + completaTag(prima.slice(inizioDoc), metodo) + risultato.slice(inizio);
    } else {
      const righe = testoJavadoc(metodo);
      if (righe) risultato = prima + javadoc(righe) + risultato.slice(inizio);
    }
  }
  return risultato;
}

const mappatura = percorso => new RegExp(String.raw`@GetMapping\((?:(?:value|path) = )?"${percorso}"\)\n`);

/** GET /count nasce senza @PreAuthorize: prende quello dell'elenco. Se nemmeno l'elenco lo ha, non cambia nulla. */
export function proteggiCount(testo) {
  const tutti = metodi(testo);
  const elenco = tutti.find(({ annotazioni }) => mappatura('').test(annotazioni));
  const count = tutti.find(({ annotazioni }) => mappatura('/count').test(annotazioni));
  // Anche su più righe: le parentesi dentro le stringhe non contano.
  const regola = /^ {4}@PreAuthorize\((?:"(?:\\.|[^"\\])*"|[^"()])*\)\n/m.exec(elenco?.annotazioni ?? '')?.[0];
  if (!regola || !count || /@PreAuthorize\b/.test(count.annotazioni)) return testo;
  return testo.slice(0, count.m.index) + regola + testo.slice(count.m.index);
}

function completa(testo, relativo) {
  if (relativo === 'config/CacheConfiguration.java') return completaCache(testo);
  const cartella = relativo.slice(0, relativo.lastIndexOf('/'));
  let nuovo = importa(testo, /(?<=@)(org\.springdoc\.core\.annotations\.(ParameterObject))\b/g);
  if (cartella === 'web/rest') nuovo = proteggiCount(nuovo);
  return completaJavadoc(nuovo, basename(relativo, '.java'), cartella);
}

/** Completa i file del progetto e restituisce i percorsi di quelli cambiati, relativi alla radice. */
export function completaProgetto(radice) {
  const configurazione = join(radice, '.yo-rc.json');
  if (!existsSync(configurazione)) throw new Error(`${configurazione} non trovato: non è la radice di un progetto JHipster`);
  const { packageName } = JSON.parse(readFileSync(configurazione, 'utf8'))['generator-jhipster'];
  const pacchetto = `${JAVA}/${packageName.replaceAll('.', '/')}`;
  const cartellaEntita = join(radice, '.jhipster');
  const entita = existsSync(cartellaEntita)
    ? readdirSync(cartellaEntita)
        .filter(f => f.endsWith('.json'))
        .map(f => basename(f, '.json'))
        .sort()
    : [];
  return ['config/CacheConfiguration.java', 'service/mapper/EntityMapper.java', ...entita.flatMap(fileEntita)]
    .filter(relativo => existsSync(join(radice, pacchetto, relativo)))
    .filter(relativo => {
      const file = join(radice, pacchetto, relativo);
      const testo = readFileSync(file, 'utf8');
      const crlf = testo.includes('\r\n');
      const normale = crlf ? testo.replaceAll('\r\n', '\n') : testo;
      const nuovo = completa(normale, relativo);
      if (nuovo !== normale) writeFileSync(file, crlf ? nuovo.replaceAll('\n', '\r\n') : nuovo);
      return nuovo !== normale;
    })
    .map(relativo => `${pacchetto}/${relativo}`);
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    const cambiati = completaProgetto(resolve(process.argv[2] ?? '.'));
    for (const file of cambiati) console.log(file);
    console.error(cambiati.length ? `${cambiati.length} file completati: ora esegui Prettier su questi file` : 'Nessun file da completare');
  } catch (e) {
    console.error(`ERRORE: ${e.message}`);
    process.exitCode = 2;
  }
}
