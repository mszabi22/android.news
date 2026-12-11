#!/usr/bin/env bash
set -euo pipefail

OUT="/tmp/android_news_context.txt"
: > "$OUT"

add_file() {
  local f="$1"
  [ -f "$f" ] || return 0
  {
    echo
    echo "===== FILE: $f ====="
    sed -E 's/((key|token|secret|password|passwd|storePassword|keyPassword|apikey)[A-Za-z_.]*[[:space:]]*[=:][[:space:]]*).*/\1XXX/I' "$f"
  } >> "$OUT"
}

{
  echo "===== TREE ====="
  if command -v tree >/dev/null 2>&1; then
    tree -a -I 'build|.gradle|.git|.idea|drawable*|mipmap*' 
  else
    find . -type f -not -path './.git/*' -not -path '*/build/*' -not -path './.gradle/*' | sort
  fi
} >> "$OUT"

for f in README.md settings.gradle.kts build.gradle.kts app/build.gradle.kts \
         gradle.properties gradle/wrapper/gradle-wrapper.properties \
         app/src/main/AndroidManifest.xml; do
  add_file "$f"
done

find app/src -type f \( -name '*.kt' -o -name '*.java' \) | sort | while read -r f; do
  add_file "$f"
done

find app/src/main/res -type f \( -path '*/layout*/*.xml' -o -path '*/values*/*.xml' -o -path '*/xml/*.xml' -o -path '*/menu/*.xml' -o -path '*/navigation/*.xml' \) | sort | while read -r f; do
  add_file "$f"
done

add_file fastlane/metadata/hu.sleepy.hirek.yml

SIZE=$(wc -c < "$OUT")
LINES=$(wc -l < "$OUT")
echo "Kész: $OUT ($LINES sor, $SIZE bájt)"

if command -v wl-copy >/dev/null 2>&1 && [ -n "${WAYLAND_DISPLAY:-}" ]; then
  wl-copy < "$OUT" && echo "Vágólapra másolva (wl-copy)."
elif command -v xclip >/dev/null 2>&1 && [ -n "${DISPLAY:-}" ]; then
  xclip -selection clipboard < "$OUT" && echo "Vágólapra másolva (xclip)."
elif command -v xsel >/dev/null 2>&1 && [ -n "${DISPLAY:-}" ]; then
  xsel --clipboard --input < "$OUT" && echo "Vágólapra másolva (xsel)."
else
  echo "Nincs vágólap-eszköz. Telepítés: sudo apt install xclip"
  echo "Addig nyisd meg a fájlt: less $OUT"
fi