#!/bin/bash
# Mac 터미널에서 실행: bash ~/AndroidStudioProjects/replay-health-android/scripts/crashes.sh
# 폰에 남은 크래시 기록을 captures/crashes.txt 로 가져온다 (디버그 빌드만 가능).
# 함께 시스템 크래시 로그(logcat crash 버퍼)도 붙인다.
cd "$(dirname "$0")/.." || exit 1
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
PKG=com.hill2play.replayhealth
OUT=captures/crashes.txt
mkdir -p captures
{
  echo "=== $(date) ==="
  echo "--- 앱이 남긴 기록 (files/crashes) ---"
  "$ADB" exec-out run-as $PKG sh -c 'for f in files/crashes/crash-*.txt; do [ -f "$f" ] && { echo "### $f"; cat "$f"; echo; }; done' 2>&1
  echo
  echo "--- 시스템 crash 버퍼 (이 앱) ---"
  "$ADB" logcat -d -b crash 2>/dev/null | grep -A40 "Process: $PKG" | head -400
} > "$OUT"
echo "저장했어요: $OUT ($(grep -c '^### ' "$OUT")건)"
