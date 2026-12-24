#!/usr/bin/env bash
# Prova de UI no emulador: instala o APK debug, percorre as telas e grava prints em $OUT.
# Roda dentro do android-emulator-runner (adb já conectado).
set -uo pipefail

OUT="${OUT:-$PWD/proof}"
PKG=br.renan.renanskip
APK=app/build/outputs/apk/debug/app-debug.apk
mkdir -p "$OUT"
: > "$OUT/roteiro.txt"

nota()  { echo "$*" | tee -a "$OUT/roteiro.txt"; }
print() { sleep "${2:-1.5}"; adb exec-out screencap -p > "$OUT/$1.png" && echo "print: $1"; }
abrir() { adb shell am force-stop "$PKG"; adb shell am start -W -n "$PKG/.MainActivity" >/dev/null; }
tema()  { adb shell cmd uimode night "$1" >/dev/null; sleep 1.5; }

adb install -r -g "$APK" >/dev/null || { echo "::error::não instalou o APK"; exit 1; }
adb shell settings put system screen_off_timeout 1800000
adb shell media volume --stream 3 --set 7 >/dev/null 2>&1 || true
# barra de status limpa (modo demonstração)
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0941 >/dev/null
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null
adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false >/dev/null

# ---------- tela antiga (página única com rolagem): só o registro do "antes" ----------
antiga() {
  for t in no yes; do
    local nome; [ "$t" = no ] && nome=claro || nome=escuro
    tema "$t"; abrir
    print "antes-1-topo-$nome" 2.5
    adb shell input swipe 540 1900 540 500 400
    print "antes-2-fim-$nome" 1.5
  done
}

nota "interface antiga (página única)"
antiga

n=$(find "$OUT" -name '*.png' | wc -l)
nota "$n prints"
[ "$n" -gt 0 ] || { echo "::error::nenhum print gravado"; exit 1; }
