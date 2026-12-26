#!/bin/sh
# Capture l'écran de la télé dans captures/NOM.png (dossier hors de Git).
#   TELE=192.168.1.9:PORT outils/capture.sh accueil
# La télé écrit une ligne de texte avant l'image : on coupe tout ce qui précède l'en-tête PNG.
set -e
ADB="${ADB:-$HOME/Library/Android/sdk/platform-tools/adb}"
TELE="${TELE:?Indique la télé : TELE=192.168.1.9:PORT}"
NOM="${1:-ecran}"
mkdir -p "$(dirname "$0")/../captures"
SORTIE="$(cd "$(dirname "$0")/../captures" && pwd)/$NOM.png"
"$ADB" -s "$TELE" exec-out screencap -p | python3 -c '
import sys
brut = sys.stdin.buffer.read()
debut = brut.find(b"\x89PNG")
if debut < 0:
    sys.exit("La télé n a pas rendu d image")
open(sys.argv[1], "wb").write(brut[debut:])
' "$SORTIE"
sips -Z 1280 "$SORTIE" --out "$SORTIE" >/dev/null 2>&1 || true
echo "$SORTIE"
