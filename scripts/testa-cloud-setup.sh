#!/usr/bin/env bash
# Testa scripts/cloud-setup.sh e o hook SessionStart num HOME descartável (Linux, sem root nem Docker).
# Uso: bash scripts/testa-cloud-setup.sh [pasta-anterior]   (baixa ~900 MB: rode em segundo plano)
# Tudo fica em /tmp/cloud-renanskip-*; nada é compilado. Apague a pasta ao terminar.
set -uo pipefail
REPO="$(cd "$(dirname "$0")/.." && pwd)"
T="${1:-$(mktemp -d /tmp/cloud-renanskip-XXXX)}"  # passe a pasta de uma rodada anterior para retomar
mkdir -p "$T/home" "$T/repo" "$T/tmp"
# Cópia só dos arquivos versionados (arquivos novos: git add -N antes).
git -C "$REPO" ls-files -z | (cd "$REPO" && tar --null -T - -cf -) | tar -xf - -C "$T/repo"
# GRADLE_USER_HOME explícito: o Java ignora $HOME (usa a pasta do usuário no passwd) e reaproveitaria o ~/.gradle real.
base=(HOME="$T/home" GRADLE_USER_HOME="$T/home/.gradle" TMPDIR="$T/tmp" PATH=/usr/local/bin:/usr/bin:/bin LANG=C.UTF-8
  CLAUDE_PROJECT_DIR="$T/repo" CLOUD_SETUP_LOG="$T/cloud-setup.log")
# Proxy só quando existe: o sdkmanager aborta com HTTP_PROXY vazio ("no protocol").
for v in HTTP_PROXY HTTPS_PROXY NO_PROXY http_proxy https_proxy no_proxy; do
  [ -z "${!v:-}" ] || base+=("$v=${!v}")
done
run() { env -i "${base[@]}" "$@"; }
cd "$T/repo"

for i in 1 2; do
  run CLAUDE_ENV_FILE="$T/env" bash scripts/cloud-setup.sh > "$T/r$i.out" 2>&1
  echo "run$i exit=$? | $(grep '^\[cloud-setup\]' "$T/r$i.out" | tail -1)"
done
# Simula o ambiente cloud sem dl.google.com: proxy morto só para o curl (Gradle já está em cache).
run https_proxy=http://127.0.0.1:9 CLAUDE_ENV_FILE="$T/env-sem-sdk" bash scripts/cloud-setup.sh > "$T/r3.out" 2>&1
echo "sem dl.google.com exit=$? | $(grep '^\[cloud-setup\]' "$T/r3.out" | tail -1)"
echo "run2 downloads: $(grep -c 'Baixando\|Instalando' "$T/r2.out")"
echo "env file (linhas por chave): $(grep -o 'cloud-setup: [a-z]*' "$T/env" | sort | uniq -c | tr -s ' ' | tr '\n' ';')"
echo "shell novo: $(run bash -c ". $T/env; java -version 2>&1 | head -1; echo ANDROID_HOME=\$ANDROID_HOME")" | tr '\n' ' '; echo

run CLAUDE_CODE_REMOTE=true CLAUDE_ENV_FILE="$T/env-hook" bash .claude/hooks/session-start.sh > "$T/h1.out" 2>&1
echo "hook exit=$? | $(tail -1 "$T/h1.out")"
run bash .claude/hooks/session-start.sh > "$T/h2.out" 2>&1
echo "hook sem CLAUDE_CODE_REMOTE exit=$? | saída: $(wc -c < "$T/h2.out") bytes"
mkdir -p "$T/vazio"; run CLAUDE_CODE_REMOTE=true CLAUDE_PROJECT_DIR="$T/vazio" bash .claude/hooks/session-start.sh > "$T/h3.out" 2>&1
echo "hook com falha forçada exit=$? | $(head -1 "$T/h3.out")"
echo "segredos nos logs: $(cat "$T"/*.out "$T/cloud-setup.log" | grep -ciE 'keystore_|password=|ghp_|gho_')"
echo "pasta: $T ($(du -sh "$T" | cut -f1))"
