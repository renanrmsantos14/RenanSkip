#!/usr/bin/env bash
# Confere o app sem Android SDK (VM cloud não alcança dl.google.com): compila com javac contra
# o android-all do Robolectric (Maven Central) e roda os testes da JVM. Não gera APK nem roda
# o lint: isso fica no CI do PR (.github/workflows/ci.yml).
set -euo pipefail

RAIZ="$(cd "$(dirname "$0")/.." && pwd)"
LIBS="${XDG_CACHE_HOME:-$HOME/.cache}/renanskip-confere"
SAIDA="$(mktemp -d)"
trap 'rm -rf "$SAIDA"' EXIT
MAVEN=https://repo1.maven.org/maven2

baixa() { # destino, caminho no Maven Central; repete porque o Maven responde 429 de vez em quando
  [ -s "$LIBS/$1" ] && return 0
  mkdir -p "$LIBS"
  curl -fsSL -m 300 --retry 4 --retry-delay 10 -o "$LIBS/$1.parcial" "$MAVEN/$2"
  mv "$LIBS/$1.parcial" "$LIBS/$1"
}
baixa android-all.jar org/robolectric/android-all/14-robolectric-10818077/android-all-14-robolectric-10818077.jar
baixa junit.jar junit/junit/4.13.2/junit-4.13.2.jar
baixa hamcrest.jar org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar

# O Gradle gera o BuildConfig; aqui basta um com os mesmos campos.
mkdir -p "$SAIDA/stub/br/renan/renanskip" "$SAIDA/main" "$SAIDA/test"
cat > "$SAIDA/stub/br/renan/renanskip/BuildConfig.java" <<'JAVA'
package br.renan.renanskip;
public final class BuildConfig {
    public static final String VERSION_NAME = "0.0.0";
    public static final String BUILD_TIME = "01/01/2026 00:00";
}
JAVA

unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
JAVAC=(javac -nowarn -Xlint:-options -source 17 -target 17)
mapfile -t FONTES < <(find "$RAIZ/app/src/main/java" "$SAIDA/stub" -name '*.java')
"${JAVAC[@]}" -cp "$LIBS/android-all.jar" -d "$SAIDA/main" "${FONTES[@]}"
echo "[confere] compilou: $(find "$SAIDA/main" -name '*.class' | wc -l) classes"

mapfile -t TESTES < <(find "$RAIZ/app/src/test/java" -name '*.java')
"${JAVAC[@]}" -cp "$SAIDA/main:$LIBS/junit.jar" -d "$SAIDA/test" "${TESTES[@]}"
mapfile -t CLASSES < <(cd "$RAIZ/app/src/test/java" && find . -name '*Test.java' | sed 's#^\./##; s#\.java$##; s#/#.#g')
# Sem o android-all na execução: teste da JVM só pode tocar lógica que não chama o Android.
java -cp "$SAIDA/main:$SAIDA/test:$LIBS/junit.jar:$LIBS/hamcrest.jar" org.junit.runner.JUnitCore "${CLASSES[@]}"
