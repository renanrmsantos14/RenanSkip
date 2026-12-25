---
name: verificar-servico
description: "Verifica o serviço em segundo plano do RenanSkip: toque duplo no volume, vigia que religa o serviço, registro de quedas (motivo dado pelo Android), requisitos do HyperOS na tela e o CI de PR (build e prova no emulador). Use após mudar app/src/main/java/** (SkipService, BootReceiver, Quedas, Sistema, Diag, MainActivity), app/src/test/**, o AndroidManifest.xml, app/build.gradle, .github/workflows/ci.yml, scripts/confere-na-vm.sh, scripts/prova-emulador.sh ou scripts/prova-do-log.sh."
---
# Verificar serviço

## Cobre
- Código: `SkipService.java` (toque duplo, `sync`, `vigia`), `BootReceiver.java` (boot, atualização e alarme do vigia), `Quedas.java` (marca no Android e leitura do histórico de mortes), `Sistema.java` (economia, bateria, Autostart por app-op 10008, telas do HyperOS), `Diag.java`, `HomePage.java` (requisitos) e `LogPage.java` (quadro de quedas e registro), `app/src/test/java/**`.
- CI: `.github/workflows/ci.yml` roda em todo PR, com dois jobs: `build` (`./gradlew testDebugUnitTest assembleRelease`, sem keystore) e `emulador` (APK de debug num Android 14 puro, roteiro `scripts/prova-emulador.sh`).

## Preparar ambiente
- VM cloud ou Linux com JDK 17+ e acesso ao Maven Central. Não precisa de Android SDK.
- O script guarda as bibliotecas em `~/.cache/renanskip-confere` (~140 MB na primeira vez; o Maven às vezes responde 429 e o script repete).
- A prova no emulador só roda no GitHub Actions (precisa de KVM). Para ler o resultado basta o `gh`.

## Roteiro
1. `bash scripts/confere-na-vm.sh` → `[confere] compilou: N classes` e, no fim, `OK (N tests)`. Erro de compilação ou teste falhando aparece na saída e o script sai com código diferente de zero.
2. Mudou texto de queda (`Quedas.motivo`, `texto`, `duracao`, `resumo`, `em24h`): confira que `QuedasTest` cobre o caso novo; teste da JVM só pode tocar método que não chama o Android.
3. Push da branch e PR: o job `build` precisa ficar verde. É ele que roda o Gradle de verdade e o lint do release (`lintVitalRelease`), que a VM não roda.
4. Job `emulador` verde. No log dele, nesta ordem: `ok: serviço em primeiro plano`, `ok: início registrado com quem ligou e o estado do aparelho`, `ok: serviço de volta depois de matar o processo`, `ok: queda registrada com motivo e tempo parado`, `ok: início registrado como religado pelo sistema`, `ok: serviço parado`, `ok: alarme do vigia agendado`, `ok: serviço religado pelo caminho do vigia`, `ok: troca da economia registrada` e a linha `Economia ligada, bateria sem liberação, processo morto: o serviço voltou.` (essa última só anota; não reprova).
5. Prints e registros: `bash scripts/prova-do-log.sh <id do job> <pasta>` (o id é o número no fim da URL do check `emulador`). Saem `1-ativado.png`, `2-depois-da-queda.png` (aba Início, linha Serviço com "Caiu 1× em 24 h."), `3-registro.png` (aba Registro: quadro "Quedas: 1 em 24 h", a linha com a etiqueta "queda" e o "serviço iniciou" com `via sistema`), `4-economia-sem-liberacao.png` ("Economia de energia ligada: o sistema encerra o app." em vermelho, com o botão Liberar), `5-depois-sem-liberacao.png`, `diag.txt`, `quedas.txt`, `logcat.txt` e `resumo.txt`. Abra cada PNG antes de dizer que passou.

## Casos de borda
- `Quedas.registrar` na primeira leitura (preferência `exit_seen` ainda não gravada; com o histórico vazio ela é gravada com 0 e a leitura seguinte já não é a primeira) importa todo o histórico do Android sem exigir a marca; depois só conta morte com a marca do serviço ligado.
- Morte com motivo "atualização do app" (`REASON_PACKAGE_UPDATED`) não conta como queda.
- `SkipService.sync` só agenda o vigia com a bateria liberada; sem ela o Android 12+ recusa religar em segundo plano e a recusa vai para o diagnóstico (`não religou via …`).
- `Sistema.autostart` devolve `null` fora do HyperOS/MIUI; a linha Autostart fica sem nota, só com o botão "Abrir".
- O Android repete o aviso de economia de energia quando só a política muda (no emulador, a cada `uiautomator dump`); o serviço registra "economia de energia ligou/desligou" só quando o estado troca.
- No emulador puro (Android 14), o serviço morto com economia ligada e sem bateria liberada voltou sozinho em ~1 s, sem `ForegroundServiceStartNotAllowedException`. No HyperOS isso não foi provado.

## Evidência obrigatória
- Saída do `scripts/confere-na-vm.sh` com `OK (N tests)`.
- Link do run verde do CI no PR e os prints do job `emulador` (mudou tela: recortes em `docs/features/<slug>/prints/`).

## Limites
- O emulador é Android 14 sem HyperOS: Autostart, a tela "Economia do HyperOS", o encerramento agressivo do HyperOS e o toque duplo com um player de verdade só se provam no aparelho, com o APK do release (o merge na `main` publica e o app se atualiza).
- A VM cloud não baixa o artefato do Actions (o host do arquivo é barrado); por isso o roteiro despeja as provas no log e o `prova-do-log.sh` as recria. O artefato `prova-emulador` continua no run, para quem abre pelo GitHub.
- Armadilhas do roteiro do emulador: `am stopservice` devolve erro mesmo quando para o serviço; `cmd power set-mode 1` só vale depois de `cmd battery unplug`; a imagem `google_apis` trava o launcher ao ligar ("Pixel Launcher isn't responding" por cima do app), por isso o job usa a imagem `default` e o `abre` dispensa o aviso.
- No aparelho (ainda não executado; ajuste este trecho na primeira vez): com a economia de energia ligada, use por um dia e copie a aba Registro (botão Copiar). Esperado: `Quedas: 0 em 24 h`, ou cada queda seguida de `serviço iniciou · via vigia` ou `via sistema`. `parada forçada` seguida de `via app` quer dizer que o vigia não cobre o caso e a correção é a configuração do HyperOS (bateria, Autostart, "Sem restrições", travar nos recentes).
- Leitura do histórico sem mudar o app: `adb shell dumpsys activity exit-info br.renan.renanskip`.
