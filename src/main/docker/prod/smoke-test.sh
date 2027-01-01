#!/usr/bin/env bash
# Smoke test di un'istanza di produzione (B4), lo stesso per il target server e per il target cloud.
# Guida: docs/deploy.md, sezione "Smoke test".
#
#   smoke-test.sh <url-base> [--insecure] [--no-http-redirect] [--default-accounts]
#                            [--max-attempts N] [--csp-file <application-prod.yml>]
#
#   <url-base>           es. https://app.example.org (senza / finale)
#   --insecure           non verifica il certificato TLS (CA interna di Caddy o CA di staging)
#   --no-http-redirect   salta il controllo del redirect HTTP -> HTTPS (es. *.run.app)
#   --default-accounts   verifica che admin/admin e user/user NON entrino
#   --max-attempts N     soglia del rate limit del login, 1-250 (default 5, come l'applicazione)
#   --csp-file <file>    da dove leggere la CSP attesa (default: application-prod.yml del repository)
#
# Una riga per controllo; si ferma al primo fallimento con exit code 1 (2 per errori d'uso).
# Effetto collaterale voluto: alla fine il client che lo esegue è bloccato dal rate limit del login
# per la durata della finestra (default 5 minuti). Nessuna credenziale reale: i login falliti usano
# un utente inesistente e una password casuale, e le password non vengono mai stampate.
set -euo pipefail

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

usage() {
    sed -n '5,13p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//' >&2
    exit 2
}

base_url=''
insecure=false
check_redirect=true
check_default_accounts=false
max_attempts=5
csp_file="$script_dir/../../resources/config/application-prod.yml"

while [ $# -gt 0 ]; do
    case "$1" in
        --insecure) insecure=true ;;
        --no-http-redirect) check_redirect=false ;;
        --default-accounts) check_default_accounts=true ;;
        --max-attempts)
            [ $# -ge 2 ] || usage
            max_attempts="$2"
            shift
            ;;
        --csp-file)
            [ $# -ge 2 ] || usage
            csp_file="$2"
            shift
            ;;
        -h | --help) usage ;;
        -*)
            echo "opzione sconosciuta: $1" >&2
            usage
            ;;
        *)
            [ -z "$base_url" ] || usage
            base_url="${1%/}"
            ;;
    esac
    shift
done

[ -n "$base_url" ] || usage
[[ "$base_url" =~ ^https?://[^/]+$ ]] || {
    echo "url-base non valido (atteso schema://host[:porta], senza percorso): $base_url" >&2
    exit 2
}
# Tetto a 250: ogni tentativo usa un X-Forwarded-For 203.0.113.<n> diverso, e <n> non può superare 254.
[[ "$max_attempts" =~ ^[1-9][0-9]{0,2}$ ]] && [ "$max_attempts" -le 250 ] || {
    echo "--max-attempts deve essere un intero tra 1 e 250: $max_attempts" >&2
    exit 2
}

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

checks=0
ok() {
    checks=$((checks + 1))
    printf 'OK    %s\n' "$1"
}
fail() {
    printf 'FAIL  %s\n' "$1"
    exit 1
}

curl_opts=(-sS --max-time 20 -o "$tmp/body" -D "$tmp/headers" -w '%{http_code}')
if $insecure; then
    curl_opts+=(-k)
fi

# request <metodo> <url> [argomenti curl...]: imposta $status; header e corpo in $tmp.
request() {
    local method="$1" url="$2"
    shift 2
    : >"$tmp/headers"
    : >"$tmp/body"
    status="$(curl "${curl_opts[@]}" -X "$method" "$@" "$url")" || fail "$method $url: richiesta non riuscita (curl)"
}

# header <nome>: valore dell'header (ultima occorrenza), senza CR finale; vuoto se assente.
header() {
    awk -v name="$(printf '%s' "$1" | tr '[:upper:]' '[:lower:]')" '
        { sub(/\r$/, "") }
        index($0, ":") {
            key = tolower(substr($0, 1, index($0, ":") - 1))
            if (key == name) { value = substr($0, index($0, ":") + 1); sub(/^[ \t]+/, "", value); found = value }
        }
        END { printf "%s", found }
    ' "$tmp/headers"
}

# has_inline_script: vero se il corpo dell'ultima risposta contiene un <script> senza src, anche scritto su
# più righe. I blocchi di dati JSON (application/ld+json dei dati strutturati, application/json) non contano:
# il browser non li esegue e la CSP non li blocca.
has_inline_script() {
    local script_tags data_block
    data_block="[[:space:]]type=[\"']?application/(ld\\+)?json[\"']?[[:space:]>]"
    script_tags="$(tr '\r\n' '  ' <"$tmp/body" | grep -Eio '<script([[:space:]][^>]*)?>' | grep -Eiv "$data_block" || true)"
    [ -n "$script_tags" ] && grep -Eivq '[[:space:]]src=' <<<"$script_tags"
}

# CSP attesa: letta da application-prod.yml, non duplicata qui.
[ -f "$csp_file" ] || {
    echo "file della CSP non trovato: $csp_file (usare --csp-file)" >&2
    exit 2
}
expected_csp="$(sed -n 's/^[[:space:]]*content-security-policy:[[:space:]]*"\(.*\)"[[:space:]]*$/\1/p' "$csp_file" | head -n 1)"
[ -n "$expected_csp" ] || {
    echo "content-security-policy non trovata in $csp_file" >&2
    exit 2
}
expected_hsts='max-age=31536000 ; includeSubDomains'

echo "Smoke test di $base_url"

# 1. Header di sicurezza sulla pagina principale.
request GET "$base_url/"
[ "$status" = 200 ] || fail "GET / risponde 200 (ricevuto $status)"
ok "GET / risponde 200"
# B13: l'unico cookie dell'app nasce quando si avvia un accesso con un provider esterno.
[ -z "$(header set-cookie)" ] || fail "GET / senza cookie"
ok "GET / senza cookie"
csp="$(header content-security-policy)"
[ "$csp" = "$expected_csp" ] || fail "Content-Security-Policy uguale a quella di application-prod.yml (ricevuta: '${csp}')"
ok "Content-Security-Policy uguale a quella di application-prod.yml"
# La CSP (script-src 'self') blocca gli script inline: nella pagina non devono essercene, né fogli di
# stile che aspettano uno script inline per attivarsi (inlining del CSS critico di Angular, B4).
if has_inline_script; then
    fail "index.html senza script inline (bloccati dalla CSP)"
fi
if grep -Eiq '<link[^>]*media="print"[^>]*>' "$tmp/body"; then
    fail "index.html senza fogli di stile con media=\"print\" (il CSS principale non verrebbe applicato)"
fi
ok "index.html senza script inline né CSS in attesa di uno script"
hsts="$(header strict-transport-security)"
[ "$hsts" = "$expected_hsts" ] || fail "Strict-Transport-Security = '$expected_hsts' (ricevuto: '${hsts}')"
ok "Strict-Transport-Security = '$expected_hsts' (senza preload)"
# Swagger UI è un asset di ogni build, prod compresa (B4d): anche lì nessuno script inline.
request GET "$base_url/swagger-ui/index.html"
[ "$status" = 200 ] || fail "GET /swagger-ui/index.html risponde 200 (ricevuto $status)"
if has_inline_script; then
    fail "swagger-ui/index.html senza script inline (bloccati dalla CSP)"
fi
ok "swagger-ui/index.html senza script inline"

# 2. Redirect HTTP -> HTTPS, sulla porta standard 80.
if $check_redirect; then
    [[ "$base_url" == https://* ]] || fail "redirect HTTP -> HTTPS: url-base deve essere https:// (o usare --no-http-redirect)"
    host="${base_url#https://}"
    host="${host%%:*}"
    request GET "http://$host/"
    location="$(header location)"
    [[ "$status" =~ ^30[1278]$ && "$location" == "https://$host"* ]] ||
        fail "http://$host/ reindirizza a https:// (ricevuto $status, Location '${location}')"
    ok "http://$host/ reindirizza a https:// ($status)"
fi

# 3. Health pubblico, senza dettagli.
request GET "$base_url/management/health"
[ "$status" = 200 ] || fail "/management/health risponde 200 (ricevuto $status)"
grep -q '"status":"UP"' "$tmp/body" || fail "/management/health riporta \"status\":\"UP\""
if grep -q -e '"components"' -e '"details"' "$tmp/body"; then
    fail "/management/health senza dettagli per un client anonimo"
fi
ok "/management/health 200, UP, senza dettagli"

# B4f: info pubblico (lo legge il frontend), ma senza commit, branch né dati di build.
request GET "$base_url/management/info"
[ "$status" = 200 ] || fail "/management/info risponde 200 (ricevuto $status)"
grep -q '"activeProfiles"' "$tmp/body" || fail "/management/info contiene \"activeProfiles\""
if grep -q -e '"git"' -e '"build"' "$tmp/body"; then
    fail "/management/info senza \"git\" né \"build\" per un client anonimo"
fi
ok "/management/info 200, con activeProfiles, senza git né build"

# 4. Endpoint di management e documentazione API non accessibili senza token.
request GET "$base_url/management/prometheus"
[ "$status" = 401 ] || fail "/management/prometheus senza token risponde 401 (ricevuto $status)"
ok "/management/prometheus senza token: 401"
# B4d: anche la discovery di /management, jhimetrics (esposto ad ADMIN) e loggers (non esposto di default).
for path in /management/env /v3/api-docs /management /management/jhimetrics /management/loggers; do
    request GET "$base_url$path"
    [[ "$status" =~ ^40[14]$ ]] || fail "$path senza token risponde 401 o 404 (ricevuto $status)"
    ok "$path senza token: $status"
done

# B13: accesso con provider esterni. I controlli valgono sia a funzione spenta ([]) sia accesa.
request GET "$base_url/api/v1/external-login/providers"
[ "$status" = 200 ] || fail "elenco dei provider esterni risponde 200 (ricevuto $status)"
providers="$(cat "$tmp/body")"
[[ "$providers" =~ ^\[(\{\"id\":\"[a-z]+\"\}(,\{\"id\":\"[a-z]+\"\})*)?\]$ ]] ||
    fail "elenco dei provider esterni con i soli identificatori (ricevuto: '${providers}')"
ok "elenco dei provider esterni leggibile: $providers"
request POST "$base_url/api/v1/external-login/smoke-test/start" -H 'Content-Type: application/json' --data-binary '{}'
[ "$status" = 404 ] || fail "avvio con un provider sconosciuto risponde 404 (ricevuto $status)"
[ -z "$(header set-cookie)" ] || fail "avvio con un provider sconosciuto senza cookie"
ok "avvio con un provider sconosciuto: 404, senza cookie"

# Login: POST /api/authenticate. Ogni esito non 2xx conta come tentativo fallito nel rate limit.
failures=0
login() {
    local username="$1" password="$2"
    shift 2
    # Corpo JSON scritto su file: la password non compare tra gli argomenti dei processi.
    printf '{"username":"%s","password":"%s","rememberMe":false}' "$username" "$password" >"$tmp/login.json"
    request POST "$base_url/api/authenticate" -H 'Content-Type: application/json' --data-binary "@$tmp/login.json" "$@"
    rm -f "$tmp/login.json"
}

# 5. (opzionale) Credenziali di default rifiutate.
if $check_default_accounts; then
    for account in admin user; do
        login "$account" "$account"
        [ "$status" = 401 ] || fail "login con le credenziali di default di '$account' rifiutato con 401 (ricevuto $status)"
        failures=$((failures + 1))
        ok "credenziali di default di '$account' rifiutate (401)"
    done
fi

# 6. Rate limit, con un X-Forwarded-For diverso e inventato a ogni tentativo (indirizzi di
# documentazione 203.0.113.0/24): se il proxy lo lasciasse passare, ogni tentativo avrebbe una chiave
# nuova e il 429 non arriverebbe mai.
fake_user="smoke-test-$(od -An -N4 -tx1 /dev/urandom | tr -d ' \n')"
fake_password="$(od -An -N16 -tx1 /dev/urandom | tr -d ' \n')"
attempt=0
while [ "$failures" -lt "$max_attempts" ]; do
    attempt=$((attempt + 1))
    login "$fake_user" "$fake_password" -H "X-Forwarded-For: 203.0.113.$attempt"
    if [ "$status" = 429 ]; then
        fail "tentativo fallito n. $((failures + 1)) risponde 401: ricevuto 429 prima della soglia (rate limit già attivo da un'esecuzione recente? attendere la finestra, default 5 minuti)"
    fi
    [ "$status" = 401 ] || fail "tentativo fallito n. $((failures + 1)) risponde 401 (ricevuto $status)"
    failures=$((failures + 1))
done
ok "$max_attempts tentativi falliti rispondono 401"

attempt=$((attempt + 1))
login "$fake_user" "$fake_password" -H "X-Forwarded-For: 203.0.113.$attempt"
[ "$status" = 429 ] || fail "tentativo n. $((max_attempts + 1)) con X-Forwarded-For inventato risponde 429 (ricevuto $status: X-Forwarded-For aggira il limite?)"
retry_after="$(header retry-after)"
[[ "$retry_after" =~ ^[1-9][0-9]*$ ]] || fail "il 429 ha Retry-After in secondi (ricevuto '${retry_after}')"
content_type="$(header content-type)"
[[ "$content_type" == application/problem+json* ]] || fail "il 429 ha corpo application/problem+json (ricevuto '${content_type}')"
ok "tentativo n. $((max_attempts + 1)): 429, Retry-After $retry_after s, application/problem+json"
ok "X-Forwarded-For inventati non aggirano il limite"

login "$fake_user" "$fake_password"
[ "$status" = 429 ] || fail "tentativo successivo senza X-Forwarded-For risponde 429 (ricevuto $status)"
ok "tentativo successivo senza X-Forwarded-For: 429"

echo "Smoke test superato: $checks controlli."
