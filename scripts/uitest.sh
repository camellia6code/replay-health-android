#!/bin/bash
# UI 자동 테스트(A·B 흐름, "이전" 규칙)를 연결된 폰에서 실행한다.
# 실행: bash ~/AndroidStudioProjects/replay-health-android/scripts/uitest.sh
#
# Gradle의 connectedAndroidTest 는 끝나면 앱을 지워 폰의 엽서·설정이 사라진다.
# 그래서 앱과 테스트 APK를 덮어 설치(-r)한 뒤 직접 실행한다. 테스트는 가짜 저장소를 써서 실제 데이터를 건드리지 않는다.
cd "$(dirname "$0")/.." || exit 1
export JAVA_HOME="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
PKG=com.hill2play.replayhealth
OUT=captures/uitest.txt
mkdir -p captures

LOG=captures/uitest-build.log
./gradlew --no-configuration-cache :app:assembleDebug :app:assembleDebugAndroidTest > "$LOG" 2>&1
if [ $? -ne 0 ]; then
  grep -E "^e: |What went wrong|Could not|> " "$LOG" | head -20
  echo "빌드 실패 — 테스트를 실행하지 않았어요. 전체 기록: $LOG"
  exit 1
fi
echo "빌드 성공"
"$ADB" install -r -t app/build/outputs/apk/debug/app-debug.apk | tail -1
"$ADB" install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk | tail -1
echo "테스트 실행 중… (1~2분)"
"$ADB" shell am instrument -w -r "$PKG.test/$PKG.HiltTestRunner" > "$OUT" 2>&1
grep -E "^OK|^FAILURES|Tests run|INSTRUMENTATION_STATUS: (test|stack)=" "$OUT" | grep -v "stack=$" | head -20
echo "전체 결과: $OUT"
# 테스트가 앱 프로세스를 바꿔 놓았으니 정상 앱으로 다시 띄운다.
"$ADB" shell am force-stop $PKG
"$ADB" shell am start -n $PKG/.MainActivity >/dev/null
