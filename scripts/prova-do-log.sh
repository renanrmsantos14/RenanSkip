#!/usr/bin/env bash
# Tira do log do job `emulador` os prints e registros que scripts/prova-emulador.sh despejou.
# Uso: bash scripts/prova-do-log.sh <id do job> [pasta de saída]
# O id do job é o número no fim da URL do check `emulador` (…/job/<id>).
set -euo pipefail

JOB="${1:?uso: prova-do-log.sh <id do job> [pasta]}"
OUT="${2:-prova}"
REPO="${REPO:-renanrmsantos14/RenanSkip}"
mkdir -p "$OUT"

gh api "repos/$REPO/actions/jobs/$JOB/logs" | python3 -c '
import base64, os, re, sys

out, nome, linhas = sys.argv[1], None, []
for linha in sys.stdin:
    texto = linha.split(" ", 1)[1].strip() if " " in linha else ""  # tira a hora que o Actions põe na frente
    if texto.startswith("@@prova inicio "):
        nome, linhas = os.path.basename(texto[len("@@prova inicio "):]), []
    elif texto == "@@prova fim" and nome:
        with open(os.path.join(out, nome), "wb") as f:
            f.write(base64.b64decode("".join(linhas)))
        print(nome)
        nome = None
    elif nome and re.fullmatch(r"[A-Za-z0-9+/=]+", texto):
        linhas.append(texto)
' "$OUT"
