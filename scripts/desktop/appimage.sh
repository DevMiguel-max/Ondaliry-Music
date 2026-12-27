#!/bin/sh
# Pass the staging directory created with package.py --keep-linux and the output path.
set -eu
stage=$(realpath "$1")
out=$(realpath -m "$2")
[ -x "$stage/ondaliry" ] && [ -f "$stage/app.jar" ] || exit 1
runtime=${APPIMAGE_RUNTIME:-"$stage/../runtime-x86_64"}
if [ ! -f "$runtime" ]; then
    curl -fsSL https://github.com/AppImage/type2-runtime/releases/download/continuous/runtime-x86_64 -o "$runtime"
fi
echo "617aa77314d57c8b8e4fae9c3f0b35af7b30d5529cb69e98f64f92510ed98a46  $runtime" | sha256sum -c -
cd "$stage"
ln -sf ondaliry AppRun
ln -sf icon.png .DirIcon
ln -sf icon.png com.ondaliry.music.png
cat >com.ondaliry.music.desktop <<'ENTRY'
[Desktop Entry]
Name=Ondaliry Music
Type=Application
Exec=ondaliry %u
Icon=com.ondaliry.music
Terminal=false
StartupWMClass=Ondaliry Music
Categories=AudioVideo;Audio;Music;Player;
ENTRY
mksquashfs . "$out.new" -offset "$(wc -c < "$runtime")" -noappend -all-root -comp zstd -processors 2 -no-progress
dd if="$runtime" of="$out.new" conv=notrunc status=none
chmod 755 "$out.new"
mv "$out.new" "$out"
