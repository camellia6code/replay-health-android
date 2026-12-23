#!/bin/bash
# 연결된 폰 화면을 캡처해 프로젝트의 captures/ 폴더에 저장한다.
# 사용: bash ~/AndroidStudioProjects/replay-health-android/scripts/screencap.sh
cd "$(dirname "$0")/.." || exit 1
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
mkdir -p captures
OUT="captures/screen-$(date +%H%M%S).png"
"$ADB" exec-out screencap -p > "$OUT" && echo "저장: $OUT"
