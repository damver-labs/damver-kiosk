#!/bin/bash
# Mag dit openbaar? Zoekt in alles wat naar GitHub gaat. Eigen woorden om op te letten staan in _los/prive.txt, een per regel.
cd "$(dirname "$0")/.."; fout=0; mis() { echo "FOUT: $1"; fout=1; }
B=$(git ls-files -co --exclude-standard | grep -v '^test/openbaar.sh$')
T=$(echo "$B" | grep -vE '\.(webp|woff2)$')
zoek() { grep -nEi "$1" $T | grep -vE "$2"; }
zoek '\b(192\.168|10\.[0-9]+|172\.(1[6-9]|2[0-9]|3[01])|100\.(6[4-9]|[7-9][0-9]|1[01][0-9]|12[0-7]))\.[0-9]+(\.[0-9]+)?\b' '192\.168\.1\.10' && mis "eigen netwerkadres"
zoek '[a-z0-9._-]+@[a-z0-9-]+\.[a-z]{2,}|(ghp|gho|github_pat)_|-----BEGIN|sk-[a-z0-9]{20}|eyJ[a-z0-9_-]{20}' '^$' && mis "mailadres of sleutel"
if [ -f _los/prive.txt ]; then grep -nFiwf _los/prive.txt $T && mis "persoonlijk woord"; else mis "_los/prive.txt ontbreekt"; fi
echo "$B" | grep -E '\.(jks|apk|keystore|env)$|^_los|^uit/' && mis "bestand dat hier niet hoort"
grep -nE '(src|href)="(https?:)?//|url\((https?:)?//|@import' docs/*.html docs/*.css docs/demo/*.html docs/demo/*.css | grep -vE 'href="https://(github\.com/damver-labs/damver-kiosk|buymeacoffee\.com/)' && mis "de website haalt iets van buiten"
grep -rn 'KOFFIE_NAAM' $T && mis "naam voor Buy me a coffee nog invullen"
for f in LICENSE docs/beeld/bricolage-OFL.txt; do [ -s $f ] || mis "$f ontbreekt"; done
python3 - $B <<'P' || mis "verborgen gegevens in een beeld"
import sys
from PIL import Image
sys.exit(any([bool(Image.open(f).getexif()) for f in sys.argv[1:] if f.endswith('.webp')]))
P
git log --format=%ae | sort -u | grep -v 'users.noreply.github.com' && mis "mailadres in de geschiedenis"
git log --format= --name-only | grep -qE 'kamer\.webp|\.(jks|apk)$' && mis "de geschiedenis bevat je slaapkamerfoto: openbaar zetten met een schone geschiedenis"
[ $fout = 0 ] && echo "mag openbaar"; exit $fout
