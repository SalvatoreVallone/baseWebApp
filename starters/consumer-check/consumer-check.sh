#!/usr/bin/env bash
# Build di consumer-check con un repository Maven locale VUOTO (B4b, R5-R7).
#
# Uso: starters/consumer-check/consumer-check.sh <versione-dello-starter> [<cartella-repository-su-file>]
#   - senza il secondo argomento: tutto da Maven Central, con un settings.xml VUOTO (nessun server,
#     mirror o repository aggiuntivo): è la verifica dopo la release;
#   - con il secondo argomento: lo starter si risolve anche da quel repository su file (prova nella
#     PR), dichiarato in un settings.xml temporaneo e non nel pom.
# Il repository locale è sempre una cartella nuova, cancellata all'uscita: lo starter non può
# arrivare da un `.m2` già popolato.
set -euo pipefail

if [[ $# -lt 1 || $# -gt 2 ]]; then
  echo "Uso: $0 <versione-dello-starter> [<cartella-repository-su-file>]" >&2
  exit 2
fi

check_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo_root="$(cd "$check_dir/../.." && pwd)"
version="$1"
file_repo="${2:-}"

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
settings="$work/settings.xml"

if [[ -n "$file_repo" ]]; then
  file_repo="$(cd "$file_repo" && pwd)"
  cat > "$settings" << EOF
<settings>
  <profiles>
    <profile>
      <id>starter-file-repo</id>
      <repositories>
        <repository>
          <id>starter-file-repo</id>
          <url>file://$file_repo</url>
          <snapshots><enabled>false</enabled></snapshots>
        </repository>
      </repositories>
    </profile>
  </profiles>
  <activeProfiles>
    <activeProfile>starter-file-repo</activeProfile>
  </activeProfiles>
</settings>
EOF
  echo "consumer-check: starter $version dal repository su file $file_repo, il resto da Maven Central"
else
  echo '<settings/>' > "$settings"
  echo "consumer-check: starter $version e dipendenze solo da Maven Central, settings.xml vuoto"
fi

"$repo_root/mvnw" -ntp -B -f "$check_dir/pom.xml" -s "$settings" -Dmaven.repo.local="$work/m2" \
  -Dstarter.version="$version" verify
