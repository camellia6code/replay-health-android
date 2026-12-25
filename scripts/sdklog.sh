#!/bin/bash
# Mac 터미널에서 실행: bash ~/AndroidStudioProjects/replay-health-android/scripts/sdklog.sh
# 앱을 새로 시작하고, 화면을 둘러본 뒤 Enter를 누르면 Samsung Health Data SDK 호출 기록을
# captures/sdk-log.txt 에 저장한다.
cd "$(dirname "$0")/.." || exit 1
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
PKG=com.hill2play.replayhealth
OUT=captures/sdk-log.txt
mkdir -p captures

"$ADB" logcat -c
"$ADB" shell am force-stop $PKG
"$ADB" shell am start -n $PKG/.MainActivity >/dev/null
echo "앱을 다시 시작했어요. 홈 → 그날 다시 보기, 탐색에서 날짜 하나 열기까지 해 본 뒤 Enter를 누르세요."
read -r

PID=$("$ADB" shell pidof $PKG | tr -d '\r')
SH_PID=$("$ADB" shell pidof com.sec.android.app.shealth | tr -d '\r')
{
  echo "=== $(date) ==="
  echo "앱 PID: $PID / Samsung Health PID: ${SH_PID:-실행 안 됨}"
  "$ADB" shell dumpsys package com.sec.android.app.shealth | grep -m1 versionName
  echo
  echo "=== 1. 앱이 남긴 SDK 호출 기록 (RH-SDK) ==="
  "$ADB" logcat -d -v time -s RH-SDK
  echo
  echo "=== 2. 앱 프로세스의 SDK 내부 로그 (com.samsung.android.sdk.health) ==="
  [ -n "$PID" ] && "$ADB" logcat -d -v time --pid="$PID" | grep -iE "health|sdk" | grep -v "RH-SDK" | head -100
  echo
  echo "=== 3. Samsung Health 쪽에서 우리 앱을 언급한 로그 ==="
  "$ADB" logcat -d -v time | grep -i "$PKG" | grep -viE "ActivityTaskManager|WindowManager|InputDispatcher" | head -100
  echo
  echo "=== 4. 앱 저장 파일 (디버그 빌드만) ==="
  "$ADB" shell run-as $PKG ls -l databases shared_prefs 2>&1
} > "$OUT" 2>&1
echo "저장: $OUT ($(wc -l < "$OUT") 줄)"
