# Replay Health — Android

[replay-health-web](https://github.com/camellia6code/replay-health-web)과 같은 UX flow를 Samsung Health Data SDK의 **내 실제 걸음 기록**으로 보여 주는 Android 앱입니다.

- 패키지: `com.hill2play.replayhealth`
- minSdk 29 / targetSdk 36 / compileSdk 37, Kotlin + Jetpack Compose
- AGP 9.5.3, Gradle 9.6.0, Kotlin(Compose 컴파일러) 2.2.10

## 준비

1. Samsung Health Data SDK 1.1.0의 `samsung-health-data-api-1.1.0.aar`을 `app/libs/`에 복사합니다. 이 SDK는 재배포할 수 없어 이 저장소에 없고, 비공개 저장소 `hill2play-pantry`에 있습니다. 옆에 클론해 두었다면 `bash scripts/fetch-sdk.sh`로 복사됩니다.
   SDK는 Samsung 배포물이라 이 저장소에는 올리지 않습니다(`.gitignore`).
2. Android Studio에서 이 폴더를 열고 Gradle Sync 후 `app`을 실행합니다.

## 데이터 출처

| 실행 환경 | 동작 |
| --- | --- |
| 에뮬레이터 / Samsung Health 없는 기기 | 웹앱과 같은 **샘플 4일**(기준일 2026-09-06)로 전 화면 동작 |
| Galaxy 실기기 + Samsung Health 개발자 모드(Data Read ON) | `연결과 기록 안내` 화면에서 **Samsung Health 연결** → 실제 걸음 기록 |

파트너십 승인 전에는 Samsung Health 개발자 모드가 켜진 기기에서만 데이터를 읽을 수 있습니다.

## 화면 (웹앱 경로 · Figma 프레임)

| 화면 | 경로 | 파일 |
| --- | --- | --- |
| 기억 홈 (A01) | `home` | `ui/screens/BrowseScreens.kt` |
| 탐색 (B01) | `explore?month=&date=` | 〃 |
| 날짜 상세 (B02) | `days/{date}` | 〃 |
| 리플레이 (A02·B03) | `days/{date}/replay` | 〃 |
| 기억 남기기 (A03) | `days/{date}/memory` | `ui/screens/KeepScreens.kt` |
| 엽서 (A04·B04) | `days/{date}/postcard` | 〃 |
| 보관함 | `postcards` | 〃 |
| 연결과 기록 안내 | `states` | 〃 |
| SDK 진단 (P0 스파이크) | `states/diagnostics` | 〃 |

## 모듈 구조

```
app                      MainActivity, 내비게이션, Hilt 연결(di/AppModule), Samsung Health SDK 구현(health/)
core:model               Day, Postcard, Vault, 상태 타입, 샘플 데이터
core:domain              DayStats(계산·문장), RecommendationEngine
core:database            Room: 보관함 DB(replay_vault.db, 백업됨) + 걸음 캐시 DB(replay_cache.db, 백업 안 함)
core:data                HealthRepository·HealthSource·VaultRepository 인터페이스, 샘플 저장소, 걸음 캐시, Room 보관함
core:designsystem        테마, 공통 컴포넌트, 화면 틀, 엽서 이미지 생성
feature:home             기억 홈 (A01)
feature:explore          탐색 (B01)
feature:day              날짜 상세 (B02), 리플레이 (A02·B03)
feature:memory           기억 남기기 (A03)
feature:postcard         엽서 (A04·B04)
feature:vault            보관함
feature:onboarding       연결과 기록 안내, SDK 진단, 데이터 보유 현황
feature:settings         설정, 개발자 옵션 (정보 > 버전 7번 탭)
```

- 의존성 주입은 **Hilt**(KSP)입니다. 화면마다 `@HiltViewModel`이 있고, 경로 인자는 `SavedStateHandle`로 받습니다.
- Samsung Health SDK(.aar)는 라이브러리 모듈에서 직접 참조할 수 없어 `app`에만 둡니다. 화면 모듈은 `core:data`의 `HealthSource` 인터페이스만 알고, 구현(`SamsungHealthSource`)은 Hilt가 넣어 줍니다.

## 웹앱과의 대응

| 웹앱 | Android |
| --- | --- |
| `lib/health.ts` 계산 | `core:domain` `DayStats.kt`, `RecommendationEngine` |
| `lib/health.ts` 샘플 | `core:model` `SampleData.kt`, `core:data` `SampleHealthRepository.kt` |
| (없음) | `app` `health/SamsungHealth.kt`, `SamsungHealthSource.kt` — 연결·권한·시간별/일별 집계·진단 |
| `lib/storage.ts` | `core:data` `RoomVaultRepository.kt` (Room. 이전 버전의 JSON v1은 첫 실행 때 옮김, 형식은 `Vault.kt`) |
| `lib/export-postcard.ts` | `core:designsystem` `PostcardImage.kt` (1080px PNG → 갤러리 `Pictures/ReplayHealth`, 공유) |
| `tests/health.test.ts` | `core:domain` `WebParityTest.kt`, `core:data` `VaultCodecTest.kt` |

## 현재 범위와 남은 일

- P1 완료: 멀티모듈 분리, 화면별 ViewModel, Hilt, Room(보관함 + 지난 날짜 걸음 캐시), CI(GitHub Actions).
- CI(`.github/workflows/ci.yml`): push·PR마다 전체 빌드와 모든 모듈 단위 테스트. SDK는 `hill2play-pantry`에서 읽기 전용 배포 키(`SDK_DEPLOY_KEY`)로 받고, SDK가 들어간 APK는 결과물로 올리지 않습니다.
- 폰트는 시스템 산세리프/세리프를 씁니다(Noto Sans KR·Roboto Serif 번들은 이후).
- **S1~S4 확인 완료** ([docs/sdk-spike.md](docs/sdk-spike.md)): 하루 중 빈 시간은 0보, 하루 전체가 비면 기록 없음. 거리는 미터 단위, 시간별 합계는 Samsung Health 앱과 일치, 3년치 일별 조회 약 1초.

Replay Health는 웰니스 목적의 앱이며 의료 진단이나 치료에 쓰지 않습니다.
