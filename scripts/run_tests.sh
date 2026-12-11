#!/usr/bin/env bash
# FoxModelLoader canonical test entry — Hermes 验证检测识别此命令（scripts/run_tests.sh）。
# 用法（在仓库根目录）: bash scripts/run_tests.sh [fabric|neoforge|all]
# 单一仓库同时承载 Fabric 与 NeoForge，默认两个加载器都跑。
set -u
ORIG_PATH="$PATH"

case "$(basename "$PWD")" in
  *1.21.1*)
    # Gradle wrapper 8.12.1 需要 JDK21
    export JAVA_HOME="C:\\Program Files\\Eclipse Adoptium\\jdk-21.0.13.9-hotspot"
    export PATH="/c/Program Files/Eclipse Adoptium/jdk-21.0.13.9-hotspot/bin:$ORIG_PATH"
    ;;
  *)
    # Gradle wrapper 9.x 使用 Java 25
    export JAVA_HOME="C:\\Program Files\\Eclipse Adoptium\\jdk-25.0.5.8-hotspot"
    export PATH="/c/Program Files/Eclipse Adoptium/jdk-25.0.5.8-hotspot/bin:$ORIG_PATH"
    ;;
esac

TARGET="${1:-all}"
case "$TARGET" in
  fabric)   TASKS=":fabric:test" ;;
  neoforge) TASKS=":neoforge:test" ;;
  *)        TASKS=":fabric:test :neoforge:test" ;;
esac

OUT=$(./gradlew $TASKS --console=plain 2>&1)
RC=$?
echo "$OUT" | tail -25
if [ $RC -eq 0 ]; then
  TS=0
  FS=0
  for R in fabric/build/test-results/test neoforge/build/test-results/test build/test-results/test; do
    [ -d "$R" ] || continue
    A=$(grep -hoE 'tests="[0-9]+"' $R/TEST-*.xml 2>/dev/null | grep -oE '[0-9]+' | awk '{s+=$1} END{print s+0}')
    B=$(grep -hoE 'failures="[0-9]+"' $R/TEST-*.xml 2>/dev/null | grep -oE '[0-9]+' | awk '{s+=$1} END{print s+0}')
    TS=$((TS + A))
    FS=$((FS + B))
  done
  echo "SPM_TESTS tests=$TS failures=$FS"
else
  echo "SPM_TESTS FAILED (rc=$RC)"
fi
exit $RC
