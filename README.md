# RenanSkip

App Android mínimo (Java puro, sem dependências) para trocar de música com dois toques rápidos no botão de volume, com o celular bloqueado. Feito para o Poco X5 Pro (HyperOS/MIUI), funciona em Android 8+.

- Dois toques rápidos no **volume +** → próxima faixa
- Dois toques rápidos no **volume −** → faixa anterior
- Toque simples → só muda o volume, como sempre

## Como funciona
Com a tela bloqueada o Android não entrega a tecla de volume a apps comuns, mas o volume de mídia continua mudando e o sistema avisa (`VOLUME_CHANGED_ACTION`). Dois passos na mesma direção com até 250 ms entre eles contam como toque duplo: o app envia `MEDIA_NEXT`/`MEDIA_PREVIOUS`, vibra (1x próxima, 2x anterior) e devolve o volume ao valor de antes do primeiro toque. Vale igual com a tela acesa, no AOD ou 100% apagada.

O "anterior" manda dois comandos quando a faixa provavelmente já passou de 3 s (os players recomeçam a faixa no primeiro). No volume máximo, + não gera mudança e não dispara (o mesmo vale para − no volume zero).

O modo "segurar" com o ouvinte de toque longo do sistema (`setOnVolumeKeyLongPressListener`, liberado pelo ADB) foi removido: com a tela 100% apagada o HyperOS não gera auto-repetição, então o gesto passou a ser sempre o toque duplo.

A tentativa com `MediaSession` remota (v0.0.3–v0.0.5) não recebeu as teclas no HyperOS com a tela bloqueada e foi descartada.

## Serviço vivo com economia de energia
O HyperOS encerra apps em segundo plano, mais ainda com a economia de energia ligada. O que o app faz:
- **Vigia:** com a bateria liberada, um alarme a cada 10 a 18 min religa o serviço se o processo morreu. Não cobre a "parada forçada" do sistema: nela o Android apaga os alarmes e o serviço só volta quando o app é aberto.
- **Quedas:** ao voltar, o serviço lê do Android por que o processo morreu (Android 11+) e mostra no cartão Diagnóstico a hora, o motivo e quanto tempo ficou parado. A linha "serviço iniciou" diz quem religou (`via app`, `vigia`, `sistema`, `boot` ou `atualização`) e o estado da economia, da bateria e do Autostart.
- **Requisitos:** a tela avisa quando a economia está ligada sem a bateria liberada, lê o Autostart do HyperOS e abre direto as telas de Autostart e de economia do app.

## Build e instalação
```bash
JAVA_HOME=~/dev/jdk17 ./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
`local.properties` com `sdk.dir` é local (não versionado).

## Releases e atualização automática
Cada push na `main` (exceto só `.md`) roda `.github/workflows/apk.yml`: versão `0.0.<run_number>`, APK assinado com a chave fixa (secrets `KEYSTORE_BASE64` e `KEYSTORE_PASSWORD`) e publicado no GitHub Releases com `.apk.sha256`.
O app procura versão nova ao abrir (botão "Atualizar para vX") e o serviço confere a cada 6 h e notifica. Baixa, confere o SHA-256 e abre o instalador do Android.

Chave local: `~/.android-keys/renanskip-release.keystore` (+ `.password`). Sem ela, quem já instalou não recebe mais atualização. O APK debug local tem outra assinatura: desinstale antes de instalar o da Release.

## No celular (HyperOS/MIUI)
1. Abra o app, ative e permita notificações.
2. "Bateria sem restrições" → Liberar.
3. "Economia do HyperOS" → Abrir → Sem restrições. Na tela de recentes, segure o app e trave (cadeado).
4. "Autostart" → Abrir → ligado.

Ajuste fino de sensibilidade: constantes `REPEAT_MS` e `REPEATS_TO_FIRE` em `SkipService.java`.
