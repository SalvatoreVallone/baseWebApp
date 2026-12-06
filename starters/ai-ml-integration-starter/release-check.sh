#!/usr/bin/env bash
# Controlli prima della pubblicazione dello starter su Maven Central (B4b, R4).
# Si esegue nel workflow starter-release.yml PRIMA della firma e del deploy, e in locale per prova.
#
# Uso: release-check.sh <tag> <versione-del-pom> <sha-del-commit>
#   es.: release-check.sh starter-v0.1.0 0.1.0 "$(git rev-parse HEAD)"
#
# Fallisce, con un messaggio che nomina il controllo, se:
#   (a) tag        il tag non è `starter-v` + la versione del pom;
#   (b) semver     la versione non è una release SemVer X.Y.Z (per esempio finisce in -SNAPSHOT);
#   (c) main       il commit non è raggiungibile da origin/main (serve la storia completa);
#   (d) central    la versione è già pubblicata: HEAD sul pom in Maven Central, 200 = già pubblicata,
#                  404 = si procede, qualunque altra risposta = errore.
#
# Variabili d'ambiente (sovrascrivibili per le prove):
#   CENTRAL_BASE_URL  base del repository   (default https://repo1.maven.org/maven2)
#   GROUP_ID          groupId dello starter  (default io.github.salvatorevallone.basewebapp)
#   ARTIFACT_ID       artifactId             (default ai-ml-integration-starter)
#   MAIN_REF          ref del branch di main (default origin/main)
set -euo pipefail

CENTRAL_BASE_URL="${CENTRAL_BASE_URL:-https://repo1.maven.org/maven2}"
GROUP_ID="${GROUP_ID:-io.github.salvatorevallone.basewebapp}"
ARTIFACT_ID="${ARTIFACT_ID:-ai-ml-integration-starter}"
MAIN_REF="${MAIN_REF:-origin/main}"

fail() {
  echo "::error::release-check [$1]: $2" >&2
  exit 1
}

if [[ $# -ne 3 ]]; then
  echo "Uso: $0 <tag> <versione-del-pom> <sha-del-commit>" >&2
  exit 2
fi

tag="$1"
version="$2"
sha="$3"

# (a) Il tag deve coincidere con la versione scritta nel pom (D4).
[[ "$tag" == "starter-v$version" ]] || fail tag "il tag '$tag' non corrisponde alla versione del pom '$version' (atteso 'starter-v$version')"
echo "ok [tag] $tag = starter-v$version"

# (b) Solo release SemVer X.Y.Z: niente -SNAPSHOT né altri suffissi.
[[ "$version" =~ ^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]] || fail semver "la versione '$version' non è una release SemVer X.Y.Z (es. -SNAPSHOT non si pubblica)"
echo "ok [semver] $version"

# (c) Il commit deve appartenere a main: si pubblica solo codice già revisionato e mergiato.
git rev-parse --verify --quiet "$MAIN_REF^{commit}" > /dev/null || fail main "il ref '$MAIN_REF' non esiste (serve il checkout con la storia completa)"
git merge-base --is-ancestor "$sha" "$MAIN_REF" 2> /dev/null || fail main "il commit $sha non è raggiungibile da $MAIN_REF"
echo "ok [main] $sha appartiene a $MAIN_REF"

# (d) La versione non deve essere già su Central: una pubblicazione è irreversibile.
pom_url="$CENTRAL_BASE_URL/${GROUP_ID//.//}/$ARTIFACT_ID/$version/$ARTIFACT_ID-$version.pom"
status="$(curl -sS -o /dev/null -I -w '%{http_code}' --retry 3 --max-time 30 "$pom_url")" || fail central "richiesta a $pom_url non riuscita"
case "$status" in
  404) echo "ok [central] $GROUP_ID:$ARTIFACT_ID:$version non ancora pubblicata" ;;
  200) fail central "$GROUP_ID:$ARTIFACT_ID:$version è già pubblicata ($pom_url)" ;;
  *) fail central "risposta HTTP inattesa $status da $pom_url" ;;
esac
