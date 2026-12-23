#!/bin/bash
# Mac 터미널에서 실행: bash ~/AndroidStudioProjects/replay-health-android/scripts/build.sh
# Android Studio 내장 JDK로 빌드·단위 테스트를 돌리고, 연결된 기기(폰/에뮬레이터)가 있으면 설치·실행한다.
# 결과는 build.log 에 남는다.
cd "$(dirname "$0")/.." || exit 1
export JAVA_HOME="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
{
  echo "=== $(date) ==="
  ./gradlew --no-configuration-cache :app:assembleDebug :app:testDebugUnitTest
  STATUS=$?
  echo "=== gradle exit: $STATUS ==="
  if [ $STATUS -eq 0 ] && [ -x "$ADB" ]; then
    echo "=== devices ==="; "$ADB" devices -l
    if "$ADB" get-state >/dev/null 2>&1; then
      "$ADB" install -r app/build/outputs/apk/debug/app-debug.apk && \
      "$ADB" shell am start -n com.hill2play.replayhealth/.MainActivity
    else
      echo "연결된 기기 없음: Android Studio Device Manager에서 에뮬레이터를 켜거나 폰을 USB로 연결하세요."
    fi
  fi
} 2>&1 | tee build.log
