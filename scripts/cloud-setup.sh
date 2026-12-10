#!/usr/bin/env bash
# Setup das sessões cloud do Claude Code (claude.ai/code) para o RenanSkip (app Android, Gradle).
# Roda pelo hook SessionStart (.claude/hooks/session-start.sh), uma vez por sessão; idempotente.
# Instala JDK 17 (igual ao CI) e o Android SDK do compileSdk (platform + build-tools) e termina com ./gradlew --version.
# Não compila, não assina e não publica: release e assinatura ficam só no CI (ver CLAUDE.md, "Ambiente cloud").
# Nenhum segredo aqui: keystore e senhas existem só como secrets do GitHub Actions.
set -euo pipefail
cd "$(dirname "$0")/.."
TMP=""
# Download que falha no meio (set -e) não deixa pasta temporária para trás.
trap '[ -z "$TMP" ] || rm -rf "$TMP"' EXIT

log() { printf '\n[cloud-setup] %s\n' "$*"; }
# Grava uma variável no arquivo de ambiente da sessão (o shell da sessão não lê ~/.bashrc), sem duplicar.
env_file() {
  [ -n "${CLAUDE_ENV_FILE:-}" ] || return 0
  touch "$CLAUDE_ENV_FILE"
  sed -i "/# cloud-setup: $1\$/d" "$CLAUDE_ENV_FILE"
  echo "$2  # cloud-setup: $1" >> "$CLAUDE_ENV_FILE"
}

case "$(uname -m)" in
  x86_64) ARCH=x64 ;;
  aarch64|arm64) ARCH=aarch64 ;;
  *) echo "[cloud-setup] ERRO: arquitetura $(uname -m) não suportada" >&2; exit 1 ;;
esac

# 1. JDK: o CI usa Temurin 17; a imagem cloud traz OpenJDK 21. Gradle 8.9 roda de 17 a 22.
JDK_MAJOR=17
java_major() { "$1" -version 2>&1 | sed -n 's/.* version "\([0-9]*\).*/\1/p' | head -1; }
JDK_DIR="$HOME/.local/jdk-$JDK_MAJOR"
if [ -x "$JDK_DIR/bin/java" ]; then
  JAVA_HOME="$JDK_DIR"
elif command -v java >/dev/null && [ "$(java_major java)" -ge 17 ] && [ "$(java_major java)" -le 22 ]; then
  JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")"
else
  log "Baixando Temurin $JDK_MAJOR para $JDK_DIR"
  # Extrai numa pasta temporária e só depois move: download interrompido não deixa JDK pela metade.
  TMP="$(mktemp -d)"
  curl -fsSL "https://api.adoptium.net/v3/binary/latest/$JDK_MAJOR/ga/linux/$ARCH/jdk/hotspot/normal/eclipse" \
    | tar -xz --strip-components=1 -C "$TMP"
  mkdir -p "$(dirname "$JDK_DIR")" && rm -rf "$JDK_DIR" && mv "$TMP" "$JDK_DIR"
  JAVA_HOME="$JDK_DIR"
fi
export JAVA_HOME PATH="$JAVA_HOME/bin:$PATH"
JDK="$(java_major "$JAVA_HOME/bin/java")"
[ -n "$JDK" ] || { echo "[cloud-setup] ERRO: java não roda em $JAVA_HOME" >&2; exit 1; }
env_file java "export JAVA_HOME=\"$JAVA_HOME\" PATH=\"$JAVA_HOME/bin:\$PATH\""
log "JDK $JDK em $JAVA_HOME"

# 2. Android SDK no compileSdk do app (AGP 8.7 usa build-tools <api>.0.0). Baixa de dl.google.com.
API="$(sed -n 's/.*compileSdk[ =]*\([0-9]*\).*/\1/p' app/build.gradle)"
[ -n "$API" ] || { echo "[cloud-setup] ERRO: compileSdk não encontrado em app/build.gradle" >&2; exit 1; }
SDK_PKGS=("platforms;android-$API" "build-tools;$API.0.0")
export ANDROID_HOME="${ANDROID_HOME:-$HOME/android-sdk}"
# SDK pré-instalado pela imagem em pasta sem escrita (ex.: /opt, root): usa um próprio no HOME.
if [ -e "$ANDROID_HOME" ] && [ ! -w "$ANDROID_HOME" ]; then ANDROID_HOME="$HOME/android-sdk"; fi
SDKMANAGER="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
SDK="Android SDK $API"
# dl.google.com não está na lista padrão de domínios do ambiente cloud: sem acesso, segue sem SDK
# (a VM fica para leitura de código) em vez de falhar a sessão.
if ! curl -fsS --max-time 20 -o /dev/null https://dl.google.com/android/repository/repository2-3.xml; then
  SDK="sem Android SDK (dl.google.com inacessível)"
  log "$SDK: compilar e testes do Android ficam só no CI"
else
  if [ ! -x "$SDKMANAGER" ]; then
    log "Baixando Android cmdline-tools para $ANDROID_HOME"
    TMP="$(mktemp -d)"
    curl -fsSL https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip -o "$TMP/tools.zip"
    # python3 em vez de unzip, que nem toda imagem traz; zipfile não preserva o bit de execução.
    python3 -c 'import sys, zipfile; zipfile.ZipFile(sys.argv[1]).extractall(sys.argv[2])' "$TMP/tools.zip" "$TMP"
    chmod +x "$TMP"/cmdline-tools/bin/*
    mkdir -p "$ANDROID_HOME/cmdline-tools" && rm -rf "$ANDROID_HOME/cmdline-tools/latest" && mv "$TMP/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
  fi
  # package.xml só é gravado no fim da instalação: pasta de instalação interrompida (timeout do hook) não conta.
  if [ ! -f "$ANDROID_HOME/platforms/android-$API/package.xml" ] || [ ! -f "$ANDROID_HOME/build-tools/$API.0.0/package.xml" ]; then
    log "Instalando ${SDK_PKGS[*]}"
    "$SDKMANAGER" --install "${SDK_PKGS[@]}" < <(yes) > /dev/null
  fi
  env_file android "export ANDROID_HOME=\"$ANDROID_HOME\""
  log "Android SDK $API em $ANDROID_HOME"
fi

# 3. Checagem rápida: baixa o Gradle do wrapper e prova que ele roda com o JDK. Não compila nada.
GRADLE="$(./gradlew --version | sed -n 's/^Gradle //p')"
log "Pronto. JDK $JDK, $SDK e Gradle $GRADLE."
