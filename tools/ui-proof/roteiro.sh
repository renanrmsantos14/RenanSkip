#!/usr/bin/env bash
# Prova de UI no emulador: instala o APK debug, percorre as três abas nos dois temas, confere o que a
# tela mostra e grava prints e um vídeo em $OUT. Roda dentro do android-emulator-runner (adb já conectado).
set -uo pipefail

OUT="${OUT:-$PWD/proof}"
PKG=br.renan.renanskip
APK=app/build/outputs/apk/debug/app-debug.apk
AQUI="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"
: > "$OUT/roteiro.txt"
falhas=0

nota()  { echo "$*" | tee -a "$OUT/roteiro.txt"; }
falha() { falhas=$((falhas + 1)); nota "FALHOU: $*"; echo "::error::$*"; }
print() { sleep "${2:-1}"; adb exec-out screencap -p > "$OUT/$1.png" && echo "print: $1"; }
tema()  { adb shell cmd uimode night "$1" >/dev/null; sleep 1.5; }
abrir() { adb shell am start -W -n "$PKG/.MainActivity" >/dev/null; sleep "${1:-2.5}"; }

# App como recém-instalado, com a notificação permitida; $1 = + (bateria liberada) ou - (restrita)
zerar() {
  adb shell pm clear "$PKG" >/dev/null
  adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
  adb shell dumpsys deviceidle whitelist "$1$PKG" >/dev/null
}

# Árvore da tela em $OUT/ui.xml. O uiautomator desiste se a tela não sossega: tenta de novo.
# Ele sai com 0 mesmo quando desiste, e a árvore anterior continuaria em /sdcard: apaga antes e só aceita o "dumped to".
arvore() {
  local i
  for i in 1 2 3; do
    adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml" 2>&1 | grep "dumped to" >/dev/null \
      && adb exec-out cat /sdcard/ui.xml > "$OUT/ui.xml" && return 0
    sleep 1
  done
  return 1
}
# onde "Texto" [--caixa] [--parte]: lê a árvore já gravada. alvo: grava a árvore e lê.
onde()  { python3 "$AQUI/alvo.py" "$OUT/ui.xml" "$@"; }
alvo()  { arvore && onde "$@"; }
toque() { local p; p=$(alvo "$1") || { falha "não achei \"$1\" na tela"; return 1; }; adb shell input tap $p; sleep "${2:-1}"; }
# confere "Texto" "o que isso prova" [--parte]
confere() { if alvo "$1" ${3:-} >/dev/null; then nota "ok: $2"; else falha "$2 (esperava \"$1\" na tela)"; return 1; fi; }
# volume de mídia do aparelho, e o que o serviço gravou no diagnóstico (o APK debug deixa ler com run-as)
volume() { adb shell cmd media_session volume --stream 3 --get 2>/dev/null | tr -d '\r' | sed -n 's/.*volume is \([0-9]*\).*/\1/p'; }
diario() { adb shell run-as "$PKG" cat files/diag.txt 2>/dev/null | tr -d '\r'; }
# dois toques na mesma tecla ($1: 24 = volume +, 25 = volume −) com $2 s entre eles. Um processo por toque:
# um só "input keyevent 24 24" espera o app tratar o primeiro e, com o emulador ocupado, passa dos 250 ms.
dois() { adb shell "input keyevent $1 & sleep $2; input keyevent $1; wait"; }
# o aviso de "volume de mídia mudou" que o Android manda ao serviço, duas vezes: $1 → $2 → $3, com $4 s entre elas
avisos() {
  local a="am broadcast -a android.media.VOLUME_CHANGED_ACTION --ei android.media.EXTRA_VOLUME_STREAM_TYPE 3"
  adb shell "$a --ei android.media.EXTRA_PREV_VOLUME_STREAM_VALUE $1 --ei android.media.EXTRA_VOLUME_STREAM_VALUE $2 & sleep $4;
             $a --ei android.media.EXTRA_PREV_VOLUME_STREAM_VALUE $2 --ei android.media.EXTRA_VOLUME_STREAM_VALUE $3; wait" >/dev/null
}
# arrasta o botão do controle de ligar de uma ponta à outra; $1 = cantos "x1 y1 x2 y2", $2 = ida|volta
arrastar() {
  local x1 y1 x2 y2; read -r x1 y1 x2 y2 <<< "$1"
  local y=$(((y1 + y2) / 2)) r=$(((y2 - y1) / 2))
  if [ "$2" = ida ]; then adb shell input swipe $((x1 + r)) "$y" $((x2 - r)) "$y" 350
  else adb shell input swipe $((x2 - r)) "$y" $((x1 + r)) "$y" 350; fi
}

adb install -r -g "$APK" >/dev/null || { echo "::error::não instalou o APK"; exit 1; }
adb shell settings put system screen_off_timeout 1800000

# ---------- as três abas, num tema ($1 = no: claro, yes: escuro) ----------
telas() {
  local t caixa antes; [ "$1" = no ] && t=claro || t=escuro
  nota "— tema $t —"
  zerar -; tema "$1"; abrir
  confere "Desligado." "abre desligado"
  print "1-inicio-desligado-$t" 0.3

  if caixa=$(alvo "Deslize para ligar" --caixa); then arrastar "$caixa" ida; sleep 2.5; else falha "não achei o controle de ligar"; fi
  confere "Ligado." "deslizar liga"
  confere "Liberar" "bateria restrita aparece como pendência"
  print "2-inicio-pendencia-$t" 0.3

  adb shell dumpsys deviceidle whitelist "+$PKG" >/dev/null
  adb shell input keyevent KEYCODE_HOME; abrir # ao voltar para o app, a tela relê os requisitos
  confere "Serviço rodando" "com a bateria liberada, o serviço roda sem pendência"
  print "3-inicio-ligado-$t" 0.3

  # volume fora da aba Gesto: o serviço vê os toques e registra (tela desbloqueada: não troca a faixa)
  # (dois toques rápidos no +, depois dois lentos no −)
  antes=$(volume); dois 24 0.06; sleep 1.5; dois 25 0.4; sleep 2
  if diario | grep -q "toque"; then nota "teclas de volume fora da aba Gesto: o serviço registrou"
  else
    # este emulador não muda o volume de mídia (causa não provada): o serviço recebe direto o aviso do Android
    nota "o emulador não muda o volume de mídia ($antes → $(volume)): aviso de volume mandado direto ao serviço"
    adb root >/dev/null 2>&1; adb wait-for-device # o aviso é protegido: só o sistema (ou root) manda
    avisos 5 6 7 0.06; sleep 1.5; avisos 7 6 5 0.4; sleep 2
  fi

  toque "Gesto"
  print "4-gesto-$t" 0.5
  dois 24 0.06 # dois toques seguidos no volume +
  print "5-gesto-duplo-$t" 0.4
  confere "Faixa 05" "dois toques rápidos no volume + pulam para a próxima faixa"
  sleep 2.5
  dois 25 0.4 # dois toques espaçados no volume −
  print "6-gesto-lento-$t" 0.3
  confere "Faixa 05" "dois toques lentos não trocam a faixa"

  toque "Registro" 2
  confere "serviço iniciou" "o registro mostra o que o serviço gravou" --parte
  confere "toque +" "os toques no volume aparecem no registro" || { nota "o serviço gravou:"; diario | sed 's/^/  /' | tee -a "$OUT/roteiro.txt"; }
  confere "duplo" "o toque duplo sai marcado com o intervalo" --parte
  confere "lento" "o toque lento demais sai marcado com o intervalo" --parte
  print "7-registro-$t" 0.3
  toque "Início"
  confere "Ligado." "a aba Início volta como estava"
}

# ---------- vídeo das animações (tema escuro). Os toques são medidos antes: gravando, só gestos. ----------
video() {
  local caixa gesto registro inicio rec
  zerar +; tema yes; abrir
  arvore || { falha "vídeo: não li a tela"; return; }
  caixa=$(onde "Deslize para ligar" --caixa) && gesto=$(onde "Gesto") && registro=$(onde "Registro") && inicio=$(onde "Início") \
    || { falha "vídeo: não achei os controles"; return; }
  adb shell am force-stop "$PKG"
  adb shell screenrecord --time-limit 24 --bit-rate 6000000 /sdcard/demo.mp4 & rec=$!
  sleep 1.5
  abrir 3
  arrastar "$caixa" ida; sleep 2.5
  adb shell input tap $gesto; sleep 1.5
  dois 24 0.06; sleep 2.2
  dois 25 0.06; sleep 2.2
  adb shell input tap $registro; sleep 2.5
  adb shell input tap $inicio; sleep 1.5
  arrastar "$caixa" volta
  wait "$rec"
  sleep 1
  if adb pull /sdcard/demo.mp4 "$OUT/demo.mp4" >/dev/null 2>&1 && [ -s "$OUT/demo.mp4" ]; then nota "vídeo gravado"; else nota "sem vídeo: o emulador não gravou a tela"; fi
}

telas no
telas yes
video

rm -f "$OUT/ui.xml"
n=$(find "$OUT" -name '*.png' | wc -l)
nota "$n prints, $falhas falhas"
[ "$n" -gt 0 ] && [ "$falhas" -eq 0 ]
