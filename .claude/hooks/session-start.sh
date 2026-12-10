#!/bin/bash
# SessionStart: prepara a VM das sessões cloud do Claude Code (JDK 17, Android SDK do compileSdk, Gradle).
# Localmente não faz nada (só roda com CLAUDE_CODE_REMOTE=true). Nunca bloqueia a sessão.
set -uo pipefail
[ "${CLAUDE_CODE_REMOTE:-}" = "true" ] || exit 0

cd "${CLAUDE_PROJECT_DIR:-$(dirname "$0")/../..}"
LOG="${CLOUD_SETUP_LOG:-/tmp/cloud-setup.log}"  # override só para testes
if bash scripts/cloud-setup.sh >> "$LOG" 2>&1; then
  grep '^\[cloud-setup\]' "$LOG" | tail -1
else
  # Não bloqueia a sessão: o resumo entra no contexto para a sessão relatar e corrigir.
  echo "[cloud-setup] FALHOU (exit $?). Últimas linhas de $LOG:"
  grep -v -i -E 'authtoken|password|keystore' "$LOG" | tail -15
fi
exit 0
