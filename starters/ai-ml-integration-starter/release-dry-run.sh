#!/usr/bin/env bash
# Prova a secco della release dello starter (B4b, R6). Nessun segreto, nessun caricamento.
#
# 1. genera una chiave GPG EFFIMERA in una GNUPGHOME temporanea (cancellata all'uscita);
# 2. costruisce con `-Prelease clean deploy` il bundle per il Central Portal, firmato, senza
#    caricarlo (`central.skipUpload` resta al default `true` del profilo). Se il pom è in
#    `-SNAPSHOT` (fra una release e l'altra), il plugin del portale non costruisce il bundle: lo
#    script allora costruisce, in una COPIA temporanea dello starter, la release corrispondente
#    (`0.1.1-SNAPSHOT` -> `0.1.1`). Il pom del repo non cambia mai;
# 3. controlla il bundle: pom, jar, sources e javadoc, ognuno con .asc, .md5 e .sha1; firme e
#    checksum validi;
# 4. controlla i metadati sul pom EFFETTIVO (`help:effective-pom`, quindi compreso ciò che si
#    eredita dal parent di Spring Boot): url, licenza, scm, issueManagement e sviluppatore di questo
#    progetto, nessuna email e nessun riferimento a spring-projects o spring.io (R1, R-1);
# 5. con un argomento, estrae il bundle in quella cartella, che diventa un repository Maven su file
#    con ESATTAMENTE gli artefatti che si pubblicherebbero (lo usa consumer-check).
#
# La versione costruita (quella da passare a consumer-check) è stampata nell'ultima riga e, con
# GITHUB_OUTPUT definita, scritta come output `version` del passo.
#
# Uso (dalla radice del repo o da qualunque cartella):
#   starters/ai-ml-integration-starter/release-dry-run.sh [<cartella-repository-su-file>]
# Con GITHUB_STEP_SUMMARY definita, scrive il contenuto del bundle nel riepilogo del job.
set -euo pipefail

starter_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo_root="$(cd "$starter_dir/../.." && pwd)"
file_repo="${1:-}"
artifact="ai-ml-integration-starter"
# Versioni dei plugin invocati da riga di comando, le stesse gestite dal parent di Spring Boot 4.1.3.
help_plugin="org.apache.maven.plugins:maven-help-plugin:3.5.2"
versions_plugin="org.codehaus.mojo:versions-maven-plugin:2.21.0"

fail() {
  echo "::error::release-dry-run: $1" >&2
  exit 1
}

mvnw() {
  "$repo_root/mvnw" -ntp -B "$@"
}

evaluate() {
  mvnw -q -f "$1" "$help_plugin:evaluate" -Dexpression="$2" -DforceStdout
}

GNUPGHOME="$(mktemp -d)"
export GNUPGHOME
work="$(mktemp -d)"
copy_dir=""
cleanup() {
  gpgconf --kill gpg-agent 2> /dev/null || true
  rm -rf "$GNUPGHOME" "$work"
  if [[ -n "$copy_dir" ]]; then rm -rf "$copy_dir"; fi
}
trap cleanup EXIT

# Versione da costruire: quella del pom, oppure la release corrispondente se il pom è in -SNAPSHOT.
pom_version="$(evaluate "$starter_dir/pom.xml" project.version)"
build_pom="$starter_dir/pom.xml"
if [[ "$pom_version" == *-SNAPSHOT ]]; then
  version="${pom_version%-SNAPSHOT}"
  copy_dir="$(mktemp -d)"
  cp -R "$starter_dir/pom.xml" "$starter_dir/src" "$copy_dir/"
  build_pom="$copy_dir/pom.xml"
  mvnw -q -f "$build_pom" "$versions_plugin:set" -DnewVersion="$version" -DgenerateBackupPoms=false
  [[ "$(evaluate "$build_pom" project.version)" == "$version" ]] || fail "versions:set non ha portato la copia a $version"
  echo "Il pom è in $pom_version: si costruisce la release corrispondente $version in una copia ($copy_dir)"
else
  version="$pom_version"
fi
group_id="$(evaluate "$build_pom" project.groupId)"
group_path="${group_id//.//}"

# Chiave effimera con passphrase: si prova lo stesso percorso della release, in cui il plugin legge
# la passphrase dalla variabile d'ambiente MAVEN_GPG_PASSPHRASE.
MAVEN_GPG_PASSPHRASE="$(od -An -N16 -tx1 /dev/urandom | tr -d ' \n')"
export MAVEN_GPG_PASSPHRASE
if [[ -n "${GITHUB_ACTIONS:-}" ]]; then
  echo "::add-mask::$MAVEN_GPG_PASSPHRASE"
fi
gpg --batch --quiet --pinentry-mode loopback --passphrase-fd 0 \
  --quick-generate-key 'baseWebApp release dry-run <dry-run@example.invalid>' ed25519 sign 1d <<< "$MAVEN_GPG_PASSPHRASE"

mvnw -f "$build_pom" -Prelease clean deploy

bundle="$(dirname "$build_pom")/target/central-publishing/central-bundle.zip"
[[ -f "$bundle" ]] || fail "bundle non trovato in $bundle"

unzip -q "$bundle" -d "$work/bundle"
dir="$work/bundle/$group_path/$artifact/$version"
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

# Il pom del bundle è quello del progetto costruito (stessa versione, nessuna modifica).
cmp -s "$dir/$artifact-$version.pom" "$build_pom" || fail "il pom del bundle non coincide con $build_pom"

# Metadati sul pom EFFETTIVO (R1, R-1): un consumer eredita dal parent di Spring Boot tutto ciò che il
# pom non sovrascrive, quindi si controlla il modello risolto e non il testo del pom.
effective="$work/effective-pom.xml"
mvnw -q -f "$build_pom" -Prelease "$help_plugin:effective-pom" -Doutput="$effective"
[[ -s "$effective" ]] || fail "help:effective-pom non ha prodotto $effective"
# Elemento di primo livello del pom effettivo (indentato di due spazi da help:effective-pom).
section() {
  sed -n "/^  <$1>/,/^  <\/$1>/p" "$effective"
}
project_url="https://github.com/SalvatoreVallone/baseWebApp"
project_scm="scm:git:$project_url.git"
licenses="$(section licenses)"
scm="$(section scm)"
issues="$(section issueManagement)"
developers="$(section developers)"
grep -qx "  <url>$project_url</url>" "$effective" || fail "il pom effettivo non ha l'url del progetto"
grep -q '<name>Apache-2.0</name>' <<< "$licenses" || fail "il pom effettivo non dichiara la licenza Apache-2.0"
grep -q '<url>https://www.apache.org/licenses/LICENSE-2.0.txt</url>' <<< "$licenses" || fail "il pom effettivo non ha l'url della licenza Apache-2.0"
[[ "$(grep -c '<license>' <<< "$licenses")" == 1 ]] || fail "il pom effettivo non dichiara una sola licenza"
grep -q "<connection>$project_scm</connection>" <<< "$scm" || fail "il pom effettivo non ha scm.connection del progetto"
grep -q "<developerConnection>$project_scm</developerConnection>" <<< "$scm" || fail "il pom effettivo non ha scm.developerConnection del progetto"
grep -q "<url>$project_url</url>" <<< "$scm" || fail "il pom effettivo non ha scm.url del progetto"
grep -q "<url>$project_url/issues</url>" <<< "$issues" || fail "il pom effettivo non ha issueManagement del progetto"
grep -q '<id>SalvatoreVallone</id>' <<< "$developers" || fail "il pom effettivo non dichiara lo sviluppatore del progetto"
[[ "$(grep -c '<developer>' <<< "$developers")" == 1 ]] || fail "il pom effettivo non dichiara un solo sviluppatore"
if grep -q 'spring-projects' "$effective"; then fail "il pom effettivo cita spring-projects"; fi
if grep -q 'spring\.io' "$effective"; then fail "il pom effettivo cita spring.io"; fi
if grep -q '<email>' "$effective"; then fail "il pom effettivo contiene un'email"; fi
echo "ok pom effettivo: url, licenza, scm, issueManagement e sviluppatore del progetto; nessun riferimento a Spring né email"

if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
  {
    echo "## Prova della release dello starter (a secco)"
    echo
    if [[ "$version" != "$pom_version" ]]; then
      echo "Il pom è in \`$pom_version\`: costruita, in una copia dello starter, la release corrispondente \`$version\`."
      echo
    fi
    echo "Bundle per il Central Portal di \`$group_id:$artifact:$version\`, firmato con una chiave effimera e **non caricato**."
    echo "Firme, checksum e metadati del pom effettivo verificati."
    echo
    echo '```'
    (cd "$work/bundle" && find . -type f | sort)
    echo '```'
  } >> "$GITHUB_STEP_SUMMARY"
fi

if [[ -n "$file_repo" ]]; then
  mkdir -p "$file_repo"
  cp -R "$work/bundle/." "$file_repo/"
  echo "Bundle estratto nel repository su file $file_repo"
fi

if [[ -n "${GITHUB_OUTPUT:-}" ]]; then
  echo "version=$version" >> "$GITHUB_OUTPUT"
fi
echo "Versione costruita: $version"
