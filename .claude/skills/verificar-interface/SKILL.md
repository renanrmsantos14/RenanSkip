---
name: verificar-interface
description: "Verifica a interface do RenanSkip (abas Início, Gesto e Registro, tema claro e escuro, animações) num emulador Android no GitHub Actions. Use após mudar app/src/main/java/** (telas, Ui, componentes, a linha de toque do SkipService), app/src/main/res/**, o AndroidManifest, DESIGN.md, tools/ui-proof/** ou .github/workflows/ui-proof.yml, ou quando pedirem print, vídeo ou teste da tela."
---
# Verificar interface

## Cobre
- Código: `MainActivity` (cabeçalho, abas, selo de versão), `HomePage`, `GesturePage`, `LogPage`, `Page`, `Ui`, `SlideSwitch`, `Toggle`, `NavBar`, `Chevrons`, `res/values*/themes.xml`; no `SkipService`, só o que a tela lê (`running`, `onState`, `TAP_LINE`, `FALL_LINE`, `DOUBLE_TAP_MS`, `SLOW_MAX_MS`). O que os requisitos e o quadro de quedas mostram vem de `Sistema` e `Quedas` (skill `verificar-servico`).
- Prova: `.github/workflows/ui-proof.yml` (compila o APK debug e sobe um emulador API 34, Pixel 6) e `tools/ui-proof/roteiro.sh` (percorre as telas, confere textos pela árvore do `uiautomator`, tira prints e grava um vídeo). `tools/ui-proof/alvo.py` acha um texto na árvore e devolve onde tocar.
- Regras visuais: `DESIGN.md`.

## Preparar ambiente
- Nada local: a VM cloud não tem Android SDK e o Gradle pesado não roda na máquina do Renan. A prova é o push.
- O workflow roda em push de `claude/**`, `feat/**` e `fix/**` que mexe em `app/**`, `tools/ui-proof/**` ou no próprio workflow. Um push novo cancela a prova em andamento do mesmo branch: espere o resultado antes de dar outro push.

## Roteiro
1. `git push` do branch. Acompanhe: `gh api "repos/renanrmsantos14/RenanSkip/actions/runs?branch=<branch>&per_page=1" --jq '.workflow_runs[0] | "\(.status) \(.conclusion)"'` (~10 min).
2. Leia o resultado no comentário `### Prova de UI` do PR (um por PR, atualizado a cada prova) ou no resumo da execução. Esperado, para cada tema (claro e escuro), uma linha `ok:` por conferência:
   - `abre desligado`, `deslizar liga`, `bateria restrita aparece como pendência`, `com a bateria liberada, o serviço roda sem pendência`;
   - `dois toques rápidos no volume + pulam para a próxima faixa`, `dois toques lentos não trocam a faixa`;
   - `o registro mostra o que o serviço gravou`, `os toques no volume aparecem no registro`, `o toque duplo sai marcado com o intervalo`, `o toque lento demais sai marcado com o intervalo`;
   - `a aba Início volta como estava`.
   Depois `vídeo gravado` e `14 prints, 0 falhas`. Qualquer `FALHOU:` deixa a execução vermelha.
3. Baixe e olhe os prints (o texto conferido não prova o visual):
   ```bash
   git fetch -q origin ui-proof-prints
   git ls-tree --name-only FETCH_HEAD "<branch>/<sha curto>/"
   git show "FETCH_HEAD:<branch>/<sha curto>/3-inicio-ligado-escuro.png" > /tmp/p.png
   ```
   São 7 telas por tema (`1-inicio-desligado`, `2-inicio-pendencia`, `3-inicio-ligado`, `4-gesto`, `5-gesto-duplo`, `6-gesto-lento`, `7-registro`) e o `demo.gif`.
4. Confira no olho: nada cortado nem sobreposto à barra de abas, o tema certo em cada print, o acento lima só no que está ligado ou deu certo, e no GIF a ordem ligar → Gesto (próxima, anterior) → Registro → Início → desligar.

## Casos de borda
- Tela nova ou texto mudado: atualize as conferências do `roteiro.sh` no mesmo commit (elas procuram o texto exato; `--parte` aceita um trecho).
- Economia de energia sem a liberação da bateria, queda do serviço e o quadro de quedas não passam pelo `roteiro.sh`: quem os provoca e fotografa é o job `emulador` do `ci.yml` (`2-depois-da-queda.png`, `3-registro.png`, `4-economia-sem-liberacao.png`; skill `verificar-servico`). Autostart ligado ou desligado só existe no HyperOS: no emulador a linha fica só com "Abrir".
- Estado "Parado" (serviço encerrado pelo sistema) e selo "Atualizar · X" não aparecem no roteiro: o emulador não mata o serviço sozinho e a versão de teste (`0.0.9999`) é sempre a mais nova.
- O `uiautomator dump` desiste quando a tela não sossega; o roteiro tenta 3 vezes e só aceita leitura nova. Animação em laço que redesenha sem parar volta a quebrar isso (os laços usam `Ui.Loop`, que descansa entre as passadas).

## Evidência obrigatória
- Execução "Prova de UI" verde no commit, com `0 falhas`.
- Os 14 prints e o GIF daquele commit, vistos; os principais vão no chat e no PR (antes e depois).

## Limites
- No emulador, sem nada tocando e com o painel de volume fechado, os toques de volume dados em até ~0,5 s do primeiro só abrem o painel: o volume não muda e o serviço não vê nada (medido: 2 toques juntos = 0 mudanças; 3 toques em 0,6 s = 1 mudança; com o painel aberto, 3 de 3). É regra do Android para quando não há mídia tocando (inferência, bate com o que se mediu); com música tocando, que é o uso real, o primeiro toque já vale. Por isso o roteiro dá um toque para abrir o painel, espera 1 s e só então dá os três que contam.
- Cada toque do roteiro é um processo `input` do adb, e o intervalo real entre dois deles varia ~±150 ms (medido: 12 ms e 265 ms para o mesmo comando). O roteiro repete os toques até 3 vezes enquanto o diário do serviço não tiver um `→ duplo` e um `→ lento`, e anota `N tentativa(s), mídia A → B`. Mais de uma tentativa é o emulador, não defeito da tela.
- Tecla física de verdade, tela apagada, troca de faixa num player, vibração, serviço morto pelo sistema, permissão de notificação e atualização só se provam no aparelho, com o APK do release.
- Fluidez das animações: o emulador desenha por software. O GIF mostra a ordem e o desenho, não a taxa de quadros.
