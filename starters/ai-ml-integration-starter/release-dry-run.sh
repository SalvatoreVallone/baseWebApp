#!/usr/bin/env bash
# Prova a secco della release dello starter (B4b, R6). Nessun segreto, nessun caricamento.
#
# 1. genera una chiave GPG EFFIMERA in una GNUPGHOME temporanea (cancellata all'uscita);
# 2. costruisce con `-Prelease deploy` il bundle per il Central Portal, firmato, senza caricarlo
#    (`central.skipUpload` resta al default `true` del profilo);
# 3. controlla il bundle: pom, jar, sources e javadoc, ognuno con .asc, .md5 e .sha1; firme e
#    checksum validi; nel pom licenza, scm e sviluppatore di questo progetto, nessuna email e nessun
#    riferimento a spring-projects/spring-boot (R-1);
# 4. con un argomento, estrae il bundle in quella cartella, che diventa un repository Maven su file
#    con ESATTAMENTE gli artefatti che si pubblicherebbero (lo usa consumer-check).
#
# Uso (dalla radice del repo o da qualunque cartella):
#   starters/ai-ml-integration-starter/release-dry-run.sh [<cartella-repository-su-file>]
# Con GITHUB_STEP_SUMMARY definita, scrive il contenuto del bundle nel riepilogo del job.
set -euo pipefail

starter_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo_root="$(cd "$starter_dir/../.." && pwd)"
file_repo="${1:-}"

fail() {
  echo "::error::release-dry-run: $1" >&2
  exit 1
}

GNUPGHOME="$(mktemp -d)"
export GNUPGHOME
cleanup() {
  gpgconf --kill gpg-agent 2> /dev/null || true
  rm -rf "$GNUPGHOME"
}
trap cleanup EXIT

# Chiave effimera con passphrase: si prova lo stesso percorso della release, in cui il plugin legge
# la passphrase dalla variabile d'ambiente MAVEN_GPG_PASSPHRASE.
MAVEN_GPG_PASSPHRASE="$(od -An -N16 -tx1 /dev/urandom | tr -d ' \n')"
export MAVEN_GPG_PASSPHRASE
if [[ -n "${GITHUB_ACTIONS:-}" ]]; then
  echo "::add-mask::$MAVEN_GPG_PASSPHRASE"
fi
gpg --batch --quiet --pinentry-mode loopback --passphrase-fd 0 \
  --quick-generate-key 'baseWebApp release dry-run <dry-run@example.invalid>' ed25519 sign 1d <<< "$MAVEN_GPG_PASSPHRASE"

"$repo_root/mvnw" -ntp -B -f "$starter_dir/pom.xml" -Prelease deploy

bundle="$starter_dir/target/central-publishing/central-bundle.zip"
[[ -f "$bundle" ]] || fail "bundle non trovato in $bundle"

version="$("$repo_root/mvnw" -ntp -q -f "$starter_dir/pom.xml" help:evaluate -Dexpression=project.version -DforceStdout)"
group_path="$("$repo_root/mvnw" -ntp -q -f "$starter_dir/pom.xml" help:evaluate -Dexpression=project.groupId -DforceStdout)"
group_path="${group_path//.//}"
artifact="ai-ml-integration-starter"

work="$(mktemp -d)"
trap 'cleanup; rm -rf "$work"' EXIT
unzip -q "$bundle" -d "$work"
dir="$work/$group_path/$artifact/$version"
[[ -d "$dir" ]] || fail "nel bundle manca la cartella $group_path/$artifact/$version"

# Contenuto, checksum e firme.
for file in "$artifact-$version.pom" "$artifact-$version.jar" "$artifact-$version-sources.jar" "$artifact-$version-javadoc.jar"; do
  for ext in "" .asc .md5 .sha1; do
    [[ -f "$dir/$file$ext" ]] || fail "nel bundle manca $file$ext"
  done
  [[ "$(md5sum < "$dir/$file" | cut -d' ' -f1)" == "$(tr -d ' \n' < "$dir/$file.md5")" ]] || fail "md5 errato per $file"
  [[ "$(sha1sum < "$dir/$file" | cut -d' ' -f1)" == "$(tr -d ' \n' < "$dir/$file.sha1")" ]] || fail "sha1 errato per $file"
  gpg --batch --quiet --verify "$dir/$file.asc" "$dir/$file" 2> /dev/null || fail "firma non valida per $file"
  echo "ok $file (.asc valido, .md5, .sha1)"
done

# Metadati del pom pubblicato (R1, R-1): quelli di questo progetto, non quelli di Spring Boot.
pom="$dir/$artifact-$version.pom"
grep -q '<name>Apache-2.0</name>' "$pom" || fail "il pom del bundle non dichiara la licenza Apache-2.0"
grep -q '<url>https://github.com/SalvatoreVallone/baseWebApp</url>' "$pom" || fail "il pom del bundle non ha url/scm del progetto"
grep -q '<connection>scm:git:https://github.com/SalvatoreVallone/baseWebApp.git</connection>' "$pom" || fail "il pom del bundle non ha scm.connection del progetto"
grep -q '<id>SalvatoreVallone</id>' "$pom" || fail "il pom del bundle non dichiara lo sviluppatore del progetto"
if grep -q 'spring-projects/spring-boot' "$pom"; then fail "il pom del bundle cita spring-projects/spring-boot"; fi
if grep -q '<email>' "$pom"; then fail "il pom del bundle contiene un'email"; fi
echo "ok pom: licenza, scm e sviluppatore del progetto, nessun riferimento a Spring Boot né email"

if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
  {
    echo "## Prova della release dello starter (a secco)"
    echo
    echo "Bundle per il Central Portal di \`${group_path//\//.}:$artifact:$version\`, firmato con una chiave effimera e **non caricato**."
    echo "Firme, checksum e metadati del pom verificati."
    echo
    echo '```'
    (cd "$work" && find . -type f | sort)
    echo '```'
  } >> "$GITHUB_STEP_SUMMARY"
fi

if [[ -n "$file_repo" ]]; then
  mkdir -p "$file_repo"
  cp -R "$work/." "$file_repo/"
  echo "Bundle estratto nel repository su file $file_repo"
fi
