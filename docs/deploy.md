# Deploy — immagine, target server e target cloud

> Deliverable dello step **B4 — Deploy costo-zero** (`specs/B4-deploy-costo-zero/`). Una sola
> immagine, configurata solo da variabili d'ambiente con il solo profilo Spring `prod`, per due
> target:
>
> - **target server**: VM con Docker Compose (Caddy + app + Postgres), riferimento Oracle Cloud
>   Always Free, VM Ampere A1 (§2);
> - **target cloud**: Google Cloud Run + Neon (§3).
>
> **Entrambi i target sono verificati solo in CI** (job `image` di `.github/workflows/image.yml`,
> scenari server e cloud), non ancora su un'istanza reale: la verifica reale è lo step **B4a**,
> bloccato finché l'utente non decide sugli account (D8, D9). Cosa è verificato e cosa no:
> [`sicurezza.md`](sicurezza.md) §4.
>
> Le cifre dei free tier cambiano spesso: ogni valore riporta la data in cui è stato letto, e va
> riverificato sulla pagina del provider prima di usarlo.

---

## 1. Parte comune

### 1.1 Immagine e tag

- Costruita da **Jib** (nessun Dockerfile), base `eclipse-temurin:25-jre-noble`, utente `1000`,
  porta `8080`, entrypoint `src/main/docker/jib/entrypoint.sh` (legge `JAVA_OPTS`).
- **Multi-arch**: `linux/amd64` (Cloud Run) e `linux/arm64` (Ampere A1), nello stesso manifest.
- Pubblicata su **GHCR** dal workflow `image.yml`, job _Pubblicazione su GHCR_, a ogni push su
  `main` **dopo** che il workflow `ci` è verde sullo stesso commit:
  - `ghcr.io/<owner>/basewebapp:sha-<7 caratteri>` — il tag da usare nei deploy;
  - `ghcr.io/<owner>/basewebapp:main` — mobile, solo per comodità: **mai** nei deploy.
- **Versione in esecuzione:** il commit si legge dal tag `sha-<7>` dell'immagine o dal suo digest
  (sulla VM `docker inspect --format '{{.Config.Image}}' <container>` dà `ghcr.io/<owner>/basewebapp:sha-<7>`,
  `docker image inspect --format '{{index .RepoDigests 0}}' <immagine>` il digest; revisione del servizio su Cloud Run), non da `/management/info`, che in prod non pubblica `git` né `build` (B4f, `sicurezza.md` §4).
- Pacchetto **pubblico** (D3): l'immagine non contiene segreti. La visibilità si imposta una volta
  dalle impostazioni del pacchetto su GitHub (azione U5). Se diventerà privato: sulla VM serve un
  token `read:packages` (`docker login ghcr.io`), su Cloud Run va rivista l'origine (§3.4).
- Build locale (serve Docker): frontend di produzione e immagine nel daemon locale,

  ```bash
  ./mvnw -ntp -Pprod -DskipTests package jib:dockerBuild -Djib.to.image=basewebapp:local
  ```

  `-Pprod` include il frontend di produzione ed esclude devtools e `spring-boot-docker-compose`.
  `jib:dockerBuild` costruisce solo la piattaforma del daemon; per forzarne una:
  `-Djib.from.platforms=linux/arm64`.

### 1.2 Variabili d'ambiente

Tabella unica per i due target. **Obbl.** = obbligatoria, **Fac.** = facoltativa, **—** = non si
usa su quel target. Le variabili dell'app sono lette da Spring (relaxed binding) o dai placeholder
di `application-prod.yml`; quelle del solo compose servono a `compose.yml` e a Caddy.

| Variabile                                                      | Server (compose)                                | Cloud (Cloud Run)                                    | Default                                                              | Segreto | Note                                                                                                                                                                                                                                                                                                                                                  |
| -------------------------------------------------------------- | ----------------------------------------------- | ---------------------------------------------------- | -------------------------------------------------------------------- | ------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `SPRING_PROFILES_ACTIVE`                                       | Obbl. (fissata a `prod` nel compose)            | Obbl.                                                | —                                                                    | No      | Solo `prod`: **mai** `secret-samples` né `api-docs`. Se è vuota l'entrypoint usa `prod`                                                                                                                                                                                                                                                               |
| `SPRING_DATASOURCE_URL`                                        | Obbl. (fissata nel compose)                     | Obbl.                                                | `jdbc:postgresql://localhost:5432/baseWebApp`                        | No      | Cloud: endpoint **diretto** di Neon con TLS (§3.3)                                                                                                                                                                                                                                                                                                    |
| `SPRING_DATASOURCE_USERNAME`                                   | Obbl. (fissata: `baseWebApp`)                   | Obbl.                                                | —                                                                    | No      |                                                                                                                                                                                                                                                                                                                                                       |
| `SPRING_DATASOURCE_PASSWORD`                                   | Obbl. (da `POSTGRES_PASSWORD`)                  | Obbl. (Secret Manager)                               | —                                                                    | **Sì**  | L'entrypoint accetta anche `SPRING_DATASOURCE_PASSWORD_FILE`                                                                                                                                                                                                                                                                                          |
| `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE`                   | Fac.                                            | Fac. (consigliata `5`)                               | `10` (Hikari)                                                        | No      | Da ridurre sui DB gestiti con poche connessioni                                                                                                                                                                                                                                                                                                       |
| `JHIPSTER_SECURITY_AUTHENTICATION_JWT_BASE64_SECRET`           | Obbl.                                           | Obbl. (Secret Manager)                               | nessuno: senza valore l'app **non parte**                            | **Sì**  | `openssl rand -base64 64 \| tr -d '\n'`. Se cambia, i token emessi decadono                                                                                                                                                                                                                                                                           |
| `INITIAL_ADMIN_PASSWORD`                                       | Obbl. al primo avvio (`.env`), poi si toglie    | Obbl. al primo avvio (Secret Manager), poi si toglie | vuota                                                                | **Sì**  | Prima password di `admin`, da 12 caratteri a 72 byte: `openssl rand -hex 16`. Se serve e manca, l'app **non parte** (§1.5). Senza caratteri di controllo. L'entrypoint accetta anche `INITIAL_ADMIN_PASSWORD_FILE` e toglie il fine riga finale                                                                                                       |
| `JHIPSTER_MAIL_BASE_URL`                                       | Fac. (il compose usa `https://${SITE_ADDRESS}`) | Fac. (URL `run.app`)                                 | segnaposto                                                           | No      | Nessun SMTP in prod (§1.7)                                                                                                                                                                                                                                                                                                                            |
| `CORS_ALLOWED_ORIGINS`                                         | Fac.                                            | Fac.                                                 | vuota = CORS disattivato                                             | No      | Origini separate da virgole                                                                                                                                                                                                                                                                                                                           |
| `CORS_ALLOWED_ORIGIN_PATTERNS`                                 | Fac.                                            | Fac.                                                 | vuota                                                                | No      |                                                                                                                                                                                                                                                                                                                                                       |
| `LOGIN_RATE_LIMIT_ENABLED`                                     | Fac. (\*)                                       | Fac.                                                 | `true`                                                               | No      | Rate limit del login, `sicurezza.md` §4.1                                                                                                                                                                                                                                                                                                             |
| `LOGIN_RATE_LIMIT_MAX_ATTEMPTS`                                | Fac. (\*)                                       | Fac.                                                 | `5`                                                                  | No      | Lo smoke test va lanciato con lo stesso valore (`--max-attempts`)                                                                                                                                                                                                                                                                                     |
| `LOGIN_RATE_LIMIT_WINDOW`                                      | Fac. (\*)                                       | Fac.                                                 | `5m`                                                                 | No      |                                                                                                                                                                                                                                                                                                                                                       |
| `LOGIN_RATE_LIMIT_MAX_TRACKED_CLIENTS`                         | Fac. (\*)                                       | Fac.                                                 | `10000`                                                              | No      |                                                                                                                                                                                                                                                                                                                                                       |
| `ACCOUNT_RATE_LIMIT_ENABLED`                                   | Fac. (\*)                                       | Fac.                                                 | `true`                                                               | No      | Limite su registrazione, reset, cambio password e creazione delegata degli utenti, `sicurezza.md` §4.1                                                                                                                                                                                                                                                |
| `ACCOUNT_RATE_LIMIT_MAX_REQUESTS`                              | Fac. (\*)                                       | Fac.                                                 | `10`                                                                 | No      | Conta anche le richieste riuscite. Molti utenti dietro lo stesso indirizzo (una scuola, un ufficio) lo condividono: se si registrano insieme, alzarlo                                                                                                                                                                                                 |
| `ACCOUNT_RATE_LIMIT_WINDOW`                                    | Fac. (\*)                                       | Fac.                                                 | `10m`                                                                | No      |                                                                                                                                                                                                                                                                                                                                                       |
| `ACCOUNT_RATE_LIMIT_MAX_TRACKED_CLIENTS`                       | Fac. (\*)                                       | Fac.                                                 | `10000`                                                              | No      |                                                                                                                                                                                                                                                                                                                                                       |
| `PASSWORD_RESET_INTERVAL`                                      | Fac. (\*)                                       | Fac.                                                 | `2m`                                                                 | No      | Attesa minima fra due email di reset allo stesso account; `0` per non averne                                                                                                                                                                                                                                                                          |
| `GOOGLE_LOGIN_CLIENT_ID`                                       | Fac. (`.env`)                                   | Fac.                                                 | vuota = accesso con Google spento                                    | No      | Procedura in §1.9. Con una sola delle due credenziali l'app **non parte** e nomina quella che manca                                                                                                                                                                                                                                                   |
| `GOOGLE_LOGIN_CLIENT_SECRET`                                   | Fac. (`.env`)                                   | Fac. (Secret Manager)                                | vuota                                                                | **Sì**  | Come sopra                                                                                                                                                                                                                                                                                                                                            |
| `EXTERNAL_LOGIN_SIGN_UP`                                       | Fac. (`.env`)                                   | Fac.                                                 | `true`                                                               | No      | Da scegliere **insieme** alle credenziali. `true`: chiunque abbia un account Google ottiene un utente; `false`, per le app riservate: entra solo chi ha già un utente e lo ha collegato (§1.9)                                                                                                                                                        |
| `EXTERNAL_LOGIN_RATE_LIMIT_MAX_REQUESTS`                       | Fac. (\*)                                       | Fac.                                                 | `30`                                                                 | No      | Avvii dell'accesso con Google per client, `sicurezza.md` §4.1                                                                                                                                                                                                                                                                                         |
| `EXTERNAL_LOGIN_RATE_LIMIT_WINDOW`                             | Fac. (\*)                                       | Fac.                                                 | `10m`                                                                | No      |                                                                                                                                                                                                                                                                                                                                                       |
| `SERVER_TOMCAT_REMOTEIP_INTERNAL_PROXIES`                      | — (Caddy è su rete privata, già fidata)         | Fac., da decidere in B4a                             | default di Tomcat: loopback, link-local, reti private                | No      | Proxy fidati: elenco CIDR separato da virgole (es. `203.0.113.0/24`) oppure espressione regolare; **sostituisce** il default                                                                                                                                                                                                                          |
| `SERVER_TOMCAT_REMOTEIP_TRUSTED_PROXIES`                       | —                                               | Fac., da decidere in B4a                             | vuota                                                                | No      | Proxy intermedi fidati quando compaiono in `X-Forwarded-For`: **espressione regolare**, non CIDR (es. `203\.0\.113\.\d+`) (§3.7)                                                                                                                                                                                                                      |
| `MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE`                    | Fac. (\*)                                       | Fac.                                                 | `health,info,prometheus,metrics,jhimetrics` (`application-prod.yml`) | No      | Endpoint dell'actuator esposti (sotto ADMIN, salvo health e info). **Sostituisce** la lista: va ripetuta per intero, altrimenti spariscono health (healthcheck del compose) e prometheus. Es. per la pagina Logs: `health,info,prometheus,metrics,jhimetrics,loggers`. Rischi e endpoint da non esporre mai (`env`, `configprops`): `sicurezza.md` §4 |
| `MANAGEMENT_INFO_GIT_ENABLED`, `MANAGEMENT_INFO_BUILD_ENABLED` | Fac. (\*), sconsigliate                         | Fac., sconsigliate                                   | `false` (`application-prod.yml`)                                     | No      | Con `true` `/management/info`, pubblico, torna a mostrare a chiunque commit e branch (`git`) o artifact e versione (`build`). La versione in esecuzione si ricava dall'immagine (§1.1). Rischi: `sicurezza.md` §4                                                                                                                                     |
| `JAVA_OPTS`                                                    | Fac.                                            | Fac.                                                 | compose: `-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError`       | No      | Letta dall'entrypoint                                                                                                                                                                                                                                                                                                                                 |
| `PORT`                                                         | —                                               | Impostata da Cloud Run (`--port=8080`)               | —                                                                    | No      | L'app ascolta comunque su `8080` (`server.port`)                                                                                                                                                                                                                                                                                                      |
| `APP_IMAGE`                                                    | Obbl. (`.env`)                                  | —                                                    | —                                                                    | No      | `ghcr.io/<owner>/basewebapp:sha-<7>`                                                                                                                                                                                                                                                                                                                  |
| `SITE_ADDRESS`                                                 | Obbl. (`.env`)                                  | —                                                    | —                                                                    | No      | Nome del sito per Caddy                                                                                                                                                                                                                                                                                                                               |
| `ACME_CA`                                                      | Obbl. (`.env`)                                  | —                                                    | —                                                                    | No      | CA di staging o di produzione di Let's Encrypt (§2.4)                                                                                                                                                                                                                                                                                                 |
| `ACME_EMAIL`                                                   | Obbl. (`.env`)                                  | —                                                    | —                                                                    | No      | Account ACME                                                                                                                                                                                                                                                                                                                                          |
| `POSTGRES_PASSWORD`                                            | Obbl. (`.env`)                                  | —                                                    | —                                                                    | **Sì**  | Usata da Postgres e passata all'app                                                                                                                                                                                                                                                                                                                   |
| `APP_MEM_LIMIT`                                                | Fac. (`.env`)                                   | —                                                    | `1g`                                                                 | No      | Limite di memoria del container `app` (§1.8)                                                                                                                                                                                                                                                                                                          |

(\*) Il compose non le passa all'app: per cambiarle, aggiungerle alla sezione `environment` del
servizio `app` in `compose.yml`. Non vanno passate vuote: una variabile vuota sostituisce il
default di `application-prod.yml` e l'avvio fallisce.

### 1.3 Rilascio e rollback (manuali, D4)

- **Server**: in `.env` si cambia `APP_IMAGE` con il nuovo tag `sha-…`, poi
  `docker compose pull && docker compose up -d`. Liquibase applica i changeset all'avvio. Se la versione cambia
  anche `src/main/docker/prod/` (compose, `Caddyfile`), **prima** si aggiornano quei file sulla VM: il `.env` resta com'è.
  È il caso della versione che introduce `INITIAL_ADMIN_PASSWORD` (§1.5).
- **Cloud**: `gcloud run services update basewebapp --region=<REGION> --image=<…:sha-…>`. Crea
  una revisione nuova cambiando **solo** l'immagine: variabili d'ambiente (compresa
  `JHIPSTER_MAIL_BASE_URL`), segreti e limiti restano quelli della revisione precedente. Se invece
  si rilancia il comando completo di §3.5, `--set-env-vars` sostituisce **tutte** le variabili: va
  ripetuta anche `JHIPSTER_MAIL_BASE_URL`.
- **Rollback**: stesso comando con il tag `sha-…` precedente. Liquibase **non** annulla i
  changeset già applicati: un rollback attraverso una migrazione dello schema va valutato caso per
  caso (backup prima del rilascio, §2.7).

### 1.4 Dominio e HSTS

- **Sottodominio gratuito, solo per le prove** (target server, D2), da un servizio di DNS dinamico.
  - Let's Encrypt limita i certificati per _dominio registrato_, che individua con la Public
    Suffix List: fino a **50 certificati ogni 7 giorni** per dominio registrato, e **5 ogni 7
    giorni** per lo stesso insieme di nomi (pagina "Rate Limits" di Let's Encrypt, letta il
    2026-12-05). Se il dominio del servizio DNS dinamico **non** è nella Public Suffix List, il
    primo limite è condiviso con tutti i suoi utenti e l'emissione può fallire: verificarlo prima
    di sceglierlo.
  - Durante le prove Caddy usa la CA di **staging** (`ACME_CA`), che non consuma questi limiti.
- **HSTS**: l'app invia `Strict-Transport-Security: max-age=31536000 ; includeSubDomains`, senza
  `preload`. Vale solo per l'host che lo invia e i suoi sottodomini: su un sottodominio condiviso è
  innocuo.
  - `preload` **non** va mai aggiunto né richiesto: la lista di preload accetta solo domini
    registrati, e su un dominio condiviso imporrebbe HTTPS agli altri utenti del servizio.
- **Dominio proprio** (applicazioni vere): se l'app sta sull'apex, `includeSubDomains` impone
  HTTPS per un anno a **tutti** i sottodomini. `preload` resta una scelta esplicita del consumer,
  difficile da revocare. L'header oggi non è configurabile.
- **Cloud**: dominio `*.run.app`, TLS e certificato di Google. Un dominio proprio su Cloud Run è
  fuori ambito.
- L'HSTS arriva solo se l'app vede la richiesta come HTTPS: dietro proxy serve
  `server.forward-headers-strategy: native` (già in `application-prod.yml`) e un proxy fidato che
  imposti `X-Forwarded-Proto`. Lo smoke test lo controlla.

### 1.5 Account di default e prima password (D6, B10)

Il changelog iniziale di Liquibase crea **sempre** `admin`/`admin` e `user`/`user`, che in sviluppo servono. In
produzione (`prod`) un controllo a ogni avvio, **prima di aprire la porta**, non li lascia mai attivi:

| Situazione                                                              | Cosa fa l'app                                                                                  |
| ----------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------- |
| `admin` ha ancora la password predefinita, `INITIAL_ADMIN_PASSWORD` c'è | `admin` riceve quella password e resta attivo                                                  |
| Come sopra, ma la variabile manca e non ci sono altri admin attivi      | **Non parte**: `The administrator still has the default password: set INITIAL_ADMIN_PASSWORD…` |
| Come sopra, ma un altro admin attivo ha una password propria            | Parte; `admin` viene disattivato                                                               |
| `user` ha ancora la password predefinita                                | Password casuale e account disattivato: si può eliminare da _Gestione utenti_                  |
| Le password sono già state cambiate                                     | Nulla: la variabile viene ignorata, anche se non è valida                                      |

Il controllo riconosce i due account anche se sono stati rinominati. Se l'app non parte non cambia nulla nel
database: basta impostare la variabile e riavviare.

**Primo avvio**

1. Generare la password con `openssl rand -hex 16` e metterla in `INITIAL_ADMIN_PASSWORD` (server: §2.4; cloud:
   §3.4). Meglio non inventarla: il carattere `$` e le sequenze `${…}` vengono sostituiti da Compose e da Spring, e
   un valore che contiene `${INITIAL_ADMIN_PASSWORD}` fa fallire l'avvio con un errore che lo può mostrare.
2. Avviare **una sola istanza**: due insieme su un database vuoto possono scontrarsi mentre Liquibase crea le
   sue tabelle, e una delle due esce.
3. Accedere come `admin` con quella password e cambiarla (pagina _Account → Password_), con una generata e
   conservata in un password manager. Chi amministra il server può leggere la variabile.
4. Togliere la variabile (server: svuotare la riga di `.env` e ripetere `docker compose up -d`; cloud: §3.6).
5. Verifica: `smoke-test.sh <url> --default-accounts` (entrambi i login predefiniti devono fallire).

Aprire l'accesso pubblico solo dopo il passo 4 resta possibile (§2.6, §3.6), ma non è più necessario.

**Aggiornare un'app già installata.** Se la password di `admin` è già stata cambiata non serve impostare nulla. Se è
ancora quella predefinita, la variabile va impostata **insieme** alla nuova versione: senza, l'app non parte e il sito
resta fermo finché non la si imposta o non si torna al tag precedente (§1.3).

- **Server**: per prima cosa aggiornare `src/main/docker/prod/` sulla VM. Il `compose.yml` di prima **non passa la
  variabile all'app**, che si riavvierebbe di continuo anche con il `.env` giusto. Poi in `.env` aggiungere
  `INITIAL_ADMIN_PASSWORD=…`, cambiare `APP_IMAGE` ed eseguire `docker compose pull && docker compose up -d`.
- **Cloud**: creare il segreto e pubblicare immagine e variabile nella stessa revisione (§3.6).

**App già raggiungibile da internet con `admin`/`admin`.** Cambiare la password non basta: chi era entrato ha un
token che vale fino a 30 giorni. Oltre alla variabile:

- cambiare `JHIPSTER_SECURITY_AUTHENTICATION_JWT_BASE64_SECRET`: tutte le sessioni si chiudono e tutti rifanno il login;
- cercare amministratori sconosciuti in _Amministrazione → Gestione utenti_.

**Recupero della password di un amministratore** (in produzione non c'è un server di posta, §1.7). L'account deve
essere attivo e avere `ROLE_ADMIN` o un altro ruolo senza padre (`sicurezza.md` §4.3).

1. Preparare la nuova password **prima** di toccare il database, senza ancora riavviare (server: `INITIAL_ADMIN_PASSWORD` in
   `.env`; cloud: segreto e permesso di §3.6).
2. Sul server, dalla cartella del compose; sul cloud la stessa query si esegue dalla console del database:

   ```bash
   docker compose exec postgresql psql -U baseWebApp -d baseWebApp \
     -c "update jhi_user set password_hash = 'RESET' where login = '<login>'"
   ```

   Deve rispondere `UPDATE 1`. Da qui nessuno accede con la password di quell'account.

3. **Subito dopo** riavviare con la variabile (server: `docker compose up -d`; cloud: `gcloud run services update` di §3.6).
   Nel frattempo gli altri usano l'app solo finché resta accesa: un avvio senza la variabile fallisce con
   `An administrator is waiting for a new password: set INITIAL_ADMIN_PASSWORD…`. Sul cloud, con `--min-instances=0`,
   basta un avvio a freddo.
4. Accedere, cambiare la password e togliere la variabile, come nei passi 3 e 4 del primo avvio.

Se nei log all'avvio compare `There is no active administrator`, nessun account attivo ha un ruolo di
amministratore e l'app parte lo stesso. Si usa la stessa procedura su un account che ha il ruolo, aggiungendo `activated = true` alla query:
`set password_hash = 'RESET', activated = true`.

**Se l'app non parte** il compose la riavvia di continuo (`restart: unless-stopped`) e `docker compose up -d` resta in
attesa o segnala `app` come non healthy. Il motivo si legge con `docker compose logs app`. Se chiede
`INITIAL_ADMIN_PASSWORD` ma in `.env` c'è, controllare che arrivi all'app, senza stampare il valore:

```bash
docker compose config | grep -c INITIAL_ADMIN_PASSWORD                  # 0: compose.yml vecchio, da aggiornare
docker compose config | grep INITIAL_ADMIN_PASSWORD | grep -vc '""$'    # 0: valore vuoto in .env
```

### 1.6 Smoke test

```bash
src/main/docker/prod/smoke-test.sh <url-base> [--insecure] [--no-http-redirect] [--default-accounts] [--max-attempts N]
```

`--max-attempts` accetta valori da 1 a 250 (default 5).

Controlla, una riga per controllo, fermandosi al primo fallimento (exit code ≠ 0):

- `Content-Security-Policy` **identica** a quella di `application-prod.yml` (letta dal file, non
  duplicata: lo script va lanciato da una copia del repository, oppure con `--csp-file`);
- `Strict-Transport-Security` uguale a `max-age=31536000 ; includeSubDomains` (niente `preload`);
- redirect `http://` → `https://` (salvo `--no-http-redirect`, per `run.app`);
- `index.html` e `swagger-ui/index.html` senza script inline (la CSP li bloccherebbe); i blocchi di dati JSON, per esempio i
  dati strutturati `application/ld+json` di una pagina SEO, sono ammessi;
- `/management/health` 200, `UP`, senza dettagli;
- `/management/info` 200 senza token, con `activeProfiles` e senza `git` né `build` (B4f);
- `/management/prometheus` 401;
  `/management/env`, `/v3/api-docs`, `/management` (discovery), `/management/jhimetrics` e
  `/management/loggers` 401 o 404 senza token;
- la pagina principale non imposta cookie; `/api/v1/external-login/providers` risponde 200 con i soli identificatori dei
  provider (`[]` a funzione spenta) e l'avvio con un provider sconosciuto risponde 404 senza cookie (B13);
- con `--default-accounts`: login `admin`/`admin` e `user`/`user` rifiutati (401);
- rate limit: i primi tentativi falliti (utente inesistente, password casuale) rispondono 401, il
  successivo **429** con `Retry-After` e `application/problem+json`, anche se ogni tentativo porta
  un `X-Forwarded-For` diverso e inventato.

**Effetto collaterale:** a fine test il client che lo esegue resta bloccato sul login per la
finestra del rate limit (default 5 minuti). Rilanciarlo prima fallisce con un messaggio esplicito.
Lo stesso test da **un'altra rete** nello stesso momento deve passare: dimostra che la chiave del
limite è l'IP del client e non quello del proxy. La seconda rete può essere il runner di GitHub:
workflow `smoke` (`.github/workflows/smoke.yml`), avvio manuale dalla tab Actions con l'URL
`https://…` e le opzioni `insecure` e `default-accounts` (attiva di default). Non usa segreti.

`--insecure` serve con la CA interna di Caddy (CI) o con la CA di staging di Let's Encrypt.

### 1.7 Email: nessun SMTP in prod (D5)

Il profilo `prod` non ha un server SMTP configurato. Conseguenze:

- attivazione degli account e reset della password **non funzionano**;
- `/api/register` è pubblico: crea account che non si possono attivare. Disattivare la
  registrazione in prod, o configurare un SMTP, è il tema di una spec separata;
- gli account si gestiscono dall'amministrazione (creazione e attivazione da parte di `admin`);
- chi è entrato la prima volta con Google non conosce la propria password e non può impostarne una: se perde l'account
  Google resta fuori, e non può scollegarlo. Un'app che accetta nuovi utenti da Google ha bisogno di un server SMTP (§1.9).

### 1.8 Memoria e avvio: misure

| Misura                                                                             | Valore                                | Dove, quando                                     |
| ---------------------------------------------------------------------------------- | ------------------------------------- | ------------------------------------------------ |
| Memoria del container `app` dopo l'avvio (scenario server)                         | 311 MiB su limite 1 GiB               | locale, Docker 29, x86-64, 2026-12-05            |
| Memoria del container `app` dopo lo smoke test                                     | 347 MiB                               | idem                                             |
| Avvio del container `app` → `/management/health` UP, DB vuoto (Liquibase completo) | 8,4 s                                 | idem                                             |
| Scenario cloud (Postgres con TLS): memoria dopo l'avvio                            | 334 MiB su limite 1 GiB               | idem                                             |
| Scenario cloud: avvio → health UP                                                  | 8,7 s                                 | idem                                             |
| Valori del runner di CI (`ubuntu-latest`)                                          | **da riportare dopo il run della PR** | riepilogo del job _Immagine e scenari di deploy_ |

Il riepilogo di ogni run del job _Immagine e scenari di deploy_ di `image.yml` riporta le stesse
misure sul runner di CI (più lento: i tempi crescono). Da questi numeri:

- **limite del container 1 GiB** e `-XX:MaxRAMPercentage=75` (heap massimo circa 768 MiB): la JVM
  a regime usa circa un terzo del limite, il resto è margine per picchi, metaspace e thread. 512
  MiB sarebbero già stretti (heap massimo circa 384 MiB) senza un guadagno reale sulla VM;
- `-XX:+ExitOnOutOfMemoryError`: in caso di OOM il processo esce e Docker o Cloud Run lo
  riavviano, invece di restare in uno stato degradato;
- su Cloud Run **1 GiB** (`--memory=1Gi`), per lo stesso motivo.

### 1.9 Accesso con Google (facoltativo, B13)

Senza credenziali la funzione è spenta e il pulsante non si vede. Come funziona e perché: `sicurezza.md` §4.5.

**1. Prima di accenderla, decidere chi può entrare.** Vale per ogni app:

| `EXTERNAL_LOGIN_SIGN_UP`    | Chi entra                                                                                     | Serve anche                                                                    |
| --------------------------- | --------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------ |
| `true` (valore di partenza) | chiunque abbia un account Google: al primo accesso nasce un utente con il solo `ROLE_USER`    | un server SMTP (§1.7), con cui chi è nato da Google può impostare una password |
| `false`                     | solo chi ha già un utente: entra una volta con la password e collega Google da _Impostazioni_ | —                                                                              |

Per un gestionale interno la scelta è `false`.

Gli **amministratori** entrano solo con la password. Chi è nato da Google e deve diventare amministratore imposta
**prima** una password con _Password dimenticata_ e prova a usarla: dal momento in cui riceve il ruolo Google non lo fa più entrare.

**2. Creare le credenziali su Google.** Nomi dei menu letti su `developers.google.com` il 2027-01-01; la console è in inglese se
la lingua dell'account lo è.

1. Aprire la [Google Cloud Console](https://console.cloud.google.com/) e creare un **progetto**, uno per app. Google chiede progetti
   separati anche per prove e produzione: per lo sviluppo se ne crea un secondo.
2. _Menu → Google Auth platform → Branding_. Se compare _Google Auth platform not configured yet_, premere **Get Started** e
   compilare: **App name** e **User support email** (li vede chi accede), **Audience** = _External_, un indirizzo in
   **Contact Information**, accettazione delle condizioni, **Create**. _Internal_ esiste solo per le organizzazioni Google Workspace e
   ammette solo i loro account.
3. In **Branding** completare logo, pagina principale, informativa sulla privacy e **Authorized domains**: il dominio registrato,
   per esempio `example.org` per `app.example.org`.
4. In **Data Access** non serve aggiungere nulla: l'app chiede solo `openid`, `email` e `profile`, e solo `openid` con
   `EXTERNAL_LOGIN_SIGN_UP=false`.
5. In **Clients** premere **Create client**, tipo **Web application**. Lasciare vuoto _Authorized JavaScript origins_: l'app non usa
   script di Google. In **Authorized redirect URIs** inserire gli indirizzi di ritorno, identici carattere per carattere, senza `/`
   finale:

   | Ambiente                     | Indirizzo                                                                                            |
   | ---------------------------- | ---------------------------------------------------------------------------------------------------- |
   | Produzione                   | `https://<dominio>/api/v1/external-login/google/callback`, uno per ogni dominio da cui si apre l'app |
   | Sviluppo con `npm start`     | `http://localhost:4200/api/v1/external-login/google/callback`                                        |
   | Sviluppo con l'app su `8080` | `http://localhost:8080/api/v1/external-login/google/callback`                                        |

   Google accetta `http` solo per `localhost`, e non accetta indirizzi IP.

6. Premere **Create** e copiare subito **Client ID** e **Client secret**: il segreto si vede solo in quel momento. Se si perde se ne
   crea un altro.
7. Finché lo stato di pubblicazione (_Publishing status_) è **Testing** entrano solo gli account elencati in
   **Audience → Test users**. Per aprire a tutti si passa a **In production**. Google può chiedere di verificare nome, logo e proprietà del
   dominio (con Google Search Console): di solito pochi minuti, a volte 2–3 giorni lavorativi.

Da verificare nella console, perché le pagine lette non lo dicono: l'etichetta esatta del pulsante che porta a _In production_, e
quanto tempo passa prima che un indirizzo di ritorno nuovo funzioni. Un sottodominio di un servizio DNS condiviso (§1.4) può non
superare la verifica del dominio: va bene solo per le prove.

**3. Dare le credenziali all'app.** Mai in git, in chat o in una issue.

- **Server**: aggiornare prima `src/main/docker/prod/` sulla VM (il `compose.yml` di prima non passa le variabili all'app), poi
  compilare in `.env` `GOOGLE_LOGIN_CLIENT_ID`, `GOOGLE_LOGIN_CLIENT_SECRET` ed `EXTERNAL_LOGIN_SIGN_UP`, e `docker compose up -d`.
- **Cloud**: il segreto va in Secret Manager, con lo stesso permesso degli altri (§3.4):

  ```bash
  read -rs -p 'Client secret di Google: ' GOOGLE_SECRET && echo
  printf '%s' "$GOOGLE_SECRET" | gcloud secrets create basewebapp-google-login --data-file=- && unset GOOGLE_SECRET
  gcloud secrets add-iam-policy-binding basewebapp-google-login \
    --member='serviceAccount:<service-account-del-servizio>' --role='roles/secretmanager.secretAccessor'
  gcloud run services update basewebapp --region=<REGION> \
    --update-env-vars=GOOGLE_LOGIN_CLIENT_ID=<client-id>,EXTERNAL_LOGIN_SIGN_UP=<true|false> \
    --update-secrets=GOOGLE_LOGIN_CLIENT_SECRET=basewebapp-google-login:latest
  ```

  Non provato su un servizio reale (B4a): l'app ricava l'indirizzo di ritorno da ciò che le dice il proxy (§3.7).

- **Sviluppo**: le stesse variabili nell'ambiente da cui parte il backend. L'app si apre da `localhost`, non da `127.0.0.1`.

**4. Provare** con un account Google vero: entrare con la password di un utente non amministratore, collegare Google da
_Impostazioni_, uscire, rientrare con Google, scollegare.

| Sintomo                                                                          | Causa probabile                                                                                                                                                              |
| -------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| L'app non parte e nomina `GOOGLE_LOGIN_CLIENT_ID` o `GOOGLE_LOGIN_CLIENT_SECRET` | c'è solo una delle due                                                                                                                                                       |
| Il pulsante non si vede                                                          | variabili non arrivate all'app: `curl https://<dominio>/api/v1/external-login/providers` deve rispondere `[{"id":"google"}]`                                                 |
| Google mostra `redirect_uri_mismatch`                                            | l'indirizzo nella console non è identico a quello della tabella, oppure l'app non vede `https` dal proxy                                                                     |
| Google rifiuta l'account                                                         | app in stato _Testing_ e account non fra i _Test users_                                                                                                                      |
| «Questo account non può essere usato per accedere»                               | `EXTERNAL_LOGIN_SIGN_UP=false` e account non collegato, email già di un utente, utente disattivato o amministratore. La causa è nel log: `External login refused: … cause=…` |
| «L'operazione non è riuscita»                                                    | segreto sbagliato, o l'app non raggiunge `oauth2.googleapis.com` e `www.googleapis.com` in HTTPS                                                                             |

Per **spegnere** la funzione si svuotano le due credenziali e si riavvia. Gli utenti restano, ma chi non ha mai impostato una
password non entra più. Il logo in `content/images/google-g.png` e l'aspetto del pulsante seguono le regole di Google: non si
cambiano.

Chi accende la funzione cita Google nella propria informativa sulla privacy (`sicurezza.md` §7).

---

## 2. Percorso server — VM con Docker Compose (Oracle Always Free, Ampere A1)

> **Verificato solo in CI** (scenario server di `image.yml`: compose di produzione con Caddy in TLS
> interno su `localhost`, smoke test) e in locale con lo stesso compose, compresa una prova nel
> browser. La verifica su istanza reale (VM, firewall, certificato di Let's Encrypt, smoke test da
> due reti, IPv6) e i valori marcati "da verificare" sono lo step **B4a** (D9).

File in `src/main/docker/prod/`: `compose.yml`, `Caddyfile`, `.env.example`, `smoke-test.sh`.

### 2.1 Free tier (letto il 2026-12-05)

- Pagina "Oracle Cloud Free Tier": le risorse Always Free includono le istanze **Arm Ampere A1**
  e restano disponibili anche dopo i 30 giorni di prova; per l'iscrizione serve la carta.
- La quota A1 (storicamente 4 OCPU e 24 GB complessivi) **non è stata confermata** alla data:
  verificarla nella pagina "Always Free Resources" della documentazione Oracle.
- La stessa pagina avverte che gli **account inattivi per 30 giorni o più** possono essere
  sospesi o chiusi; esiste anche una politica di recupero delle istanze Always Free poco usate
  (soglie da leggere nella documentazione vigente). Nessun carico artificiale senza una decisione
  dell'utente.
- La capacità A1 è spesso esaurita nelle region più richieste: scegliere una region con capacità.

### 2.2 VM e Docker

1. Istanza A1 (Ubuntu o Oracle Linux), chiave SSH personale, IP pubblico.
2. Docker Engine e plugin Compose dal repository ufficiale di Docker per la distribuzione.
3. Copia del repository (o almeno di `src/main/docker/prod/` e di
   `src/main/resources/config/application-prod.yml`, che lo smoke test legge).
4. Aggiornamenti di sicurezza del sistema operativo attivi (es. `unattended-upgrades` su Ubuntu).

### 2.3 Firewall: provider **e** sistema operativo

Su Oracle servono entrambi: la _security list_ (o il network security group) della VCN e il
firewall della VM (le immagini Oracle hanno regole `iptables`/`firewalld` restrittive di default).

| Porta      | Aperta a           | Perché                                                        |
| ---------- | ------------------ | ------------------------------------------------------------- |
| 22/tcp     | solo il proprio IP | SSH                                                           |
| 80/tcp     | tutti              | challenge ACME HTTP-01 e redirect a HTTPS                     |
| 443/tcp    | tutti              | sito                                                          |
| 8080, 5432 | **nessuno**        | il compose non le pubblica; restano chiuse anche nel firewall |

Chi sceglie il primo avvio non esposto (§2.6, facoltativo) tiene chiuse 80 e 443 anche nella security list.

**Attenzione:** le porte pubblicate da Docker scavalcano `ufw` e `firewalld` (Docker inserisce le
sue regole `iptables` prima di quelle del firewall del sistema). Per le porte del compose, cioè 80
e 443, la chiusura reale durante il primo avvio è quindi **solo la security list** del provider.

**IPv6.** Se il sottodominio ha anche un record AAAA, i client IPv6 arrivano a Docker che, senza
IPv6 abilitato, li inoltra a Caddy tramite il proxy userland: Caddy vede allora l'IP del gateway
della rete Docker (172.x) per **tutti** quei client, e il rate limit del login diventa una chiave
unica (un client blocca tutti). Due soluzioni:

- solo un record **A** (IPv4) per il sottodominio, nessun AAAA: la scelta più semplice per le prove;
- oppure IPv6 abilitato in Docker (`"ipv6": true` e `"ip6tables": true` in
  `/etc/docker/daemon.json`, con una rete del compose IPv6), così Caddy vede l'IP reale.

La verifica sta in B4a (task T9 della spec B4): nel log dell'app il 429 riporta la chiave del
client, che deve essere l'IP pubblico di chi ha fatto i tentativi e non un indirizzo 172.x.

### 2.4 `.env` e certificati

```bash
cd src/main/docker/prod
cp .env.example .env && chmod 600 .env
# sostituire i segnaposto (APP_IMAGE, SITE_ADDRESS, ACME_EMAIL) e generare i tre segreti, vuoti
# nel modello, con i comandi indicati nei commenti di .env.example:
#   openssl rand -hex 32                      (POSTGRES_PASSWORD)
#   openssl rand -base64 64 | tr -d '\n'      (JHIPSTER_SECURITY_AUTHENTICATION_JWT_BASE64_SECRET)
#   openssl rand -hex 16                      (INITIAL_ADMIN_PASSWORD, solo per il primo avvio: §1.5)
# accesso con Google, facoltativo: credenziali ed EXTERNAL_LOGIN_SIGN_UP, da scegliere insieme (§1.9)
```

- `.env` resta solo sulla VM, è escluso da git (`.gitignore`) e non va copiato altrove.
  `compose.yml` si rifiuta di partire se manca un valore obbligatorio, e nomina la variabile. Fa eccezione
  `INITIAL_ADMIN_PASSWORD`, che dopo il primo avvio si toglie: se manca quando serve, a non partire è l'app.
- Il sottodominio va puntato all'IP pubblico della VM con un record **A** (vedi l'avvertenza
  IPv6 in §2.3).
- **CA di staging** (`ACME_CA` di default in `.env.example`) per tutte le prove: il certificato
  non è riconosciuto dai browser, lo smoke test si lancia con `--insecure`.
- **CA di produzione** per la verifica finale: cambiare `ACME_CA` in `.env`, poi
  `docker compose up -d --force-recreate caddy`. I certificati stanno nel volume `caddy-data`.
- Caddy gestisce da solo emissione, rinnovo e redirect HTTP → HTTPS. Imposta `X-Forwarded-For`
  con l'IP reale del client e **ignora** quello ricevuto (nessun `trusted_proxies`: non va
  aggiunto). L'app si fida di Caddy perché arriva da una rete Docker privata, già nei proxy fidati
  di default di Tomcat. Anche `X-Forwarded-Host` e `X-Forwarded-Proto` li scrive Caddy: da lì l'app ricava
  l'indirizzo di ritorno dell'accesso con Google (§1.9).

### 2.5 Avvio

```bash
cd src/main/docker/prod
docker compose pull
docker compose up -d
docker compose ps        # app e postgresql "healthy"
```

- Solo `caddy` pubblica porte (80, 443); `app` e `postgresql` sono sulla rete interna del
  compose. Postgres ha password obbligatoria e volume persistente `postgresql-data`.
- Healthcheck dell'app su `/management/health`; Caddy parte quando l'app è healthy.

### 2.6 Primo avvio

Con `INITIAL_ADMIN_PASSWORD` in `.env` (§2.4) si avvia come in §2.5 e si segue §1.5: le credenziali predefinite non
sono mai raggiungibili. Poi `smoke-test.sh https://<sottodominio> --default-accounts` (con `--insecure` se si usa ancora
la CA di staging).

**Facoltativo, primo avvio non esposto** (D6), per cambiare la password iniziale prima di aprire il sito:

1. Con 80 e 443 ancora chiuse nella security list, avviare il compose (§2.5). Caddy non riesce
   ancora a ottenere il certificato e riprova da solo: è atteso.
2. Sulla VM, indirizzo del container `app` sulla rete interna:
   `docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' basewebapp-prod-app-1`.
3. Dalla propria macchina, tunnel SSH verso quell'indirizzo:
   `ssh -L 8080:<ip-container-app>:8080 <utente>@<ip-vm>`, poi `http://localhost:8080` e passi 3 e 4 di §1.5.
   Il traffico è cifrato dal tunnel SSH; l'app non è esposta.
4. Aprire 80 e 443 nella security list; Caddy ottiene il certificato al tentativo successivo.

### 2.7 Backup e ripristino

Backup logico con `pg_dump` in formato custom, dal container `postgresql`:

```bash
cd src/main/docker/prod
mkdir -p -m 700 ~/backup
(umask 077 && docker compose exec -T postgresql pg_dump -U baseWebApp -d baseWebApp -Fc > ~/backup/basewebapp-$(date +%F).dump)
```

Il dump si scrive **fuori** dal repository (`~/backup`, permessi `600` grazie a `umask 077`); in
più `*.dump` è in `.gitignore`, come rete di sicurezza.

- Il dump contiene dati personali e hash delle password: va trattato come un segreto e copiato
  **fuori** dalla VM (la VM può essere recuperata dal provider).
- Da fare almeno prima di ogni rilascio che porta changeset di Liquibase.

Ripristino in un database di prova (verifica del backup, AC15):

```bash
docker compose exec -T postgresql createdb -U baseWebApp restore_test
docker compose exec -T postgresql pg_restore -U baseWebApp -d restore_test --no-owner < ~/backup/basewebapp-AAAA-MM-GG.dump
docker compose exec -T postgresql psql -U baseWebApp -d restore_test -c 'select count(*) from jhi_user'
docker compose exec -T postgresql dropdb -U baseWebApp restore_test
```

Ripristino reale: fermare l'app (`docker compose stop app`), ricreare il database `baseWebApp`
vuoto, `pg_restore` come sopra su `baseWebApp`, poi `docker compose start app`.

---

## 3. Percorso cloud — Google Cloud Run + Neon

> **Verificato solo in CI** (scenario cloud di `image.yml`: container `app` da solo, Postgres con
> TLS, `sslmode=require`). La verifica su istanza reale, e i valori marcati "da verificare", sono
> lo step **B4a** (D8). I comandi sono controllati sull'help di Google Cloud SDK 570.0.0, non
> eseguiti.

### 3.1 Free tier (letto il 2026-12-05)

- **Cloud Run** (pagina "Cloud Run pricing"), servizi con fatturazione **a richiesta** (CPU solo
  durante le richieste, il default): ogni mese, per account di fatturazione, i primi 180.000
  vCPU-secondi, 360.000 GiB-secondi e 2 milioni di richieste sono gratuiti (prezzi di
  `us-central1`). Con 1 GiB e 1 vCPU sono circa 50 ore di istanza attiva al mese: lo
  scale-to-zero è indispensabile.
- **Neon** (documentazione dei piani, repository pubblico del sito Neon): piano Free con 100
  CU-ore e 1 GB di storage per progetto, compute che si sospende dopo 5 minuti di inattività. La
  carta non è richiesta per il Free (da verificare).
- **Secret Manager** e **Artifact Registry**: quote gratuite da verificare in B4a.

### 3.2 Progetto e avviso di budget

1. Account Google Cloud con fatturazione (carta), progetto dedicato.
2. Avviso di budget a una soglia bassa, es.:

   ```bash
   gcloud billing budgets create --billing-account=<ID> --display-name=basewebapp \
     --budget-amount=5EUR --threshold-rule=percent=0.5 --threshold-rule=percent=1.0 \
     --filter-projects=projects/<PROJECT_ID>
   ```

   **L'avviso notifica e basta: non blocca la spesa.** I limiti veri sono `--max-instances=1` e
   `--min-instances=0` (§3.5).

### 3.3 Neon: endpoint diretto e TLS

- Usare l'endpoint **diretto** (hostname **senza** `-pooler`). Neon indica il pooler (PgBouncer in
  modalità _transaction_) per la maggior parte delle app, ma il diretto per migrazioni dello schema
  e lavoro che richiede una sessione continua: Liquibase gira all'avvio sulla stessa datasource.
  Con una sola istanza e un pool piccolo le connessioni dirette bastano.
- URL JDBC con verifica completa del certificato tramite il truststore della JVM:

  ```
  jdbc:postgresql://<host-diretto>/<db>?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory
  ```

  `DefaultJavaSSLFactory` (presente nel driver pgjdbc 42.7) usa i certificati radice della JRE
  invece di `~/.postgresql/root.crt`. Da verificare in B4a; ripiego documentato:
  `sslmode=require` (cifrato, senza verifica del certificato: è la modalità provata in CI).

- Pool piccolo: `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=5`.
- Username nell'URL o in `SPRING_DATASOURCE_USERNAME`; la password **solo** in Secret Manager.

### 3.4 Segreti e origine dell'immagine

- **Secret Manager** per JWT, password del DB e prima password di `admin` (§1.5), esposti al servizio come variabili d'ambiente:

  ```bash
  openssl rand -base64 64 | tr -d '\n' | gcloud secrets create basewebapp-jwt --data-file=-
  read -rs -p 'Password di Neon: ' DB_PASSWORD && echo
  printf '%s' "$DB_PASSWORD" | gcloud secrets create basewebapp-db-password --data-file=- && unset DB_PASSWORD
  openssl rand -hex 16 | tr -d '\n' | gcloud secrets create basewebapp-initial-admin --data-file=-
  gcloud secrets add-iam-policy-binding basewebapp-jwt \
    --member='serviceAccount:<service-account-del-servizio>' --role='roles/secretmanager.secretAccessor'
  # idem per basewebapp-db-password e basewebapp-initial-admin
  ```

  _Scartato_: variabili in chiaro nella configurazione del servizio, visibili a chiunque possa
  leggerlo. `read -rs` chiede la password senza mostrarla e senza lasciarla nella cronologia della
  shell; `printf` è un builtin di bash, quindi il valore non compare tra gli argomenti dei processi.

- **Origine dell'immagine**: Cloud Run fa pull da Artifact Registry (il pull diretto da GHCR
  risulta non supportato, da verificare). Percorso proposto: repository **remoto** di Artifact
  Registry che fa da proxy a GHCR (upstream personalizzato, supportato da
  `--remote-docker-repo=<uri>` secondo l'help di `gcloud`; costo nel free tier da verificare):

  ```bash
  gcloud artifacts repositories create ghcr --repository-format=docker --location=<REGION> \
    --mode=remote-repository --remote-docker-repo=https://ghcr.io \
    --remote-repo-config-desc="Proxy di GHCR per basewebapp"
  # immagine (forma del percorso da verificare in B4a):
  #   <REGION>-docker.pkg.dev/<PROJECT_ID>/ghcr/<owner>/basewebapp:sha-<7>
  ```

  _Scartato_: push da GitHub Actions ad Artifact Registry, perché richiederebbe credenziali GCP in
  GitHub per un rilascio che resta manuale (D4). Se il repository remoto non è disponibile o non è
  gratuito, il ripiego si decide in B4a con l'utente.

### 3.5 Deploy

```bash
gcloud run deploy basewebapp \
  --image=<REGION>-docker.pkg.dev/<PROJECT_ID>/ghcr/<owner>/basewebapp:sha-<7> \
  --region=<REGION> \
  --port=8080 --memory=1Gi --cpu=1 \
  --max-instances=1 --min-instances=0 \
  --startup-probe=httpGet.path=/management/health/liveness,httpGet.port=8080,periodSeconds=5,failureThreshold=24,timeoutSeconds=3 \
  --set-env-vars=SPRING_PROFILES_ACTIVE=prod,SPRING_DATASOURCE_URL='<url-jdbc-di-3.3>',SPRING_DATASOURCE_USERNAME=<utente>,SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=5,JAVA_OPTS='-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError' \
  --set-secrets=JHIPSTER_SECURITY_AUTHENTICATION_JWT_BASE64_SECRET=basewebapp-jwt:latest,SPRING_DATASOURCE_PASSWORD=basewebapp-db-password:latest,INITIAL_ADMIN_PASSWORD=basewebapp-initial-admin:latest \
  --no-allow-unauthenticated
```

- `INITIAL_ADMIN_PASSWORD` serve solo al primo deploy: nei successivi si omette (§3.6).
- `--max-instances=1`: tiene coerenti rate limit in memoria, cache Ehcache locale e lock di
  Liquibase, e limita la spesa. `--min-instances=0`: scale-to-zero.
- `--memory=1Gi`: motivata dalle misure di §1.8.
- Startup probe HTTP sul liveness, con margine (fino a 2 minuti) per avvio della JVM, risveglio di
  Neon e Liquibase. `--cpu-boost` (CPU extra all'avvio) è attivo di default sui servizi nuovi
  secondo l'help di `gcloud`; costo nel free tier da verificare.
- Accesso con Google, facoltativo: `GOOGLE_LOGIN_CLIENT_ID` ed `EXTERNAL_LOGIN_SIGN_UP` fra le variabili,
  `GOOGLE_LOGIN_CLIENT_SECRET` fra i segreti (§1.9).
- Il carattere `,` separa le variabili in `--set-env-vars`: un valore che contiene virgole (es.
  `CORS_ALLOWED_ORIGINS`) richiede la sintassi di escape dei delimitatori di `gcloud`
  (`gcloud topic escaping`).
- `JHIPSTER_MAIL_BASE_URL` si conosce solo dopo il primo deploy (URL `run.app`): si aggiunge con
  `gcloud run services update basewebapp --region=<REGION> --update-env-vars=JHIPSTER_MAIL_BASE_URL=https://<servizio>.run.app`,
  che non tocca le altre variabili. Da lì in poi i rilasci seguono §1.3.

### 3.6 Primo avvio (D6)

1. Primo deploy con `--no-allow-unauthenticated`: il servizio risponde solo a richieste
   autenticate con IAM. Con `INITIAL_ADMIN_PASSWORD` non è più indispensabile, ma non costa nulla.
2. Proxy locale autenticato: `gcloud run services proxy basewebapp --region=<REGION> --port=8080`,
   poi `http://localhost:8080` e passo 3 di §1.5. La password iniziale si legge con
   `gcloud secrets versions access latest --secret=basewebapp-initial-admin`.
3. Togliere la password iniziale, prima dal servizio e poi da Secret Manager:

   ```bash
   gcloud run services update basewebapp --region=<REGION> --remove-secrets=INITIAL_ADMIN_PASSWORD
   gcloud secrets delete basewebapp-initial-admin
   ```

4. Accesso pubblico, concedendo il ruolo di invoker a tutti:
   `gcloud run services add-iam-policy-binding basewebapp --region=<REGION> --member=allUsers
--role=roles/run.invoker` (oppure un nuovo deploy con `--allow-unauthenticated`). Un vincolo
   dell'organizzazione sulla condivisione per dominio può impedirlo: da verificare in B4a.
5. `smoke-test.sh https://<servizio>.run.app --no-http-redirect --default-accounts`.

**Impostare di nuovo la password iniziale**, per aggiornare un'app che ha ancora `admin`/`admin` o per il recupero (§1.5):
il passo 3 ha cancellato il segreto, quindi si ricrea con il suo permesso.

```bash
openssl rand -hex 16 | tr -d '\n' | gcloud secrets create basewebapp-initial-admin --data-file=-
gcloud secrets add-iam-policy-binding basewebapp-initial-admin \
  --member='serviceAccount:<service-account-del-servizio>' --role='roles/secretmanager.secretAccessor'
# recupero: ora la query di §1.5, poi subito il comando seguente
gcloud run services update basewebapp --region=<REGION> \
  --update-secrets=INITIAL_ADMIN_PASSWORD=basewebapp-initial-admin:latest
```

Per un aggiornamento si aggiunge `--image=<…:sha-…>` all'ultimo comando: immagine e variabile arrivano nella stessa
revisione. Poi si leggono, cambiano e tolgono password e segreto come nei passi 2 e 3.

### 3.7 Limiti del target cloud

- **Avvio a freddo**: con `--min-instances=0` ogni risveglio riavvia la JVM, esegue Liquibase e
  riapre le connessioni; anche Neon si sospende (dopo 5 minuti), e i tempi si sommano. In CI l'avvio
  fino a health UP è misurato (§1.8); la prima risposta dopo uno scale-to-zero si misura in B4a.
- **Stato del rate limit**: in memoria, si perde a ogni scale-to-zero e a ogni nuova revisione.
- **Revisioni sovrapposte**: durante il rilascio di una revisione, vecchia e nuova istanza possono
  coesistere per poco tempo (soglia del rate limit temporaneamente doppia). Senza
  `--max-instances=1` la soglia si moltiplica per il numero di istanze (`sicurezza.md` §4.1,
  limite 1): non è una configurazione supportata.
- **CPU fuori dalle richieste**: con la fatturazione a richiesta la CPU è assegnata solo durante le
  richieste; i job `@Scheduled` di JHipster (es. pulizia degli utenti non attivati) non girano in
  modo affidabile.
- **Proxy fidati**: il front end di Google termina TLS e imposta `X-Forwarded-For` e
  `X-Forwarded-Proto`. Con quale indirizzo arriva la connessione al container, e in che forma arriva
  `X-Forwarded-For`, si **misura** in B4a. Se l'indirizzo del peer non è tra i proxy fidati di
  default di Tomcat, va impostato `SERVER_TOMCAT_REMOTEIP_INTERNAL_PROXIES` (o
  `SERVER_TOMCAT_REMOTEIP_TRUSTED_PROXIES`): altrimenti tutti i client condividono una chiave del
  rate limit, oppure l'app non vede HTTPS e non invia HSTS. Lo smoke test rileva entrambi i casi.
