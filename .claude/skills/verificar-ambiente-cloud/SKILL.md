---
name: verificar-ambiente-cloud
description: "Verifica o preparo da VM das sessões cloud do Claude Code no RenanSkip: hook SessionStart (.claude/hooks/session-start.sh + .claude/settings.json) que roda scripts/cloud-setup.sh (JDK 17, Android SDK do compileSdk, Gradle do wrapper). Use após mudar esses arquivos, scripts/testa-cloud-setup.sh, o .gitignore de .claude/, gradle/wrapper/gradle-wrapper.properties, o compileSdk do app/build.gradle, a versão do JDK no .github/workflows/apk.yml ou a seção 'Ambiente cloud' do CLAUDE.md."
---
# Verificar ambiente cloud

## Cobre
- Código: `scripts/cloud-setup.sh`, `.claude/hooks/session-start.sh`, `.claude/settings.json` (SessionStart, matcher `startup|resume|clear|compact`, timeout 600 s), `scripts/testa-cloud-setup.sh`, `.gitignore` (exceções de `.claude/`), `.gitattributes`.
- Como funciona: o setup script do ambiente "Padrão" em claude.ai/code fica vazio; o hook roda o `cloud-setup.sh` só com `CLAUDE_CODE_REMOTE=true`, grava em `/tmp/cloud-setup.log` e nunca trava a sessão. O script reaproveita um Java 17 do sistema ou baixa o Temurin 17 (api.adoptium.net → GitHub) para `~/.local/jdk-17`; baixa o Android cmdline-tools e instala `platforms;android-<compileSdk>` e `build-tools;<compileSdk>.0.0` (dl.google.com) em `~/android-sdk`; grava `JAVA_HOME`, `PATH` e `ANDROID_HOME` no `$CLAUDE_ENV_FILE`; termina com `./gradlew --version` (baixa o Gradle de services.gradle.org). Não compila nada.

## Roteiro A — Linux limpo fora da VM (qualquer máquina Linux, sem root nem Docker)
Baixa ~600 MB (estimativa): rode em segundo plano.
```bash
git add -N .   # arquivos novos entram na cópia testada
bash scripts/testa-cloud-setup.sh
```
Esperado:
- `run1 exit=0 | [cloud-setup] Pronto. JDK 17, Android SDK 34 e Gradle 8.9.` e `run2 exit=0 | ... Pronto. ...`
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
- `java -version` → 17 e `echo $ANDROID_HOME` preenchido, sem ajuste manual.
- Tempo do hook abaixo dos 600 s do timeout (veja o horário das linhas do log ou cronometre).
- Opcional, só se a máquina da VM aguentar: `./gradlew assembleDebug` (nunca `assembleRelease`). Até isso passar na VM, compilar fica "não verificado na nuvem".

## Armadilhas conhecidas
- Variáveis e PATH só chegam ao shell da sessão pelo `$CLAUDE_ENV_FILE`; o `~/.bashrc` não é lido.
- `sdkmanager` cria a pasta do pacote antes de terminar: o script usa o `package.xml` como prova de instalação completa.
- `ANDROID_HOME` da imagem em pasta sem escrita: o script cai para `~/android-sdk`.
- Outras sessões testam ao mesmo tempo: pastas temporárias sempre com o sufixo `renanskip`; nunca mate processo por nome.

## Evidência obrigatória
- Saída do roteiro A (ou B) no PR ou em `.verificacao/<data>-<branch>/hook.log`.

## Limites
- Não verificável na nuvem: APK no aparelho, serviço de acessibilidade, sobreposição de tela, permissões via `adb`, teclas de volume com a tela apagada, aviso de atualização e instalador. A prova é o APK do release instalado no Poco.
- Release, assinatura e keystore só no CI (`.github/workflows/apk.yml`).
