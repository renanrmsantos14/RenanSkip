---
name: verificar-servico
description: "Verifica o serviço em segundo plano do RenanSkip: toque duplo no volume, vigia que religa o serviço, registro de quedas (motivo dado pelo Android), requisitos do HyperOS na tela e o CI de PR. Use após mudar app/src/main/java/** (SkipService, BootReceiver, Quedas, Sistema, Diag, MainActivity), app/src/test/**, o AndroidManifest.xml, app/build.gradle, .github/workflows/ci.yml ou scripts/confere-na-vm.sh."
---
# Verificar serviço

## Cobre
- Código: `SkipService.java` (toque duplo, `sync`, `vigia`), `BootReceiver.java` (boot, atualização e alarme do vigia), `Quedas.java` (marca no Android e leitura do histórico de mortes), `Sistema.java` (economia, bateria, Autostart por app-op 10008, telas do HyperOS), `Diag.java`, `MainActivity.java` (requisitos e cartão Diagnóstico), `app/src/test/java/**`.
- CI: `.github/workflows/ci.yml` roda em todo PR (`./gradlew testDebugUnitTest assembleRelease`, sem keystore).

## Preparar ambiente
- VM cloud ou Linux com JDK 17+ e acesso ao Maven Central. Não precisa de Android SDK.
- O script guarda as bibliotecas em `~/.cache/renanskip-confere` (~140 MB na primeira vez; o Maven às vezes responde 429 e o script repete).

## Roteiro
1. `bash scripts/confere-na-vm.sh` → `[confere] compilou: N classes` e, no fim, `OK (N tests)`. Erro de compilação ou teste falhando aparece na saída e o script sai com código diferente de zero.
2. Mudou texto de queda (`Quedas.motivo`, `texto`, `duracao`, `resumo`, `em24h`): confira que `QuedasTest` cobre o caso novo; teste da JVM só pode tocar método que não chama o Android.
3. Push da branch e PR: o job `build` do `ci.yml` precisa ficar verde. É ele que roda o Gradle de verdade e o lint do release (`lintVitalRelease`), que a VM não roda.

## Casos de borda
- `Quedas.registrar` na primeira leitura (preferência `exit_seen` ainda não gravada; com o histórico vazio ela é gravada com 0 e a leitura seguinte já não é a primeira) importa todo o histórico do Android sem exigir a marca; depois só conta morte com a marca do serviço ligado.
- Morte com motivo "atualização do app" (`REASON_PACKAGE_UPDATED`) não conta como queda.
- `SkipService.sync` só agenda o vigia com a bateria liberada; sem ela o Android 12+ recusa religar em segundo plano e a recusa vai para o diagnóstico (`não religou via …`).
- `Sistema.autostart` devolve `null` fora do HyperOS/MIUI; a tela volta ao texto "Confira nas configurações.".

## Evidência obrigatória
- Saída do `scripts/confere-na-vm.sh` com `OK (N tests)`.
- Link do run verde do CI no PR.

## Limites
- A VM não roda o app: serviço vivo, vigia, leitura do Autostart, telas do HyperOS e o toque duplo só se provam no aparelho, com o APK do release (o merge na `main` publica e o app se atualiza).
- No aparelho (ainda não executado; ajuste este trecho na primeira vez): com a economia de energia ligada, use por um dia e copie o cartão Diagnóstico. Esperado: `Quedas: 0 em 24 h`, ou cada queda seguida de `serviço iniciou · via vigia` ou `via sistema`. `parada forçada` seguida de `via app` quer dizer que o vigia não cobre o caso e a correção é a configuração do HyperOS (bateria, Autostart, "Sem restrições", travar nos recentes).
- Leitura do histórico sem mudar o app: `adb shell dumpsys activity exit-info br.renan.renanskip`.
