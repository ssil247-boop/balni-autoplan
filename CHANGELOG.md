# 변경 이력

## v1.1 (versionCode 2) — 2026-12-18

명시적 설정 저장·자동 감시 버튼, 자동 펌업 강화, 카카오페이 후원 카드.

### 추가·개선
- **자동 감시 버튼**: `Prefs.autoMonitorEnabled`(기본 `true`) — 상단 상태 카드 맨 위에 `● 자동 감시: 켜짐/꺼짐` 상태 표시와 큰 `[자동 감시 시작]` / `[자동 감시 중지]` 버튼. `AutoPlanNotificationListenerService` 는 `autoMonitorEnabled == true` 일 때만 알림을 처리한다(`MonitorPolicy`). 직접 입력·공유 시트는 꺼져 있어도 동작.
- **`[설정 저장]` 버튼**: 키워드·감시할 앱·대상 캘린더·Gemini 키 카드 하단에 추가. 카드 입력을 고치면 `변경 사항이 있습니다 — [설정 저장]을 누르세요`, 누르면 저장 후 `"설정이 저장되었습니다"` 토스트 + `✓ 설정이 저장되었습니다` 상태 문구(`SettingsPolicy`). 입력란은 이제 누를 때만 저장된다(예전에는 입력 즉시 저장). 감시할 앱 0개 선택·캘린더 미선택은 저장하지 않고 안내.
- **자동 업데이트 배너**: 앱을 열 때마다(`onResume`, 10분 캐시) `apk-latest` 를 자동 확인하고 새 버전이 있으면 헤더 아래 상단 배너 `⬆ 새 버전 v… 있음 · 지금 업데이트` → 누르면 원클릭 업데이트. `ReleaseManifest` 가 여러 버전 자산 중 본문 `VERSION_NAME` 과 이름이 맞는 자산을 우선 고른다.
- **안경 자동 펌업 강화**: 연결 직후 `hello`·`version_info` 가 연달아 와도 건너뛰지 않도록 v1.0 의 60초 스로틀 제거(`apkPushRunning`·`autoPushInFlight`·`alreadyPushedVersionCode` 로만 중복 방지). `연결 시 안경 자동 펌업` 기본 ON·수동 `[안경 자동 펌업]` 버튼 유지.
- **`☕ 커피 한 잔 후원하기` 카드**: 기본 카카오페이 송금 링크 `https://qr.kakaopay.com/281006011000037244641399`(내비·부동산 앱과 동일). 버튼 → `1,000원` / `2,000원` 선택 다이얼로그 → 고른 금액 기록 후 링크를 `ACTION_VIEW` 로 실행(카카오페이 앱/브라우저). `후원 링크 변경`(버튼 길게 누르기도)으로 다른 링크·기본값 복원(`DonationPolicy`).
- 예상화면 `screenshots/preview_phone_v1_1.png`, `screenshots/preview_glasses_v1_1.png`.
- 단위·시뮬레이션 테스트 **119개**(shared 100 · phone 14 · glasses 5) 전수 통과 — `V11PolicyTest` 10개, `UpdateSystemTest` +1.
- 릴리스 자산 `BalniAutoPlan-Phone-v1.1.apk`, `BalniAutoPlan-Glasses-v1.1.apk`, `sha256.txt` (`apk-latest` 릴리스의 v1.0 자산은 v1.1 로 교체).

## v1.0 (versionCode 1) — 2026-12-18

첫 배포. **Balni 오토플랜** — 카톡·문자·공유 시트에서 키워드와 일정을 찾아 캘린더에 자동 등록하고 로키드 안경 HUD로 알려 주는 무료 앱.

### 추가
- `:shared` — 모델, `KeywordFilter`(복수 포함·제외 키워드, `Regex("[,\\-\\n]+")`), `AppSourceFilter`(감시할 앱 선택: 카카오톡·문자·네이버 캘린더·네이버·전체 앱), `KoreanScheduleParser`(무료 온디바이스 한국어 일정 추출), `GeminiScheduleSupport`(선택형 무료 Gemini 키 보강), `DuplicateGuard`(원문 해시·동일 시간대+유사 제목·기기 캘린더 중복), `CalendarMapping`, `AutoPlanCodec`/`AutoPlanStateCodec`(`schedule`·`keyword_alert`·`status`·`clear`·`version_info`·`apk_*`), `HudLayoutEngine` 480×640 + `HudOverlapChecker`, `AutoPlanWorkflow`(필터→파싱→중복→등록→BT→실행취소), `ApkTransfer`·`ReleaseManifest`·`UpdatePolicy`.
- `:phone` — `MainActivity`(안경 연결·권한, 키워드 알림 ON/OFF + 기본 `생일, 약속, 모임, 예약`, 감시할 앱 체크박스, 대상 캘린더 Spinner(CalendarContract ACCESS_LEVEL ≥ 500), 자동/확인 후 등록, 직접 입력·공유 시트, 선택형 Gemini 키, 등록 내역 `[실행취소]`·`[캘린더 열기]`, 업데이트), `AutoPlanNotificationListenerService`(선택 앱 알림만 통과), `GlassesLink`/`GlassesLinkService`(Bluetooth SPP `Glasses_7727`), `AndroidCalendarStore`, `CalendarAppOpener`(네이버 캘린더 앱 `com.nhn.android.calendar` 우선 → 없으면 `CalendarContract.CONTENT_URI`), `GeminiClient`, `UpdateManager`(`apk-latest`, `Accept-Encoding: identity`, SHA-256 대조), `AutoPlanNotifier`, `AutoPlanRuntime`, `Prefs`.
- `:glasses` — 480×640 `#00FF66` on `#000000` HUD: 방금 등록된 일정(일시·제목·매칭 키워드·장소·캘린더) + 오늘 등록된 일정 목록, 키워드 알림 화면, 상세 화면, 대기 화면. Bluetooth SPP 수신·무선 펌업(`apk_start`/`apk_chunk`/`apk_end`, SHA-256 검증·설치 화면), TTS 안내.
- 예상화면 `screenshots/preview_phone_v1_0.png`, `screenshots/preview_glasses_v1_0.png` (`tools/render_preview.py`).
- 단위·시뮬레이션 테스트 108개(shared 99 · phone 4 · glasses 5) 전수 통과, 끝에서 끝까지 시뮬레이션 + 50회 스트레스 포함.
- 릴리스 자산 `BalniAutoPlan-Phone-v1.0.apk`, `BalniAutoPlan-Glasses-v1.0.apk`, `sha256.txt`.
