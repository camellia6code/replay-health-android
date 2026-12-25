#!/bin/bash
# Samsung Health Data SDK를 비공개 저장소(hill2play-pantry)에서 app/libs 로 복사한다.
# 실행: bash ~/AndroidStudioProjects/replay-health-android/scripts/fetch-sdk.sh
# pantry 는 이 저장소 옆(../hill2play-pantry)에 클론되어 있다고 본다. 다르면 PANTRY=경로 로 지정.
cd "$(dirname "$0")/.." || exit 1
PANTRY="${PANTRY:-../hill2play-pantry}"
SDK_PATH=samsung-health/data-sdk/1.1.0/samsung-health-data-api-1.1.0.aar
SDK_SHA256=f5d3d83cf00b97d0bb1b1db4da076e861eb1c3e6e704d89a34e68909d2f38654

if [ ! -d "$PANTRY/.git" ]; then
  echo "pantry 클론이 없어요: git clone https://github.com/camellia6code/hill2play-pantry.git $PANTRY"
  exit 1
fi
git -C "$PANTRY" pull --ff-only -q || echo "pantry pull 실패 — 로컬 사본으로 계속합니다."
echo "$SDK_SHA256  $PANTRY/$SDK_PATH" | shasum -a 256 --check || exit 1
mkdir -p app/libs && cp "$PANTRY/$SDK_PATH" app/libs/ && echo "복사 완료: app/libs/$(basename "$SDK_PATH")"
