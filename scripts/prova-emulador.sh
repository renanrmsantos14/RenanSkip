#!/usr/bin/env bash
# Prova no emulador do CI (Android 14, sem HyperOS): instala o APK de debug, liga o serviço e
# confere no app de verdade o registro de quedas, o religamento e o caminho do vigia.
# Deixa prints e registros em $OUT. Roda dentro do android-emulator-runner (ver ci.yml).
set -euo pipefail

PKG=br.renan.renanskip
OUT="${OUT:-prova}"
mkdir -p "$OUT"

# As leituras vão para variável antes do grep: com pipefail, um `adb … | grep -q` falha à toa.
diag() { adb shell run-as "$PKG" cat files/diag.txt 2>/dev/null || true; }
tem() { local d; d="$(diag)"; grep -Eq "$1" <<<"$d"; }
pid() { adb shell pidof "$PKG" 2>/dev/null | tr -d '\r' || true; }
servico_vivo() { local s; s="$(adb shell dumpsys activity services "$PKG")"; grep -q 'isForeground=true' <<<"$s"; }
voltou() { local p; p="$(pid)"; [ -n "$p" ] && [ "$p" != "$ANTES" ] && servico_vivo; }
print() { sleep 1; adb exec-out screencap -p > "$OUT/$1.png"; }
tela() {
  adb shell rm -f /sdcard/ui.xml
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  adb exec-out cat /sdcard/ui.xml > "$OUT/ui.xml" 2>/dev/null || true
}
centro() { # trecho do nó procurado → "x y" do centro do primeiro que casa
  python3 - "$OUT/ui.xml" "$1" <<'PY' || true
import re, sys
try:
    xml = open(sys.argv[1], encoding="utf-8").read()
except OSError:
    xml = ""
for no in re.findall(r"<node [^>]*>", xml):
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', no)
    if sys.argv[2] in no and b:
        x1, y1, x2, y2 = map(int, b.groups())
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
}
# Emulador recém-ligado às vezes põe por cima o aviso "não está respondendo" (do launcher, não do
# app). `abre` toca em "Esperar" e lê a tela de novo, para o toque e o print seguintes saírem limpos.
abre() {
  adb shell am start -W -n "$PKG/.MainActivity" >/dev/null; sleep 2
  tela
  local e; e="$(centro 'resource-id="android:id/aerr_wait"')"
  if [ -n "$e" ]; then
    echo "aviso 'não está respondendo' por cima do app: toquei em Esperar"
    # shellcheck disable=SC2086
    adb shell input tap $e
    sleep 1
    tela
  fi
}
sai() { adb shell input keyevent KEYCODE_HOME; sleep 3; }
mata() { ANTES="$(pid)"; adb shell kill -9 "$ANTES"; }

falha() { echo "::error::$1"; adb exec-out screencap -p > "$OUT/falha.png" 2>/dev/null || true; exit 1; }
# Ao sair, com sucesso ou não: guarda os registros do app e despeja a pasta no log do job.
# A VM das sessões cloud não baixa artefato do Actions (o host do arquivo é barrado pela rede dela);
# scripts/prova-do-log.sh tira os arquivos do log.
fim() {
  diag > "$OUT/diag.txt"
  adb shell run-as "$PKG" cat files/quedas.txt > "$OUT/quedas.txt" 2>/dev/null || true
  adb logcat -d -s AndroidRuntime:E RenanSkip:D > "$OUT/logcat.txt" 2>/dev/null || true
  echo "::group::provas em base64 (scripts/prova-do-log.sh extrai)"
  for f in "$OUT"/*.png "$OUT"/*.txt "$OUT"/*.xml; do
    [ -f "$f" ] || continue
    echo "@@prova inicio $(basename "$f")"
    base64 -w 120 "$f"
    echo "@@prova fim"
  done
  echo "::endgroup::"
}
trap fim EXIT
espera() { # descrição, segundos, condição…
  local d="$1" t="$2"; shift 2
  for _ in $(seq "$t"); do if "$@"; then echo "ok: $d"; return 0; fi; sleep 1; done
  falha "não aconteceu em ${t}s: $d"
}

adb install -r app/build/outputs/apk/debug/app-debug.apk >/dev/null
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb shell dumpsys deviceidle whitelist "+$PKG" >/dev/null # a "Bateria sem restrições" da tela
adb root >/dev/null 2>&1 || true # para matar o processo e parar o serviço como o sistema faria
sleep 3
adb wait-for-device

# 1. Liga o serviço tocando no interruptor (o primeiro nó marcável da tela).
XY=""
for _ in $(seq 10); do
  abre
  XY="$(centro 'checkable="true"')"
  [ -n "$XY" ] && break
  sleep 2
done
[ -n "$XY" ] || falha "interruptor não encontrado na tela"
# shellcheck disable=SC2086
adb shell input tap $XY
espera "serviço em primeiro plano" 30 servico_vivo
espera "início registrado com quem ligou e o estado do aparelho" 15 tem 'serviço iniciou .* via app .* bateria liberada'
print 1-ativado

# 2. Processo morto com o serviço ligado: o Android religa e a queda fica registrada com o motivo.
sai
mata
espera "serviço de volta depois de matar o processo" 120 voltou
espera "queda registrada com motivo e tempo parado" 20 tem 'queda: .* parado '
espera "início registrado como religado pelo sistema" 10 tem 'serviço iniciou .* via sistema'
abre
print 2-depois-da-queda
read -r W H < <(adb shell wm size | tr -d '\r' | sed -E 's/.* ([0-9]+)x([0-9]+).*/\1 \2/')
adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 5)) 300
adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 5)) 300
print 3-diagnostico

# 3. Serviço parado pelo sistema: o alarme do vigia está agendado e o caminho dele religa.
sai
# `am stopservice` devolve erro mesmo quando para o serviço (AOSP); quem confere é a espera abaixo.
adb shell am stopservice "$PKG/.SkipService" >/dev/null 2>&1 || true
espera "serviço parado" 15 tem 'serviço parou'
ALARMES="$(adb shell dumpsys alarm)"
grep -q "$PKG.VIGIA" <<<"$ALARMES" || falha "alarme do vigia não está agendado"
echo "ok: alarme do vigia agendado"
adb shell am broadcast -n "$PKG/.BootReceiver" -a "$PKG.VIGIA" >/dev/null
espera "serviço religado pelo caminho do vigia" 30 tem 'serviço iniciou .* via vigia'

# 4. Economia de energia ligada e bateria sem liberação: a tela acusa e o registro anota.
adb shell cmd battery unplug
# A economia só liga fora da tomada, e o sistema leva um instante para notar que saiu dela.
for _ in $(seq 10); do
  adb shell cmd power set-mode 1 >/dev/null
  sleep 1
  tem 'economia de energia ligou' && break
done
espera "troca da economia registrada" 5 tem 'economia de energia ligou'
adb shell dumpsys deviceidle whitelist "-$PKG" >/dev/null
abre
print 4-economia-sem-liberacao

# 5. Sem a liberação, o Android religa sozinho? Só anota: é o que se quer saber, não um requisito.
sai
mata
RESULTADO="não voltou em 90 s"
for _ in $(seq 90); do if voltou; then RESULTADO="voltou"; break; fi; sleep 1; done
{
  echo "Economia ligada, bateria sem liberação, processo morto: o serviço $RESULTADO."
  adb logcat -d | grep -E 'ForegroundServiceStartNotAllowed|FATAL EXCEPTION|not allowed due to' | tail -8 || true
} | tee "$OUT/resumo.txt"
abre
print 5-depois-sem-liberacao
