// Test dello script che completa il codice generato (B12, T6): `node --test tools/regole-java/*.test.mjs`.
// Ogni test lavora su un progetto temporaneo con i file che JHipster genera per un'entità.
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { after, beforeEach, describe, test } from 'node:test';
import { fileURLToPath } from 'node:url';

const SCRIPT = join(dirname(fileURLToPath(import.meta.url)), 'completa-generato.mjs');
const PACCHETTO = 'src/main/java/it/example/shop';
const CACHE = `${PACCHETTO}/config/CacheConfiguration.java`;
const RESOURCE = `${PACCHETTO}/web/rest/InvoiceResource.java`;
const ENTITA = `${PACCHETTO}/domain/Invoice.java`;
const REPOSITORY = `${PACCHETTO}/repository/InvoiceRepository.java`;

const cache = voci => `package it.example.shop.config;

import it.example.shop.domain.User;
import javax.cache.Cache;
import javax.cache.CacheManager;

public class CacheConfiguration {

    void crea(CacheManager cm) {
${voci.map(v => `        createCache(cm, ${v});`).join('\n')}
        // jhipster-needle-ehcache-add-entry
    }
}
`;

const resource = ({ regolaElenco = `    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN')")\n` } = {}) => `package it.example.shop.web.rest;

import it.example.shop.web.rest.errors.BadRequestAlertException;
import java.net.URISyntaxException;
import org.springframework.data.domain.Pageable;

public class InvoiceResource {

    /**
     * {@code POST  /invoices} : Create a new invoice.
     *
     * @param invoice the invoice to create.
     * @return the new invoice.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public Invoice createInvoice(@Valid @RequestBody Invoice invoice) throws URISyntaxException {
        if (invoice.getId() != null) {
            throw new BadRequestAlertException("A new invoice cannot already have an ID", ENTITY_NAME, "idexists");
        }
        return invoice;
    }

    /**
     * {@code PUT  /invoices/:id} : Updates an existing invoice.
     *
     * @param id the id of the invoice to save.
     * @param invoice the invoice to update.
     * @return the updated invoice.
     */
    @PutMapping("/{id}")
    public Invoice updateInvoice(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody Invoice invoice
    ) {
        if (invoice.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        return invoice;
    }

    /**
     * {@code GET  /invoices} : get all the Invoices.
     *
     * @return the list of Invoices.
     */
    @GetMapping("")
${regolaElenco}    public List<Invoice> getAllInvoices(@org.springdoc.core.annotations.ParameterObject Pageable pageable) {
        return List.of();
    }

    /**
     * {@code GET  /invoices/count} : count all the invoices.
     *
     * @return the count.
     */
    @GetMapping("/count")
    public Long countInvoices() {
        return 0L;
    }
}
`;

const entita = `package it.example.shop.domain;

public class Invoice {

    public Set<Tag> getTags() {
        return this.tags;
    }

    public void setTags(Set<Tag> tags) {
        this.tags = tags;
    }

    public Invoice addTag(Tag tag) {
        this.tags.add(tag);
        return this;
    }

    public void setLines(Set<Line> lines) {
        if (this.lines != null) {
            this.lines.forEach(i -> i.setInvoice(null));
        }
        if (lines != null) {
            lines.forEach(i -> i.setInvoice(this));
        }
        this.lines = lines;
    }

    public Invoice removeLine(Line line) {
        this.lines.remove(line);
        line.setInvoice(null);
        return this;
    }

    public void setCode(String code) {
        this.code = code.trim();
    }

    @Override
    public boolean equals(Object o) {
        return this == o;
    }
}
`;

const repository = `package it.example.shop.repository;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {
    @Query("select invoice from Invoice invoice where invoice.owner.login = ?#{authentication.name}")
    List<Invoice> findByOwnerIsCurrentUser();

    @Query(
        value = "select invoice from Invoice invoice left join fetch invoice.owner",
        countQuery = "select count(invoice) from Invoice invoice"
    )
    Page<Invoice> findAllWithToOneRelationships(Pageable pageable);

    Optional<Invoice> findByNumber(String number);
}
`;

const radice = mkdtempSync(join(tmpdir(), 'regole-java-test-'));
let progetto;
let contatore = 0;

function scrivi(percorso, testo) {
  mkdirSync(dirname(join(progetto, percorso)), { recursive: true });
  writeFileSync(join(progetto, percorso), testo);
}

const leggi = percorso => readFileSync(join(progetto, percorso), 'utf8');

/** Esegue lo script e restituisce i file che dichiara di avere cambiato. */
function esegui() {
  const r = spawnSync(process.execPath, [SCRIPT, progetto], { encoding: 'utf8' });
  assert.equal(r.status, 0, r.stderr);
  return r.stdout.split('\n').filter(Boolean);
}

beforeEach(() => {
  progetto = join(radice, String(++contatore));
  scrivi('.yo-rc.json', JSON.stringify({ 'generator-jhipster': { packageName: 'it.example.shop' } }));
  scrivi('.jhipster/Invoice.json', '{}');
});

after(() => rmSync(radice, { recursive: true, force: true }));

describe('CacheConfiguration', () => {
  test('importa le entità e toglie le voci ripetute', () => {
    scrivi(
      CACHE,
      cache([
        'User.class.getName()',
        'it.example.shop.domain.User.class.getName()',
        'it.example.shop.domain.Invoice.class.getName()',
        'it.example.shop.domain.Invoice.class.getName() + ".tags"',
      ]),
    );
    assert.deepEqual(esegui(), [CACHE]);
    assert.equal(
      leggi(CACHE),
      cache(['User.class.getName()', 'Invoice.class.getName()', 'Invoice.class.getName() + ".tags"']).replace(
        'import it.example.shop.domain.User;',
        'import it.example.shop.domain.Invoice;\nimport it.example.shop.domain.User;',
      ),
    );
  });

  test("lascia qualificata un'entità omonima di una classe già importata", () => {
    const testo = cache(['it.example.shop.domain.Cache.class.getName()']);
    scrivi(CACHE, testo);
    assert.deepEqual(esegui(), []);
    assert.equal(leggi(CACHE), testo);
  });
});

describe('Controller', () => {
  test('importa @ParameterObject, completa i tag e protegge /count', () => {
    scrivi(RESOURCE, resource());
    assert.deepEqual(esegui(), [RESOURCE]);
    const testo = leggi(RESOURCE);
    assert.match(testo, /^import org\.springdoc\.core\.annotations\.ParameterObject;$/m);
    assert.match(testo, /getAllInvoices\(@ParameterObject Pageable pageable\)/);
    assert.match(testo, /\* @param pageable the page and sort to apply\.\n {5}\* @return the list of Invoices\./);
    assert.match(
      testo,
      /@throws URISyntaxException .*\n.*@throws BadRequestAlertException .* if the new entity already has an id\.\n {5}\*\//,
    );
    assert.match(testo, /@return the updated invoice\.\n.*@throws BadRequestAlertException .* if the id is missing, does not match/);
    assert.match(testo, /@GetMapping\("\/count"\)\n {4}@PreAuthorize\("hasAnyAuthority\('ROLE_ADMIN'\)"\)\n {4}public Long/);
    assert.equal(testo.match(/@throws BadRequestAlertException/g).length, 2);
  });

  test("senza @PreAuthorize sull'elenco non lo inventa su /count", () => {
    scrivi(RESOURCE, resource({ regolaElenco: '' }));
    esegui();
    assert.doesNotMatch(leggi(RESOURCE), /@PreAuthorize/);
  });
});

describe('Entità e repository', () => {
  test('documenta le relazioni dicendo quali lati aggiorna, e niente altro', () => {
    scrivi(ENTITA, entita);
    esegui();
    const testo = leggi(ENTITA);
    assert.match(testo, /Links the given Tag on this side of the relationship only\.[^/]*\*\/\n {4}public Invoice addTag/);
    assert.match(testo, /Unlinks the given Line on both sides of the relationship\.[^/]*\*\/\n {4}public Invoice removeLine/);
    assert.match(testo, /Replaces the \{@code lines\}[^/]*\*\/\n {4}public void setLines/);
    // Getter, setter (anche uno scritto a mano) e override restano senza.
    assert.equal(testo.match(/\/\*\*/g).length, 3);
  });

  test('mette il Javadoc sopra le annotazioni su più righe e lascia i metodi che non riconosce', () => {
    scrivi(REPOSITORY, repository);
    esegui();
    const testo = leggi(REPOSITORY);
    assert.match(testo, /\{@code owner\} is the authenticated user\.[^/]*\*\/\n {4}@Query\("select/);
    assert.match(testo, /@param pageable the page and sort to apply\.\n.*@return the Invoice entities found\.\n {5}\*\/\n {4}@Query\(\n/);
    assert.match(testo, /\n\n {4}Optional<Invoice> findByNumber/);
  });
});

test('una seconda esecuzione non cambia nulla', () => {
  scrivi(CACHE, cache(['it.example.shop.domain.Invoice.class.getName()']));
  scrivi(RESOURCE, resource());
  scrivi(ENTITA, entita);
  scrivi(REPOSITORY, repository);
  assert.equal(esegui().length, 4);
  assert.deepEqual(esegui(), []);
});

test('non tocca il codice scritto a mano', () => {
  const altri = [`${PACCHETTO}/web/rest/api/InvoiceApi.java`, `${PACCHETTO}/domain/Altro.java`];
  scrivi(altri[0], resource());
  scrivi(altri[1], entita);
  assert.deepEqual(esegui(), []);
  assert.equal(leggi(altri[0]), resource());
  assert.equal(leggi(altri[1]), entita);
});

test('fuori da un progetto JHipster esce con codice 2', () => {
  const r = spawnSync(process.execPath, [SCRIPT, join(radice, 'manca')], { encoding: 'utf8' });
  assert.equal(r.status, 2);
  assert.match(r.stderr, /\.yo-rc\.json non trovato/);
});
