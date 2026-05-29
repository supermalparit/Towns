#!/usr/bin/env bash
# Towns launcher (bash)
#
# Usage:
#   ./run.sh           # run the packaged jar (builds if missing)
#   ./run.sh --source  # run from sources via mvn exec:java
#   ./run.sh --build   # force clean rebuild first
#
# Requirements: JDK 21 in PATH or $JAVA_HOME, Maven on PATH.
# Assets (data/graphics, data/audio) must live under src/.

set -euo pipefail

repo_root="$(cd "$(dirname "$0")" && pwd)"
jar="$repo_root/target/towns-15.0.0-SNAPSHOT.jar"
natives="$repo_root/target/natives"
src_dir="$repo_root/src"

mode_source=0
mode_build=0
for arg in "$@"; do
    case "$arg" in
        --source) mode_source=1 ;;
        --build)  mode_build=1 ;;
        -h|--help)
            sed -n '1,12p' "$0" | sed 's/^# \{0,1\}//'
            exit 0 ;;
    esac
done

# Locate Java 21
if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/java" ]]; then
    java="$JAVA_HOME/bin/java"
elif command -v java >/dev/null; then
    java="$(command -v java)"
else
    echo "java not found. Install JDK 21 and set JAVA_HOME." >&2
    exit 1
fi

ver="$("$java" -version 2>&1 | head -n1)"
major="$(echo "$ver" | sed -E 's/.*"([0-9]+).*/\1/')"
if [[ -z "$major" || "$major" -lt 21 ]]; then
    echo "JDK 21+ required, found: $ver" >&2
    exit 1
fi

build() {
    command -v mvn >/dev/null || { echo "Maven not on PATH. See SETUP.md." >&2; exit 1; }
    cd "$repo_root"
    if (( mode_build )); then
        mvn clean package -DskipTests
    else
        mvn -q package -DskipTests
    fi
}

# Asset sanity check
[[ -d "$src_dir/data/graphics" ]] || echo "WARN: src/data/graphics missing — rendering will be broken (see SETUP.md §2)." >&2
[[ -d "$src_dir/data/audio"    ]] || echo "WARN: src/data/audio missing — audio will be silent." >&2

if (( mode_source )); then
    command -v mvn >/dev/null || { echo "Maven not on PATH for --source." >&2; exit 1; }
    cd "$repo_root"
    exec mvn exec:java
fi

if (( mode_build )) || [[ ! -f "$jar" || ! -d "$natives" ]]; then build; fi

cd "$src_dir"
exec "$java" \
    "-Djava.library.path=$natives" \
    "-Dorg.lwjgl.librarypath=$natives" \
    "--enable-native-access=ALL-UNNAMED" \
    -jar "$jar"
