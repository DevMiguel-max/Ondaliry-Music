#!/bin/sh
set -eu
src=$(CDPATH= cd -- "$(dirname "$0")" && pwd)
out=$1
mkdir -p "$out"
cd "$out"
cp "$src/../../composeApp/icon/circle_app_icon.ico" "$src/desktop.manifest" "$src/launch.rc" .
cc=${MINGW_CC:-x86_64-w64-mingw32-gcc}
x86_64-w64-mingw32-windres --preprocessor="$cc" --preprocessor-arg=-E --preprocessor-arg=-xc --preprocessor-arg=-DRC_INVOKED launch.rc -O coff -o launch.res
"$cc" -Wall -Wextra -Werror -Os -s -municode -mwindows -static -Wl,--nxcompat,--dynamicbase,--high-entropy-va -o "Ondaliry Music.exe" "$src/launch.c" launch.res -luser32
