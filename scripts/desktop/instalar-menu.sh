#!/bin/sh
set -eu
base=$(CDPATH= cd -P -- "$(dirname -- "$0")" && pwd)
data=${XDG_DATA_HOME:-"$HOME/.local/share"}
apps="$data/applications"
icons="$data/icons/hicolor/512x512/apps"
id=com.ondaliry.music
# Desktop Entry Exec parses field codes, shell-like reserved characters and escapes.
case "$base" in
    *[!a-zA-Z0-9_./\ -]*) echo 'Para o atalho, use uma pasta sem caracteres especiais.' >&2; exit 1 ;;
esac
mkdir -p "$apps" "$icons"
cp "$base/icon.png" "$icons/$id.png"
cat > "$apps/$id.desktop" <<ENTRY
[Desktop Entry]
Type=Application
Name=Ondaliry Music
Exec="$base/ondaliry" %u
Icon=$id
Terminal=false
Categories=AudioVideo;Audio;Music;Player;
StartupWMClass=Ondaliry Music
MimeType=x-scheme-handler/simpmusic;x-scheme-handler/wordbyword;
ENTRY
if command -v update-desktop-database >/dev/null; then update-desktop-database "$apps"; fi
printf 'Atalho instalado em %s\n' "$apps"
