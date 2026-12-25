#!/bin/bash
# 성능 측정: 앱 시작 시간(캐시 있음 5회 / 캐시 비움 1회)과 화면 이동 때의 걸음 조회 시간.
# 실행: bash ~/AndroidStudioProjects/replay-health-android/scripts/perf.sh
# 걸음 캐시 DB(replay_cache.db)만 지운다. 메모·엽서(replay_vault.db)와 설정은 건드리지 않는다.
cd "$(dirname "$0")/.." || exit 1
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
PKG=com.hill2play.replayhealth
OUT=captures/perf.txt
mkdir -p captures

start_once() {
  "$ADB" logcat -c
  local total
  total=$("$ADB" shell am start -S -W -n "$PKG/.MainActivity" | tr -d '\r' | awk '/TotalTime/ {print $2}')
  sleep 5
  local drawn
  drawn=$("$ADB" logcat -d -s ActivityTaskManager:I | tr -d '\r' | grep "Fully drawn $PKG" | tail -1 | sed -E 's/.*: \+//')
  echo "  첫 화면 ${total}ms · 추천 카드까지 ${drawn:-기록 없음}"
}

{
  echo "=== $(date) ==="
  "$ADB" shell getprop ro.product.model | tr -d '\r'
  echo
  echo "[1] 앱 시작 — 캐시 있음 (평소)"
  for i in 1 2 3 4 5; do echo -n "#$i"; start_once; done
  echo
  echo "[2] 앱 시작 — 걸음 캐시 비움 (설치 직후와 같음)"
  "$ADB" shell am force-stop $PKG
  "$ADB" shell run-as $PKG rm -f databases/replay_cache.db databases/replay_cache.db-wal databases/replay_cache.db-shm
  echo -n "#1"; start_once
} | tee "$OUT"

echo
echo "[3] 화면 이동 — 폰에서 아래 순서대로 해 주세요 (캐시가 막 비워진 상태):"
echo "    탐색 → 이전(지난달) 3번 → 날짜 하나 → 자세히 보기 → 시간별로 다시 보기"
echo "    → 뒤로 가기로 탐색까지 돌아와서, 같은 달·같은 날짜를 한 번 더 열기"
"$ADB" logcat -c
read -r -p "다 했으면 Enter: "
{
  echo
  echo "[3] 화면 이동 — 걸음 조회 시간 (처음 = Samsung Health, 두 번째 = 캐시)"
  "$ADB" logcat -d -v time -s RH-SDK | tr -d '\r' | grep -E "조회:|캐시 사용:" | sed -E 's/^[0-9-]+ //; s/I\/RH-SDK *\( *[0-9]+\): //'
} | tee -a "$OUT"
echo
echo "저장: $OUT"
