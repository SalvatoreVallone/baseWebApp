#!/usr/bin/env bash
# Verifica completa di un consumer creato con create-app (B5, T9): AC8-AC11 della spec B5.
#
#   verifica-consumer.sh <cartella del consumer>
#
#   FASI="ac8 permessi ac9 ac11 ac10"   fasi da eseguire, in quest'ordine (default: tutte). AC10 per ultima:
#                                       importa le entità di esempio e modifica il consumer.
#
# - AC8  backend: checkstyle (nohttp e regole Java) e verify completo con Docker, test chiave presenti e verdi.
# - permessi  i test dei ruoli restano verdi in un'app con permessi e ruoli iniziali propri (B9b); la
#        configurazione di prova si cancella alla fine.
# - AC9  frontend: npm ci, lint, prettier, test, build di produzione, controllo i18n --rigoroso.
# - AC11 immagine Jib (-Pprod) e compose di produzione (Caddy + app + Postgres), smoke-test.sh e
#        titolo della pagina, come il job pr-scenarios di image.yml.
# - AC10 prima entità: JDL di esempio di docs/guida-entita-jdl.md §2, script che completa il codice
#        generato (tools/regole-java, B12) e regole Java, verify con i test generati;
#        poi, tolta l'annotazione da Invoice, JdlEntityAuthorityTest deve fallire nominando Invoice.
#
# Richiede Java 21, Node 24, Docker, jq, curl, openssl e, per AC11, almeno un commit nel consumer.
# Si ferma al primo fallimento (exit 1).
set -euo pipefail

if [ $# -ne 1 ] || [ ! -f "$1/.basewebapp.json" ]; then
    echo "uso: $0 <cartella di un consumer creato con create-app>" >&2
    exit 2
fi
consumer="$(cd "$1" && pwd)"
cd "$consumer"
fasi="${FASI:-ac8 permessi ac9 ac11 ac10}"

base_name="$(jq -r .baseName .basewebapp.json)"
package_name="$(jq -r .packageName .basewebapp.json)"
immagine="$(printf '%s' "$base_name" | tr '[:upper:]' '[:lower:]'):ci"
mvn_args=(-ntp -Dskip.installnodenpm -Dskip.npm)

passo() { printf '\n=== %s ===\n' "$*"; }
errore() {
    echo "ERRORE: $*" >&2
    exit 1
}

# Il test esiste nei report di surefire/failsafe ed è senza fallimenti né errori.
test_verde() {
    local report='' f suite
    for f in target/surefire-reports/TEST-*."$1".xml target/failsafe-reports/TEST-*."$1".xml; do
        if [ -f "$f" ]; then
            report="$f"
            break
        fi
    done
    [ -n "$report" ] || errore "$1: nessun report (test non eseguito)"
    suite="$(grep -o -m 1 '<testsuite [^>]*' "$report")"
    if [[ "$suite" != *'failures="0"'* || "$suite" != *'errors="0"'* ]]; then
        errore "$1: fallito ($report)"
    fi
    echo "ok $1 ($(grep -o 'tests="[0-9]*"' <<< "$suite"))"
}

riepilogo_test() {
    local dir
    for dir in target/surefire-reports target/failsafe-reports; do
        [ -d "$dir" ] || continue
        grep -h -o '<testsuite [^>]*' "$dir"/TEST-*.xml | awk -v dir="$dir" '
            match($0, /tests="[0-9]+"/) { t += substr($0, RSTART + 7, RLENGTH - 8) }
            match($0, /failures="[0-9]+"/) { f += substr($0, RSTART + 10, RLENGTH - 11) }
            match($0, /errors="[0-9]+"/) { e += substr($0, RSTART + 8, RLENGTH - 9) }
            END { printf "%s: %d test, %d fallimenti, %d errori\n", dir, t, f, e }'
    done
}

ac8() {
    passo "AC8 checkstyle (nohttp)"
    ./mvnw -ntp checkstyle:check
    passo "AC8 regole Java"
    ./mvnw -ntp checkstyle:check@regole-java
    passo "AC8 verify completo"
    ./mvnw "${mvn_args[@]}" verify
    riepilogo_test
    for t in TechnicalStructureTest SecurityRulesTest ApiAuthorizationMatrixIT ApiAuthorizationMatrixSelfTestIT JdlEntityAuthorityTest AiMlStarterIT; do
        test_verde "$t"
    done
}

# Cancella la configurazione di prova dei permessi (anche in caso di errore): non deve restare nel consumer.
prova_permessi="src/main/java/$(tr . / <<< "$package_name")/config/ProvaPermessiConfiguration.java"
togli_prova_permessi() {
    rm -f "$consumer/$prova_permessi"
}

permessi() {
    passo "Permessi e ruoli iniziali propri"
    trap togli_prova_permessi EXIT
    cat > "$prova_permessi" << EOF
package $package_name.config;

import $package_name.security.access.InitialRole;
import $package_name.security.access.PermissionContributor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class ProvaPermessiConfiguration {

    @Bean
    PermissionContributor provaPermissions() {
        return registry -> registry.area("test").permission("read").permission("write");
    }

    @Bean
    InitialRole provaStaff() {
        return InitialRole.of("staff", "Staff", "test.read", "test.write");
    }

    @Bean
    InitialRole provaCook() {
        return InitialRole.of("cook", "Cook", "test.read").withParent("staff");
    }
}
EOF
    ./mvnw "${mvn_args[@]}" -DskipUTs -Dcheckstyle.skip test-compile failsafe:integration-test failsafe:verify \
        -Dit.test=RoleResourceIT,InitialRolesIT,UserAccessIT,ManagedUserResourceIT,ApiAuthorizationMatrixIT
    togli_prova_permessi
    trap - EXIT
    for t in RoleResourceIT InitialRolesIT UserAccessIT ManagedUserResourceIT ApiAuthorizationMatrixIT; do
        test_verde "$t"
    done
}

ac9() {
    passo "AC9 controllo i18n --rigoroso"
    node .claude/skills/etichette-i18n/controlla-i18n.mjs --rigoroso
    passo "AC9 npm ci"
    npm ci
    passo "AC9 lint"
    npm run lint
    passo "AC9 prettier"
    npm run prettier:check
    passo "AC9 test"
    npm test
    passo "AC9 build di produzione"
    npm run webapp:build:prod
}

# Arresta il compose di produzione e cancella i segreti di prova (anche in caso di errore).
arresta_compose() {
    (cd "$consumer/src/main/docker/prod" && docker compose down -v > /dev/null 2>&1) || true
    rm -f "$consumer/src/main/docker/prod/.env"
}

ac11() {
    local prod="src/main/docker/prod"
    # Il profilo prod legge il commit con git-commit-id: il consumer va prima committato
    # (docs/create-app.md §4; nel workflow create-app.yml lo fa un passo con un'identità di prova).
    git rev-parse -q --verify HEAD > /dev/null || errore "AC11 richiede almeno un commit nel consumer (primo commit di docs/create-app.md §4)"
    passo "AC11 immagine $immagine (Jib, -Pprod)"
    ./mvnw -ntp -Pprod -DskipTests package jib:dockerBuild -Djib.to.image="$immagine" -Djib.from.platforms=linux/amd64
    passo "AC11 compose di produzione"
    (
        umask 077
        {
            echo "APP_IMAGE=$immagine"
            echo "SITE_ADDRESS=localhost"
            echo "ACME_CA=https://acme-staging-v02.api.letsencrypt.org/directory"
            echo "ACME_EMAIL=ci@example.org"
            echo "POSTGRES_PASSWORD=$(openssl rand -hex 32)"
            echo "JHIPSTER_SECURITY_AUTHENTICATION_JWT_BASE64_SECRET=$(openssl rand -base64 64 | tr -d '\n')"
            echo "INITIAL_ADMIN_PASSWORD=$(openssl rand -hex 16)"
        } > "$prod/.env"
    )
    trap arresta_compose EXIT
    if ! (cd "$prod" && docker compose up -d --wait); then
        (cd "$prod" && docker compose logs --tail 200) || true
        errore "compose non avviato"
    fi
    # Caddy è healthy prima di servire il certificato della sua CA interna: si attende l'app dietro Caddy.
    local i
    for i in $(seq 1 60); do
        [[ "$(curl -sfk https://localhost/management/health 2> /dev/null || true)" == *'"status":"UP"'* ]] && break
        sleep 1
    done
    [[ "$(curl -sfk https://localhost/management/health || true)" == *'"status":"UP"'* ]] || errore "l'app non risponde dietro Caddy dopo ${i} s"
    passo "AC11 smoke test"
    bash "$prod/smoke-test.sh" https://localhost --insecure --default-accounts
    passo "AC11 titolo della pagina"
    local titolo
    titolo="$(curl -sfk https://localhost/ | grep -o '<title>[^<]*</title>' | head -n 1)"
    [ "$titolo" = "<title>$base_name</title>" ] || errore "titolo inatteso: $titolo"
    echo "ok $titolo"
    arresta_compose
    trap - EXIT
}

ac10() {
    passo "AC10 entità di esempio di docs/guida-entita-jdl.md §2"
    awk '/^## 2\./ { in2 = 1 } /^## 3\./ { in2 = 0 } in2 && /^```jdl$/ { on = 1; next } on && /^```$/ { exit } on { print }' \
        docs/guida-entita-jdl.md > entities.jdl
    grep -q 'entity Invoice' entities.jdl || errore "JDL di esempio non trovato in docs/guida-entita-jdl.md §2"
    grep -c '@EntityAuthority(ROLE_ADMIN)' entities.jdl
    [ -x node_modules/.bin/jhipster ] || npm ci
    npx --no-install jhipster jdl entities.jdl --force --skip-install --no-insight
    # Gli endpoint generati sono admin-only: la matrice non deve dichiarare eccezioni per loro.
    if grep -rq 'customers\|invoices' src/test/java --include='ApiAuthorizationMatrixIT.java'; then
        errore "ApiAuthorizationMatrixIT dichiara eccezioni per le entità generate"
    fi
    grep -rq '"/api/customers"\|/customers' src/main/java --include='CustomerResource.java' || errore "CustomerResource non generato"
    passo "AC10 codice generato completato (docs/guida-entita-jdl.md §3) e regole Java"
    node tools/regole-java/completa-generato.mjs > "$consumer/target/completati.txt"
    [ -s "$consumer/target/completati.txt" ] || errore "completa-generato.mjs non ha cambiato nessun file"
    xargs npx --no-install prettier --write < "$consumer/target/completati.txt"
    ./mvnw -ntp checkstyle:check@regole-java
    passo "AC10 verify con le entità"
    ./mvnw "${mvn_args[@]}" verify
    riepilogo_test
    for t in CustomerResourceIT InvoiceResourceIT SecurityRulesTest ApiAuthorizationMatrixIT JdlEntityAuthorityTest; do
        test_verde "$t"
    done
    passo "AC10 senza @EntityAuthority su Invoice, JdlEntityAuthorityTest deve fallire"
    cp .jhipster/Invoice.json "$consumer/target/Invoice.json.orig"
    jq 'del(.annotations.entityAuthority)' "$consumer/target/Invoice.json.orig" > .jhipster/Invoice.json
    local log="$consumer/target/jdl-senza-annotazione.log"
    if ./mvnw "${mvn_args[@]}" test -Dtest=JdlEntityAuthorityTest -Dsurefire.failIfNoSpecifiedTests=false > "$log" 2>&1; then
        cp "$consumer/target/Invoice.json.orig" .jhipster/Invoice.json
        errore "JdlEntityAuthorityTest verde senza l'annotazione"
    fi
    cp "$consumer/target/Invoice.json.orig" .jhipster/Invoice.json
    grep -q 'Invoice' target/surefire-reports/*JdlEntityAuthorityTest.txt || errore "il fallimento non nomina Invoice"
    grep -m 1 'Invoice' target/surefire-reports/*JdlEntityAuthorityTest.txt | cut -c1-200
    echo "ok JdlEntityAuthorityTest fallisce nominando Invoice"
}

for fase in $fasi; do
    case "$fase" in
        ac8 | permessi | ac9 | ac10 | ac11) "$fase" ;;
        *) errore "fase sconosciuta: $fase" ;;
    esac
done
printf '\nVerifica di %s (%s) completata: %s\n' "$base_name" "$package_name" "$fasi"
