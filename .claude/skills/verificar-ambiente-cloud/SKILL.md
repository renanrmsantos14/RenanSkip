---
name: verificar-ambiente-cloud
description: "Verifica o preparo da VM das sessões cloud do Claude Code no RenanSkip: hook SessionStart (.claude/hooks/session-start.sh + .claude/settings.json) que roda scripts/cloud-setup.sh (JDK 17–22, Android SDK do compileSdk, Gradle do wrapper). Use após mudar esses arquivos, scripts/testa-cloud-setup.sh, o .gitignore de .claude/, gradle/wrapper/gradle-wrapper.properties, o compileSdk do app/build.gradle, a versão do JDK no .github/workflows/apk.yml ou a seção 'Ambiente cloud' do CLAUDE.md."
---
# Verificar ambiente cloud

## Cobre
- Código: `scripts/cloud-setup.sh`, `.claude/hooks/session-start.sh`, `.claude/settings.json` (SessionStart, matcher `startup|resume|clear|compact`, timeout 600 s), `scripts/testa-cloud-setup.sh`, `.gitignore` (exceções de `.claude/`), `.gitattributes`.
- Como funciona: o setup script do ambiente "Padrão" em claude.ai/code fica vazio; o hook roda o `cloud-setup.sh` só com `CLAUDE_CODE_REMOTE=true`, grava em `/tmp/cloud-setup.log` e nunca trava a sessão. O script reaproveita o Java 17–22 do sistema (a imagem cloud traz OpenJDK 21) ou baixa o Temurin 17 (api.adoptium.net → GitHub) para `~/.local/jdk-17`; se `dl.google.com` responde, baixa o Android cmdline-tools e instala `platforms;android-<compileSdk>` e `build-tools;<compileSdk>.0.0` em `~/android-sdk`, senão segue sem SDK e avisa; grava `JAVA_HOME`, `PATH` e `ANDROID_HOME` no `$CLAUDE_ENV_FILE`; termina com `./gradlew --version` (baixa o Gradle de services.gradle.org). Não compila nada.

## Roteiro A — Linux limpo fora da VM (qualquer máquina Linux, sem root nem Docker)
Baixa ~900 MB (medido em 10/12/2026: JDK 319 MB, SDK 447 MB, Gradle 145 MB; rodada repetida ~3 min): rode em segundo plano.
```bash
git add -N .   # arquivos novos entram na cópia testada
bash scripts/testa-cloud-setup.sh
```
Esperado:
- `run1 exit=0 | [cloud-setup] Pronto. JDK 17, Android SDK 34 e Gradle 8.9.` e `run2 exit=0 | ... Pronto. ...`
- `sem dl.google.com exit=0 | [cloud-setup] Pronto. JDK 17, sem Android SDK (dl.google.com inacessível) e Gradle 8.9.`
- `run2 downloads: 0` (idempotente) e `env file (linhas por chave): 1 android; 1 java;`
- `shell novo: openjdk version "17..." ANDROID_HOME=/tmp/cloud-renanskip-.../home/android-sdk`
- `hook exit=0 | [cloud-setup] Pronto. ...`
- `hook sem CLAUDE_CODE_REMOTE exit=0 | saída: 0 bytes`
- `hook com falha forçada exit=0 | [cloud-setup] FALHOU (exit 127)...` (a sessão não trava)
- `segredos nos logs: 0`
Depois apague a pasta `/tmp/cloud-renanskip-*` indicada na última linha.
Se o host já tiver Java 17 em `/usr/bin`, o run1 não mostra `Baixando Temurin 17` e o download do JDK fica sem teste: confira em `r1.out`.

## Roteiro B — definitivo, numa sessão cloud nova (depois do merge na `main`)
Só a `main` vale para sessões novas. Sessão no ambiente "Padrão", somente leitura; não rode o `cloud-setup.sh` nem ajuste o PATH à mão:
- `/tmp/cloud-setup.log` termina em `[cloud-setup] Pronto.`, sem `ERRO`/`FALHOU`.
- `java -version` → 17 a 22 (a imagem traz 21), sem ajuste manual.
- A linha `Pronto.` diz `Android SDK 34` (então `echo $ANDROID_HOME` preenchido) ou `sem Android SDK (dl.google.com inacessível)`; registre qual. Para ter SDK, inclua `dl.google.com` nos domínios do ambiente (decisão do Renan).
- Tempo do hook abaixo dos 600 s do timeout (veja o horário das linhas do log ou cronometre).
- Opcional, só se a máquina da VM aguentar: `./gradlew assembleDebug` (nunca `assembleRelease`). Até isso passar na VM, compilar fica "não verificado na nuvem".

## Armadilhas conhecidas
- Variáveis e PATH só chegam ao shell da sessão pelo `$CLAUDE_ENV_FILE`; o `~/.bashrc` não é lido.
- `sdkmanager` cria a pasta do pacote antes de terminar: o script usa o `package.xml` como prova de instalação completa.
- `ANDROID_HOME` da imagem em pasta sem escrita: o script cai para `~/android-sdk`.
- O Java ignora `$HOME` (usa a pasta do usuário no passwd): sem `GRADLE_USER_HOME`, o teste reaproveita o `~/.gradle` real e não prova o download do Gradle.
- `sdkmanager` aborta com `HTTP_PROXY` vazio ("no protocol"): repasse variável de proxy só quando existe.
- Lista padrão de domínios do ambiente cloud (doc `code.claude.com/docs/en/cloud-environments`, conferida em 10/12/2026): tem `services.gradle.org`, `maven.google.com` e `*.githubusercontent.com`; não tem `dl.google.com` nem `api.adoptium.net`.
- Outras sessões testam ao mesmo tempo: pastas temporárias sempre com o sufixo `renanskip`; nunca mate processo por nome.

## Evidência obrigatória
- Saída do roteiro A (ou B) no PR ou em `.verificacao/<data>-<branch>/hook.log`.

## Limites
- Não verificável na nuvem: APK no aparelho, serviço de acessibilidade, sobreposição de tela, permissões via `adb`, teclas de volume com a tela apagada, aviso de atualização e instalador. A prova é o APK do release instalado no Poco.
- Release, assinatura e keystore só no CI (`.github/workflows/apk.yml`).
