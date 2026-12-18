# 변경 이력

## v1.0 (versionCode 1) — 2026-12-18

첫 배포. **Balni 오토플랜** — 카톡·문자·공유 시트에서 키워드와 일정을 찾아 캘린더에 자동 등록하고 로키드 안경 HUD로 알려 주는 무료 앱.

### 추가
- `:shared` — 모델, `KeywordFilter`(복수 포함·제외 키워드, `Regex("[,\\-\\n]+")`), `AppSourceFilter`(감시할 앱 선택: 카카오톡·문자·네이버 캘린더·네이버·전체 앱), `KoreanScheduleParser`(무료 온디바이스 한국어 일정 추출), `GeminiScheduleSupport`(선택형 무료 Gemini 키 보강), `DuplicateGuard`(원문 해시·동일 시간대+유사 제목·기기 캘린더 중복), `CalendarMapping`, `AutoPlanCodec`/`AutoPlanStateCodec`(`schedule`·`keyword_alert`·`status`·`clear`·`version_info`·`apk_*`), `HudLayoutEngine` 480×640 + `HudOverlapChecker`, `AutoPlanWorkflow`(필터→파싱→중복→등록→BT→실행취소), `ApkTransfer`·`ReleaseManifest`·`UpdatePolicy`.
- `:phone` — `MainActivity`(안경 연결·권한, 키워드 알림 ON/OFF + 기본 `생일, 약속, 모임, 예약`, 감시할 앱 체크박스, 대상 캘린더 Spinner(CalendarContract ACCESS_LEVEL ≥ 500), 자동/확인 후 등록, 직접 입력·공유 시트, 선택형 Gemini 키, 등록 내역 `[실행취소]`·`[캘린더 열기]`, 업데이트), `AutoPlanNotificationListenerService`(선택 앱 알림만 통과), `GlassesLink`/`GlassesLinkService`(Bluetooth SPP `Glasses_7727`), `AndroidCalendarStore`, `CalendarAppOpener`(네이버 캘린더 앱 `com.nhn.android.calendar` 우선 → 없으면 `CalendarContract.CONTENT_URI`), `GeminiClient`, `UpdateManager`(`apk-latest`, `Accept-Encoding: identity`, SHA-256 대조), `AutoPlanNotifier`, `AutoPlanRuntime`, `Prefs`.
- `:glasses` — 480×640 `#00FF66` on `#000000` HUD: 방금 등록된 일정(일시·제목·매칭 키워드·장소·캘린더) + 오늘 등록된 일정 목록, 키워드 알림 화면, 상세 화면, 대기 화면. Bluetooth SPP 수신·무선 펌업(`apk_start`/`apk_chunk`/`apk_end`, SHA-256 검증·설치 화면), TTS 안내.
- 예상화면 `screenshots/preview_phone_v1_0.png`, `screenshots/preview_glasses_v1_0.png` (`tools/render_preview.py`).
- 단위·시뮬레이션 테스트 108개(shared 99 · phone 4 · glasses 5) 전수 통과, 끝에서 끝까지 시뮬레이션 + 50회 스트레스 포함.
- 릴리스 자산 `BalniAutoPlan-Phone-v1.0.apk`, `BalniAutoPlan-Glasses-v1.0.apk`, `sha256.txt`.
