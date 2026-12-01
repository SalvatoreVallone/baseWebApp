#!/usr/bin/env bash
# Estrae da un documento Markdown solo la parte che serve, invece di leggerlo tutto.
#
#   sezione.sh <file.md>            indice: titoli (## e ###) con numero di riga e lunghezza
#   sezione.sh <file.md> <titolo>   solo quella sezione, fino al titolo successivo di pari livello
#
# <titolo> è una sottostringa del titolo, senza distinzione di maiuscole (es. "4.1", "rate limit").
# I blocchi di codice sono esclusi dal riconoscimento dei titoli: un "# commento" dentro un blocco
# bash non viene scambiato per un'intestazione.
set -euo pipefail

file="${1:?uso: sezione.sh <file.md> [titolo]}"
[ -f "$file" ] || { echo "file non trovato: $file" >&2; exit 2; }

if [ $# -lt 2 ]; then
    awk '
        /^```/ { fence = !fence; next }
        !fence && /^#{2,3} / { if (n) printf "%5d  %-70s (%d righe)\n", line[n], title[n], NR - line[n]; n++; line[n] = NR; title[n] = $0 }
        END { if (n) printf "%5d  %-70s (%d righe)\n", line[n], title[n], NR - line[n] + 1 }
    ' "$file"
    exit 0
fi

awk -v want="$(printf '%s' "$2" | tr '[:upper:]' '[:lower:]')" '
    /^```/ { fence = !fence }
    !fence && /^#+ / {
        match($0, /^#+/); level = RLENGTH
        if (printing && level <= start) exit
        if (!printing && index(tolower($0), want)) { printing = 1; start = level }
    }
    printing { print }
    END { if (!printing) { print "nessuna sezione contiene: " want > "/dev/stderr"; exit 1 } }
' "$file"
