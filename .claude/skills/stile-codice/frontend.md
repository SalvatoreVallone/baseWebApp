# Stile frontend (Angular 22, JHipster 9)

## Componenti

- **Standalone**, con `imports: [...]` nel decoratore; selettore con prefisso **`jhi`**
  (`jhi-login`); `templateUrl` relativo (`./login.html`).
- File **senza suffisso `.component`**: `login.ts`, `login.html`, `login.spec.ts`; route in
  `*.route.ts` con `export default`; servizi in `*.service.ts`, modelli in `*.model.ts`.
- Dipendenze con **`inject()`** (222 usi nel repo, contro 22 costruttori rimasti dal generato).
- Stato locale con **signal** (`signal`, `computed`; input con `input()`).
- Control flow **`@if` / `@for`**: mai `*ngIf` / `*ngFor` (zero nel repo).
- Attributi `data-cy` sugli elementi che i test e2e devono trovare.

## Testi e i18n

- Ogni testo visibile passa da una chiave: `jhiTranslate="feature.chiave"`, con il testo inglese come
  contenuto di fallback nel tag (`<span jhiTranslate="login.title">Sign in</span>`); altrove
  `'chiave' | translate` o `translateService.instant('chiave')`.
- Il `title` delle route è una chiave i18n (`title: 'login.title'`).
- Chiavi dinamiche (`'health.status.' + x`) solo se inevitabili: non sono verificabili staticamente.
- Le traduzioni **non le scrive il coder**: le chiavi nuove si elencano nella spec e le aggiunge
  l'agente `etichette` (vedi la skill `etichette-i18n`).

## TypeScript ed ESLint (regole che falliscono davvero)

- `explicit-function-return-type`: ogni metodo dichiara il tipo di ritorno.
- `no-unsafe-enum-comparison`: non confrontare un `number` con un enum; usa una costante tipizzata
  (esempio in `login.ts`: `const TOO_MANY_REQUESTS: number = HttpStatusCode.TooManyRequests;`).
- `no-unnecessary-condition`: niente `?.` su valori non nullabili.
- `member-ordering`: campi statici, poi campi d'istanza (pubblici → protetti → privati), costruttore,
  metodi statici, metodi d'istanza (pubblici → protetti → privati). Gli `inject()` sono campi:
  `private readonly x = inject(X)` va **dopo** i campi pubblici (come in `login.ts`).

## Sicurezza (B12)

- Dati nei template solo con `{{ }}` o binding. Vietati da ESLint `innerHTML`, `outerHTML`, `srcdoc`,
  `insertAdjacentHTML`, `document.write` e `bypassSecurityTrust*`; HTML inevitabile solo dopo
  `DomSanitizer.sanitize(SecurityContext.HTML, …)`.
- Il token viaggia solo nell'header `Authorization` (`auth.interceptor.ts`): mai in un indirizzo o cookie.

## Errori HTTP

- Distinguere gli status che hanno significati diversi per l'utente: un `429` (rate limit) non è un
  `401` (credenziali) — esempio in `login.ts`, con messaggio dedicato.

## Test

- Vitest, `*.spec.ts` accanto al componente; `TestBed` con `provideTranslateService()`, dipendenze
  finte con `vi.fn()`.
- Un test per ogni ramo di comportamento nuovo (es. il ramo `429` del login).
