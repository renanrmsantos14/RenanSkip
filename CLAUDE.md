# RenanSkip

App Android em Java (Gradle 8.9, AGP 8.7.3, compileSdk 34, JDK 17). Cada push na `main` que não seja só `.md` gera e publica um APK assinado (`.github/workflows/apk.yml`). Push em branch `claude/**`, `feat/**` ou `fix/**` que mexe no app roda a "Prova de UI" (`.github/workflows/ui-proof.yml`): compila o APK debug, percorre as telas num emulador (`tools/ui-proof/roteiro.sh`) e comenta os prints e o GIF no PR. Visual: `DESIGN.md`.

## Ambiente cloud

- Use o ambiente "Padrão" de claude.ai/code, sem variável nem segredo. O hook SessionStart (`.claude/hooks/session-start.sh`) roda `scripts/cloud-setup.sh` só na nuvem e grava o log em `/tmp/cloud-setup.log`. Se falhar, a sessão continua e mostra `[cloud-setup] FALHOU`.
- JDK: aproveita o Java 17–22 que a imagem já traz (OpenJDK 21, segundo a doc). Sem ele, baixa o Temurin 17 de `api.adoptium.net`, que fica fora da lista padrão de domínios.
- Android SDK: o cmdline-tools e os pacotes `platforms;android-34` e `build-tools;34.0.0` ocupam ~450 MB e vêm de `dl.google.com`. Esse domínio não está na lista padrão de domínios do ambiente cloud nem na lista de CDNs bloqueados da skill `preparar-nuvem`. Sem acesso a ele, o setup segue sem SDK e avisa. A VM então serve só para ler e editar código. Para ter SDK, inclua `dl.google.com` nos domínios do ambiente.
- Gradle 8.9 vem de `services.gradle.org` e o AGP de `maven.google.com`, os dois liberados.
- Não há teste de unidade no repo. Compilar (`./gradlew assembleDebug`) e o lint ficam "não verificado na nuvem" até rodarem numa sessão real.
- Ainda sem prova na VM real: se o Java/Gradle passa pelo proxy da VM (o Java não lê `HTTPS_PROXY`).
- Não verificável na nuvem: o APK no aparelho, o serviço de acessibilidade, a sobreposição de tela, a permissão concedida por `adb`, as teclas de volume com a tela apagada, o aviso de atualização e o instalador. A prova é o APK do release instalado no aparelho.
- Proibido na nuvem: `assembleRelease`, assinar APK, criar ou decodificar keystore, `gh release`, criar tag, push direto na `main` e disparar o `apk.yml`. Keystore e senhas existem só como secrets do GitHub Actions; `local.properties` nunca entra no git.
- App Android, sem dev server nem porta.
- Roda na VM: ainda nada provado na VM real (a prova só sai depois do merge). Num Linux limpo local, em 10/12/2026, passaram JDK 17, Android SDK 34 e `./gradlew --version` (Gradle 8.9).
- Verificação: skill `verificar-ambiente-cloud`.

## Nesta máquina

Gradle pesado (`assemble`, `build`, `lint`, `test`) não roda aqui: o lugar dele é o CI. O teste do setup é `bash scripts/testa-cloud-setup.sh` (baixa ~900 MB; rode em segundo plano).
