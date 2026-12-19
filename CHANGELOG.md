# 변경 이력

## v1.3 (versionCode 4) — 2026-12-19

설정 메뉴 클릭 시 즉시 종료되던 크래시 수정 · 감시목록 기존 항목 보존 + 메일만 추가 · 앱 전반 점검 · 자동 펌업 항상 켜짐 · 펌업 다운로드 비밀번호 게이트.

### 수정
- **설정 크래시 근본 원인**: v1.2 의 `SettingsActivity` 가 `phone/src/main/AndroidManifest.xml` 에 등록되지 않아 ⚙ 드롭다운 4줄 중 어느 것을 눌러도 `ActivityNotFoundException` 으로 앱이 즉시 종료되던 문제. 매니페스트에 `<activity android:name=".SettingsActivity" android:exported="false" android:parentActivityName=".MainActivity" android:windowSoftInputMode="adjustResize" />` 등록 + `MainActivity.openSettingsPanel` 에 `ActivityNotFoundException` 방어(크래시 기록 + 토스트). 회귀 방지 매니페스트/패널 계약 테스트 추가.
- **Android 11+ 패키지 가시성**: `<queries><package android:name="com.nhn.android.calendar" /></queries>` 추가 — `[캘린더 열기]` 가 네이버 캘린더 앱 설치를 확인하지 못하던 문제 수정.
- **앱 전반 꼬임 전수 점검** — 매니페스트 등록 4종(Activity 2 · 알림 리스너 서비스 · 전경 서비스 · FileProvider) · `MainActivity` · `SettingsActivity`(4 패널 · `EdgeInsetPolicy` · `PopupWindow`) · `AutoPlanNotificationListenerService` · `GlassesLinkService` · `GlassesLink` · `AutoPlanRuntime` · `UpdateManager` · `CrashRecorder` 의 예외·누수·lateinit·리소스 참조 확인.

### 추가·개선
- **감시 목록 보존**: `AppSourceFilter.mergeMailSources` — 기존에 저장된 감시 항목(카카오톡·문자·네이버 캘린더·네이버, 사용자 커스텀 조합·순서까지)은 하나도 지우지 않고, 빠진 네이버 메일·지메일만 뒤에 추가. `Prefs` 의 `watched_apps_mail_merged` 1회성 깃발로 이후 사용자가 메일을 꺼 저장하면 다시 켜지 않음. 감시 목록 7줄 라벨/체크 상태를 `UiPolicy.WATCH_ITEMS`·`watchChecklist` 로 계약 고정.
- **자동 펌업 항상 켜짐**: `UpdatePolicy.AUTO_PUSH_ALWAYS_ON` — 저장값과 관계없이 항상 켜짐. 펌업 화면의 토글을 없애고 `● 자동 펌업: 항상 켜짐 (모든 Balni 앱 공통) …` 상태 줄 표시.
- **펌업 다운로드 비밀번호 게이트**: `UpdatePasswordPolicy`(솔트 + SHA-256 해시, 4자리 숫자만, 원문 비노출) · `UpdatePasswordGate` 다이얼로그(매번 공란 · `numberPassword` 마스킹 · 자동 채우기/저장 없음 · 힌트 `비밀번호 입력`). `MainActivity`·`SettingsActivity` 각각 폰 업데이트·안경 펌업 다운로드 전에 게이트(2곳). `UpdateManager.downloadBlocking(allowNetworkDownload)` — 자동 안경 펌업은 이미 받아 둔 APK 만 전송, 새 다운로드는 비밀번호 게이트를 거친 수동 경로만.
- 예상화면 `screenshots/preview_phone_v1_3_update.png` (펌업 화면 + 비밀번호 다이얼로그).
- 단위·시뮬레이션 테스트 **159개**(shared 116 · phone 38 · glasses 5) 전수 통과 — 신규 `V13FixAndPasswordTest` 17 · `AppSourceFilterTest` 9(병합 보존) · v1.3 버전·자산 상수.
- 릴리스 자산 `BalniAutoPlan-Phone-v1.3.apk`, `BalniAutoPlan-Glasses-v1.3.apk`, `sha256.txt` (`apk-latest` 릴리스의 v1.2 자산은 v1.3 로 교체). 폰·안경 모두 versionCode 4 · versionName 1.3.

## v1.2 (versionCode 3) — 2026-12-19

심플 메인 + ⚙ 둥근 드롭다운 팝업(부동산 급매 v1.17 · 내비 v4.4 와 같은 공식), 감시목록에 메일(네이버 메일 · 지메일) 추가, 공통 안전장치.

### 추가·개선
- **심플 메인 + ⚙ 드롭다운**: 헤더(`Balni 오토플랜` + `● 감시 중 · 앱 6개 · 메일 포함` + 우측 상단 ⚙️, edge-to-edge 인셋) · 감시 카드(자동 감시 ON/OFF + 감시 요약 1줄 `앱 6개 · 메일 포함` + 마지막 처리 상태) · 감지된 일정(확인 대기 `[등록]`/`[무시]`, 등록 내역 `[실행취소]`/`[캘린더 열기]`). ⚙ → 둥근 흰색 PopupWindow 4줄: 📋 감시 목록 (앱·메일) · ⚙️ 권한 · 세부 설정 · 🔄 펌업 (업데이트) · ☕ 후원하기.
- **`SettingsActivity` 4개 패널**(부동산 급매 v1.17 과 같은 방식): 📋 감시 목록(앱·메일 체크박스 + `[설정 저장]`) · ⚙️ 권한 · 세부 설정(권한·안경 연결·키워드 알림·대상 캘린더·등록 방식·직접 입력/공유 테스트·Gemini 키·자가 크래시 기록) · 🔄 펌업 (업데이트) · ☕ 후원하기. v1.1 의 모든 기능·`[설정 저장]` 유지.
- **메일 감시**: `AppSourceFilter` 에 네이버 메일(`com.nhn.android.mail`) · 지메일(`com.google.android.gm`) 추가, 기본 감시 목록에 포함(`kakao,sms,naver_calendar,naver,naver_mail,gmail`). v1.1 기본값은 자동 마이그레이션. `MailNotificationFilter` — 광고·프로모션 필터, 요약·인증·보안 알림 필터, 예약/마감 키워드(예약·마감·접수·신청·확정·발권·체크인 …), 10분 내 같은 메일 알림 중복 차단. `KoreanScheduleParser` 에 점·하이픈 날짜(`2026.12.22` · `2026-12-22`) 추가.
- **공통 안전장치**: `CrashRecorder`(phone, `filesDir/crash_log.txt` 최대 96KB — 다음 실행 안내 · 세부 설정에서 보기/지우기) · `GlassesLinkService.onTimeout` 안전 종료 · `AutoPlanNotificationListenerService.onTimeout`/`onListenerDisconnected` 예외 방어 · 전경 승격 실패·작업 스레드 예외 방어 · `EdgeInsetPolicy` edge-to-edge 인셋.
- 예상화면 `screenshots/preview_phone_v1_2_main.png`, `screenshots/preview_phone_v1_2_settings.png` (`tools/render_preview.py`).
- 단위·시뮬레이션 테스트 **141개**(shared 115 · phone 21 · glasses 5) 전수 통과 — `MailNotificationFilterTest` 12 · `V12SimpleUiTest` 7 · `AppSourceFilterTest` 8 · `KoreanScheduleParserTest` +1.
- 릴리스 자산 `BalniAutoPlan-Phone-v1.2.apk`, `BalniAutoPlan-Glasses-v1.2.apk`, `sha256.txt` (`apk-latest` 릴리스의 v1.1 자산은 v1.2 로 교체). 폰·안경 모두 versionCode 3 · versionName 1.2 (안경 HUD 화면 구성은 v1.1 과 같음).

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
