#!/bin/bash
# 글자 크기 200% 점검: 폰의 글자 크기를 잠시 2.0배로 바꾸고, 원하는 화면마다 캡처한 뒤 원래대로 되돌린다.
# 실행: bash ~/AndroidStudioProjects/replay-health-android/scripts/qa-fontscale.sh [배율, 기본 2.0]
cd "$(dirname "$0")/.." || exit 1
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
PKG=com.hill2play.replayhealth
SCALE="${1:-2.0}"
mkdir -p captures

ORIG=$("$ADB" shell settings get system font_scale | tr -d '\r')
[ -z "$ORIG" ] || [ "$ORIG" = "null" ] && ORIG=1.0
restore() { "$ADB" shell settings put system font_scale "$ORIG"; echo "글자 크기를 원래대로($ORIG) 되돌렸어요."; }
trap restore EXIT

"$ADB" shell settings put system font_scale "$SCALE"
"$ADB" shell am force-stop $PKG
"$ADB" shell am start -n $PKG/.MainActivity >/dev/null
echo "글자 크기 ${SCALE}배로 앱을 다시 띄웠어요."
n=1
while true; do
  read -r -p "확인할 화면을 띄운 뒤 Enter (끝내려면 q): " ans
  [ "$ans" = "q" ] && break
  f="captures/font${SCALE}-$(date +%H%M%S)-$n.png"
  "$ADB" exec-out screencap -p > "$f" && echo "저장: $f"
  n=$((n+1))
done
