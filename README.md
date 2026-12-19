> [!WARNING]
> ### ⚠️ 다운로드 주의 — 개인 개발·테스트용 저장소입니다
>
> **이 저장소와 APK 빌드는 개인 실험·개발 중인 테스트 빌드이며, 모든 기기·환경에서 검증되지 않았습니다. 일반 사용자는 다운로드 및 설치하지 마세요.**
>
> **⚠️ DO NOT DOWNLOAD / INSTALL** — This repository and its APK builds are **personal experimental, in-development test builds**, unverified across all devices and environments. **General users should NOT download or install the APKs.** Use at your own risk.

---

# Balni 오토플랜 (balni-autoplan) v1.3

카카오톡·문자·**메일(네이버 메일 · 지메일)**·공유 시트 알림에서 **키워드와 일정**을 찾아, 기기에 동기화된 캘린더(구글 캘린더·삼성/로컬 캘린더 등)에 **자동 등록**하고 **로키드 AI 글래스 480×640 HUD**로 알려 주는 안드로이드 앱입니다.
**사용 제한 0 · 완전 무료** — 유료 구독·서버·비공식 크롤링이 없습니다. 일정 추출은 폰 안에서 도는 무료 한국어 파서(`KoreanScheduleParser`)가 기본이고, 원할 때만 본인의 **무료 Gemini API 키**를 넣어 모호한 문장을 보강합니다(실패하면 온디바이스 결과로 폴백).

- 폰 APK: `BalniAutoPlan-Phone-v1.3.apk` (`com.balni.autoplan.phone`, versionCode 4, versionName 1.3)
- 안경 APK: `BalniAutoPlan-Glasses-v1.3.apk` (`com.balni.autoplan.glasses`, versionCode 4, versionName 1.3)
- 최신 테스트 빌드: Release [`apk-latest`](https://github.com/ssil247-boop/balni-autoplan/releases/tag/apk-latest)
- 이 저장소는 기존 AutoPlan 앱 파일을 열거나 참조하지 않고 새로 만든 **clean-room 구현**입니다.

## 예상화면

| 폰 앱 — 심플 메인 (v1.2) | ⚙ 드롭다운 4줄 · 감시 목록 화면 (v1.2) |
| --- | --- |
| ![폰 화면](screenshots/preview_phone_v1_2_main.png) | ![설정 드롭다운 · 감시 목록](screenshots/preview_phone_v1_2_settings.png) |

| 펌업 화면 · 펌업 비밀번호 게이트 (v1.3) |
| --- |
| ![펌업 · 비밀번호](screenshots/preview_phone_v1_3_update.png) |

- **v1.3 폰 화면** — 🔄 펌업 (업데이트): `● 자동 펌업: 항상 켜짐 (모든 Balni 앱 공통)` 상태 줄 · `[업데이트 확인 · 자동 펌업]` · `[안경 자동 펌업]`, 폰·안경 펌업 다운로드 전 **4자리 비밀번호 입력 다이얼로그**(매번 공란 · 숫자 마스킹 · 자동채우기/저장 없음 · 힌트 `비밀번호 입력`). 설정 화면(SettingsActivity)은 v1.3 에서 매니페스트에 등록되어 정상 열립니다.
- **v1.2 폰 메인 화면** — ① 헤더: `Balni 오토플랜` + 한 줄 상태(`● 감시 중 · 앱 6개 · 메일 포함`) + 우측 상단 **⚙**, ② **자동 감시 카드**(`[자동 감시 중지/시작]` + **감시 요약 1줄** `감시: 앱 6개 · 메일 포함` + 마지막 처리 상태), ③ **감지된 일정**(확인 대기 후보 `[등록]`/`[무시]` · 등록 내역 `[실행취소]`/`[캘린더 열기]`). `targetSdk 36` edge-to-edge 상태바·내비게이션 바 인셋 패딩 적용.
- **⚙ 를 누르면** 그 바로 아래에 **둥근 흰색 드롭다운 팝업 4줄** — **📋 감시 목록 (앱·메일)** / **⚙️ 권한 · 세부 설정** / **🔄 펌업 (업데이트)** / **☕ 후원하기** (부동산 급매 v1.17 · 내비 v4.4 와 같은 공식).
  - 📋 감시 목록: 카카오톡 · 문자 · 네이버 캘린더 · 네이버 · **네이버 메일** · **지메일** · 전체 앱 체크박스 + `[설정 저장]` — v1.3 에서 기존 저장 항목은 그대로 보존되고 메일 두 개만 뒤에 추가됩니다
  - ⚙️ 권한 · 세부 설정: 캘린더/알림 권한 · 안경 연결 · 키워드 알림(포함/제외 키워드 + `[설정 저장]`) · 대상 캘린더 · 등록 방식 · 직접 입력·공유 시트 테스트 · Gemini 무료 API 키 · 자가 크래시 기록
  - 🔄 펌업 (업데이트): 현재 `v1.3 (versionCode 4)` · 최신 버전 확인 · 폰 업데이트 · 안경 자동 펌업 · **자동 펌업 항상 켜짐 상태** · 다운로드 전 비밀번호 게이트
  - ☕ 후원하기: `☕ 커피 한 잔 후원하기`(1,000원 / 2,000원 → 카카오페이) · 후원 링크 변경
- v1.1 까지의 화면은 `screenshots/preview_phone_v1_1.png` 에 남아 있습니다.
- **안경 HUD** 구성은 v1.1 과 같습니다 — `screenshots/preview_glasses_v1_1.png` (480×640 `#00FF66`, 글자 겹침 0건). 이미지는 실제 앱이 쓰는 `HudLayoutEngine` 좌표(JSON)로 `tools/render_preview.py` 가 그렸습니다.
- v1.3 미리보기 원본: `downloads/balni-autoplan/preview_phone_v1_3_update.png` · v1.2: `preview_phone_v1_2_main.png` · `preview_phone_v1_2_settings.png` (저장소에는 `screenshots/` 로 반영)

## 무엇을 하는 앱인가

```
[감시할 앱 알림] 카카오톡 · 문자(삼성/구글 메시지) · 네이버 캘린더 · 네이버 · 전체 앱
        │  NotificationListenerService (선택한 앱 알림만 통과)
        │  ACTION_SEND 공유 시트 · 직접 입력 테스트
        ▼
[키워드 필터]  키워드 알림 ON/OFF
   · 포함 키워드/제외 키워드 — 쉼표(,) · 하이픈(-) · 줄바꿈으로 복수 분리  Regex("[,\-\\n]+")
   · 기본 포함 키워드: 생일, 약속, 모임, 예약  (사용자가 자유롭게 수정)
   · 포함 키워드가 비어 있으면 날짜+시간이 있는 모든 메시지가 대상
   · 키워드 알림 OFF → 포함 키워드는 쓰지 않고 날짜+시간이 있는 메시지만 일정으로 처리
        ▼
[일정 추출] 무료 온디바이스 KoreanScheduleParser (+ 선택형 Gemini 무료 키 보강 → 실패 시 폴백)
   · 날짜: 오늘/내일/모레/글피 · 이번주/다음주/차주 요일 · 주말 · M/D · M월 D일 · YYYY년 M월 D일
   · 시간: 오전/오후/아침/점심/저녁/밤/새벽/낮 N시(M분) · N시 반 · HH:mm · N시~M시 범위
   · 소요시간: 2시간 · 1시간 30분 · 두 시간 · 30분 (없으면 1시간)
   · 장소: @장소 · 장소: 장소 · …에서   ·   제목: 날짜·시간·장소를 지운 나머지
        │
        ├─ 날짜·시간이 없고 키워드만 맞음 → **키워드 알림** (일정 등록 없음 · 폰 알림 + 안경 keyword_alert 화면)
        │
        ▼ 날짜·시간 있음
[중복 방지] DuplicateGuard — 원문 해시 · 동일 시간대(±5분)+유사 제목 · 기기 캘린더 기존 일정
        │   예) 카톡으로 등록한 일정을 네이버 캘린더 알림이 다시 알려 와도 중복 등록하지 않음
        ▼
[캘린더 등록] CalendarContract.Events → 대상 캘린더(ACCESS_LEVEL ≥ 500, 기본 ssil247@gmail.com 우선)
   · 자동 등록 / 확인 후 등록 토글
   · 등록 내역에서 [실행취소] → 일정 삭제 · [캘린더 열기] → 네이버 캘린더 앱 우선, 없으면 기본 캘린더 앱
        ▼
[로키드 안경 HUD] 블루투스 SPP(JSON 한 줄) `schedule` / `keyword_alert`
   · 480×640·#00FF66 on #000000 · 날짜/시간/제목/매칭 키워드/장소 + 오늘 등록된 일정 목록 · 겹침 0건
```

## 핵심 기능

### 1. 카톡·문자·공유 시트 수집
- `NotificationListenerService` — `카카오톡`(`com.kakao.talk`), `삼성 메시지`(`com.samsung.android.messaging`), `구글 메시지`(`com.google.android.apps.messaging`), 구 문자(`com.android.mms`), `네이버 캘린더`(`com.nhn.android.calendar`), `네이버`(`com.nhn.android.search`), **`네이버 메일`(`com.nhn.android.mail`)**, **`지메일`(`com.google.android.gm`)** 알림을 읽습니다.
- `ACTION_SEND` 텍스트 공유 시트 — 다른 앱에서 글을 공유 → Balni 오토플랜 → 즉시 같은 파이프라인으로 처리.
- 직접 입력 테스트창 — 알림 없이도 메시지 원문을 붙여 넣어 시험할 수 있습니다.
- 앱 자신의 알림 · 그룹 요약 알림 · 진행 중(ongoing) 알림은 건너뜁니다.

### 2. 감시할 앱 선택 (`AppSourceFilter`)
- 체크박스: `카카오톡`, `문자 (삼성 메시지 · 구글 메시지)`, `네이버 캘린더`, `네이버`, **`네이버 메일`**, **`지메일`**, `전체 앱 (모든 앱 알림)`.
- **기본값(v1.2~v1.3): 카카오톡 · 문자 · 네이버 캘린더 · 네이버 · 네이버 메일 · 지메일 켜짐, 전체 앱 꺼짐.**
- `전체 앱`을 켜면 패키지를 가리지 않고 모든 앱 알림에서 키워드·일정을 찾습니다.
- 선택은 `SharedPreferences`에 `kakao,sms,naver_calendar,naver,naver_mail,gmail` 형식으로 저장됩니다. **v1.3 — 이전에 저장한 감시 목록(기본값·사용자 커스텀 조합 모두)은 하나도 지우지 않고 그대로 보존**하고, 빠져 있는 네이버 메일·지메일 두 개만 목록 뒤에 추가합니다(`AppSourceFilter.mergeMailSources`, 1회만 — `watched_apps_mail_merged`).

### 3. 키워드 알림 ON/OFF + 복수 키워드 필터 (`KeywordFilter`)
- 스위치 `키워드 알림` (기본 켜짐) + 포함 키워드/제외 키워드 입력란.
- 키워드는 `,`(쉼표) · `-`(하이픈) · 줄바꿈 단위로 나누고 앞뒤 공백을 지웁니다 — `Regex("[,\\-\\n]+")`.
- **기본 포함 키워드: `생일, 약속, 모임, 예약`** — 사용자가 쉼표·하이픈·줄바꿈으로 자유롭게 고칩니다.
- 제외 키워드가 하나라도 있으면 탈락. 포함 키워드가 있으면 그중 하나 이상(대소문자 무시)이 있어야 통과.
- 포함 키워드가 **비어 있으면** 날짜와 시간이 모두 있는 모든 메시지를 대상으로 처리합니다.
- 키워드 알림이 **꺼져 있으면** 포함 키워드를 쓰지 않고 날짜+시간이 있는 메시지만 일정으로 처리합니다.
- 키워드는 맞는데 **날짜·시간이 없으면** 일정으로 등록하지 않고 **키워드 알림**만 보냅니다(폰 시스템 알림 + 안경 `keyword_alert` 화면). 같은 알림이 반복되면 한 번만 알립니다.

### 4. 무료 온디바이스 한국어 일정 추출기 (`KoreanScheduleParser`) + 선택형 Gemini 무료 키
- **온디바이스(기본·무료·전부 폰 안에서)**
  - 날짜: `오늘/내일/모레/글피`, `이번주·다음주·차주 요일`, `주말`, `M/D`, `M월 D일`, `YYYY년 M월 D일` (지난 날짜는 내년으로 넘김)
  - 시간: `오전/오후/아침/점심/저녁/밤/새벽/낮 N시(M분)`, `N시 반`, `HH:mm`, `N시~M시`/`N시부터 M시까지` 범위(예: `오후 3시~5시`, `밤 11시~1시` → 다음 날)
  - 소요시간: `2시간`, `1시간 30분`, `두 시간`, `30분` (없으면 1시간)
  - 장소: `@장소`, `장소: 장소`, `…에서` (`강남역 3번 출구에서` → `강남역 3번 출구`)
  - 제목: 날짜·시간·장소를 지운 나머지에서 인사말·끝맺음 말투를 걷어 낸 것
  - 날짜가 없으면 오늘(이미 지난 시각이면 내일)로 추정하고 신뢰도를 낮춥니다.
- **선택형 Gemini (사용자 본인 무료 API 키)**
  - 폰 화면의 `Gemini 무료 API 키 (선택)` 칸에 본인 키를 넣은 경우에만 동작합니다. 키는 이 휴대폰 `SharedPreferences`에만 저장하며 소스·APK·저장소·로그에 남기지 않습니다.
  - 온디바이스 결과가 없거나 모호할 때만 호출하고, 요청 본문·응답 파싱은 `GeminiScheduleSupport`(순수 Kotlin)가 맡습니다.
  - 2026-12 기준 Gemini API 무료 티어 Flash 계열(`gemini-3.8-flash` → `gemini-3.6-flash` → `gemini-3.5-flash-lite`)을 순서대로 시도합니다.
  - 실패(네트워크·한도·형식 오류)하면 **온디바이스 결과로 폴백**합니다.

### 5. 구글 캘린더 자동 등록 (`CalendarContract`)
- `CalendarContract.Calendars`에서 기기에 동기화된 **쓰기 가능한 캘린더**(`ACCESS_LEVEL >= CAL_ACCESS_CONTRIBUTOR(500)`)를 모두 불러와 Spinner로 고릅니다 — 구글 캘린더(`ssil247@gmail.com · 내 캘린더` 등), 삼성/로컬 캘린더 등. 기본값은 `ssil247@gmail.com` 계정 캘린더를 먼저 고르고, 사용자가 고른 캘린더가 있으면 유지합니다.
- `CalendarContract.Events` 에 일정 제목·시작/종료(Asia/Seoul)·장소·설명·10분 전 알림을 넣습니다.
- 설명에 `[Balni 오토플랜 자동 등록]`, 매칭 키워드, 출처, `autoplan:<원문 해시>`, 원문을 넣어 기기 캘린더 쪽 중복 검사에도 씁니다.
- **자동 등록 / 확인 후 등록** 토글 — 끄면 확인 대기 카드에서 `[등록]`/`[무시]`를 고릅니다.
- **중복 방지** — ① 같은 원문 해시 ② 같은 시간대(±5분)+유사 제목 ③ 기기 캘린더에 이미 있는 같은 일정(설명 태그 포함). 예) 카톡으로 등록한 `치과 예약`을 네이버 캘린더 알림이 다시 알려 와도 중복 등록하지 않습니다.
- **원터치 실행취소** — 등록 내역 카드의 `[실행취소]`가 `CalendarContract.Events` 행을 지우고 목록에서 `실행취소됨`으로 표시합니다. 취소한 일정은 중복 검사에서 빠집니다.
- **`[캘린더 열기]`** — `com.nhn.android.calendar`(네이버 캘린더 앱)이 설치되어 있으면 우선 네이버 캘린더 앱을 열고, 없으면 기본 캘린더 앱(`CalendarContract.CONTENT_URI`)을 엽니다. 네이버 캘린더는 서버 API·공식 연동이 없으므로 **네이버 서버 직접 API/크롤링은 쓰지 않습니다**.

### 6. 로키드 안경 HUD (`:glasses`, 480×640 `#00FF66` on `#000000`)
- 폰이 새 일정을 등록하면 블루투스 SPP(JSON 한 줄)로 안경에 `schedule` 패킷을 보냅니다.
- HUD: `[새 일정 등록]` + 일시(`2026.12.19 (토) 15:00~16:00`) + 제목 + `매칭 키워드: …` + `장소: …` + 캘린더, 그 아래 `오늘 등록된 일정 (N)` 목록. 자리가 모자라면 `외 N건`으로 줄이고 새 일정은 목록에 남깁니다.
- 날짜·시간 없이 키워드만 맞은 알림은 `keyword_alert` 패킷 → `[키워드 알림]` 화면(매칭 키워드·출처·알림 내용).
- 길게 누르기 = 상세, 한 번 탭 = 마지막 일정 다시 요청(`next`), 두 번 탭 = 종료. 새 일정은 TTS로 한 번 읽어 줍니다.
- 상태줄 y=60(안경 OS 상단 바 회피), 글자 사각형 겹침 0건을 `HudOverlapChecker`로 단위 테스트에서 검사합니다.

### 7. 자동 업데이트 · 안경 무선 펌업
- GitHub Release `apk-latest` 확인: `https://api.github.com/repos/ssil247-boop/balni-autoplan/releases/tags/apk-latest` → 본문의 `VERSION_CODE`/`VERSION_NAME`으로 버전 비교.
- 자산 이름은 버전마다 바뀝니다 — `BalniAutoPlan-Phone-v1.3.apk`, `BalniAutoPlan-Glasses-v1.3.apk` (접두사 `BalniAutoPlan-Phone-` / `BalniAutoPlan-Glasses-` 로 찾고, 여러 버전이 함께 있으면 본문 `VERSION_NAME` 과 이름이 맞는 자산을 우선 선택).
- **앱 실행 시 자동 확인 + 상단 배너 (v1.1)** — 앱을 열 때마다(`onResume`, 10분 캐시) 확인해 새 버전이 있으면 헤더 아래 배너 `⬆ 새 버전 v… 있음 · 지금 업데이트` → 누르면 원클릭 업데이트.
- `sha256.txt` 와 내려받은 APK 해시가 같을 때만 설치합니다. `Accept-Encoding: identity`로 원본 바이트를 받습니다.
- 폰: `업데이트 확인 · 자동 펌업` → 새 폰 APK 내려받아 설치 화면 열기.
- 안경: 연결 시 `version_info`로 안경 앱 버전을 받아 자동 펌업 · 수동 `안경 자동 펌업`. 3,072바이트 조각 → Base64 → `apk_start`/`apk_chunk`/`apk_end`, 안경이 SHA-256 검증 후 `apk_result`로 응답하고 설치 화면을 엽니다.
- **v1.3 — 자동 펌업 항상 켜짐**: `UpdatePolicy.AUTO_PUSH_ALWAYS_ON` (모든 Balni 앱 공통). 펌업 화면의 토글 대신 `● 자동 펌업: 항상 켜짐 (모든 Balni 앱 공통) …` 상태 줄을 표시.
- **v1.3 — 펌업 다운로드 비밀번호 게이트**: 폰 업데이트 · 안경 펌업 다운로드 전 `UpdatePasswordGate` 4자리 숫자 비밀번호 다이얼로그(매번 공란 · `numberPassword` 마스킹 · 자동 채우기/저장 없음 · 힌트 `비밀번호 입력`). `UpdatePasswordPolicy` 가 **솔트 + SHA-256 해시**로만 검증하고 원문은 저장소·APK 어디에도 없습니다. 자동 안경 펌업은 이미 받아 둔 APK 만 전송(`allowNetworkDownload = manual`)하며, 새 다운로드는 비밀번호 게이트를 거친 수동 경로만 가능합니다.

### 8. 자동 감시 · 설정 저장 · 후원 (v1.1)
- **자동 감시**: `Prefs.autoMonitorEnabled`(기본 `true`). 상단 상태 카드 맨 위의 `● 자동 감시: 켜짐/꺼짐` 표시와 `[자동 감시 시작]` / `[자동 감시 중지]` 버튼(`MonitorPolicy`). `AutoPlanNotificationListenerService` 는 켜져 있을 때만 알림을 처리합니다.
- **`[설정 저장]`**: 키워드·감시할 앱·대상 캘린더·Gemini 키 카드 하단. 입력·선택을 고치면 `변경 사항이 있습니다 — [설정 저장]을 누르세요`, 누르면 저장 후 `"설정이 저장되었습니다"` 토스트 + `✓ 설정이 저장되었습니다` 상태 문구(`SettingsPolicy`).
- **`☕ 커피 한 잔 후원하기`**: 하단 카드. 기본 카카오페이 송금 링크 `https://qr.kakaopay.com/281006011000037244641399`(내비·부동산 앱과 동일). 버튼 → `1,000원` / `2,000원` 선택 다이얼로그 → 고른 금액 기록 후 링크를 카카오페이 앱/브라우저로 실행. `후원 링크 변경`(버튼 길게 누르기도)으로 다른 링크·기본값 복원(`DonationPolicy`).

### 9. 메일 감시 — 네이버 메일 · 지메일 (v1.2)
- **패키지 감지**: `com.nhn.android.mail`(네이버 메일) · `com.google.android.gm`(지메일). 기본 감시 목록에 포함되며 감시 목록에서 각각 ON/OFF.
- **메일 내용 필터 (`MailNotificationFilter`)** — 알림 리스너가 받은 메일 알림의 제목·본문을 일정 파이프라인에 넣기 전에 거릅니다.
  - **광고·프로모션**: `[광고]`, 쿠폰, 할인, 특가, 세일, 최저가, 무료배송, 포인트 적립, 뉴스레터, 수신거부, unsubscribe … 가 있으면 일정으로 보지 않습니다. 단 `예약 확정`·`예약번호`·`발권` 같은 확정 신호가 함께 있으면 약한 광고 표현(할인·혜택 안내 등)은 통과합니다.
  - **요약·인증·보안 알림**: `새 메일 3통`, `메일이 도착했습니다`, 인증번호, 로그인 시도, 비밀번호 재설정, 2단계 인증 등은 건너뜁니다.
  - **예약/마감 키워드**: `예약 · 마감 · 접수 · 신청 · 확정 · 발권 · 체크인 · 방문 · 내방 · 예매 · 출발 · 도착 · 티켓 · 공연 · 납부 · 결제일 · 만료 · 반납` 을 메일 본문에서 찾습니다. 이 키워드는 사용자의 포함 키워드에 더해 **메일 알림에서만** 적용됩니다(기본 키워드에 없는 `마감` 도 메일에서는 잡힘).
  - **중복 알림**: 같은 메일 알림이 10분 안에 다시 오면 한 번만 처리합니다. 등록 중복은 기존 `DuplicateGuard`(원문 해시 · 같은 시간대+유사 제목 · 기기 캘린더)가 한 번 더 막습니다.
- **날짜 형식 확장**: 메일에서 흔한 `2026.12.22 (화) 14:00` · `2026-12-22 10:30` 점·하이픈 날짜를 `KoreanScheduleParser` 가 읽습니다.
- 메일에서 온 일정은 등록 내역·안경 HUD 에 출처가 `네이버 메일` / `지메일` 로 표시됩니다.

### 10. 공통 안전장치 · 단순화 (v1.2)
- **`CrashRecorder`** — 비정상 종료 시 시각·스레드·예외·스택을 이 휴대폰 `filesDir/crash_log.txt` 에만 기록(최대 96KB, 오래된 것부터 정리). 다음 실행 때 요약 안내를 한 번 보여 주고, ⚙️ 권한 · 세부 설정 → `자가 크래시 기록` 에서 보기·지우기.
- **`onTimeout()` 안전 종료** — `GlassesLinkService`(전경 서비스 connectedDevice)가 Android 15+ 에서 시스템 정리 요청을 받으면 예외 없이 전경 알림 반납·서버 정리 후 종료. `AutoPlanNotificationListenerService.onTimeout` 도 안전 종료.
- **백그라운드 예외 방어** — 전경 승격 실패(백그라운드 시작 제한)·서비스 시작/해제·알림 처리·작업 스레드(수신/확인 대기/실행취소) 예외를 잡아 앱이 죽지 않게 하고 크래시 기록만 남깁니다.
- **edge-to-edge 인셋** (`EdgeInsetPolicy`) — 상태바·컷아웃·내비게이션 바·키보드(IME) 중 큰 쪽만큼 패딩.

### 11. v1.3 — 설정 크래시 수정 · 감시목록 보존 · 자동 펌업 상시 ON · 펌업 비밀번호 게이트
- **설정 크래시 근본 원인**: v1.2 의 `SettingsActivity` 가 `AndroidManifest.xml` 에 등록되지 않아 ⚙ 드롭다운 → `startActivity` 시 `ActivityNotFoundException` 으로 앱이 즉시 종료되던 문제를 매니페스트 등록으로 수정(+ `openSettingsPanel` 예외 방어).
- **감시 목록 보존**: `AppSourceFilter.mergeMailSources` — 기존 항목 보존 + 네이버 메일·지메일만 추가(1회성 깃발 `watched_apps_mail_merged`). 감시 목록 화면 라벨/체크 상태는 `UiPolicy.WATCH_ITEMS`·`watchChecklist`.
- **패키지 가시성**: `<queries><package android:name="com.nhn.android.calendar" /></queries>` — Android 11+ 에서 `[캘린더 열기]` 의 네이버 캘린더 우선 열기 수정.
- **자동 펌업 항상 켜짐 · 비밀번호 게이트** — [7. 자동 업데이트 · 안경 무선 펌업](#7-자동-업데이트--안경-무선-펌업) 참고.

## 검증

- 전체 단위·시뮬레이션 테스트 **159개 통과, 실패 0** — shared 116 · phone 38 · glasses 5
  - `KoreanScheduleParserTest` 31 · `KeywordFilterTest` 8 · `DuplicateGuardTest` 7 · `CalendarMappingTest` 5 · `GeminiScheduleSupportTest` 5 · `ProtocolTest` 5 · `HudLayoutTest` 8 · `UpdateSystemTest` 8 · `StateCodecTest` 2 · `AppSourceFilterTest` 9 · `KeywordAlertTest` 6 · `EndToEndSimulationTest` 9 (안에 50회 무작위 스트레스 포함) · `PreviewExportTest` 1 · `MailNotificationFilterTest` 12 · `PhoneContractTest` 4 · `V11PolicyTest` 10 · `V12SimpleUiTest` 7 · `GlassesHudTest` 5
  - **v1.3 추가 테스트** — `V13FixAndPasswordTest` 17개 (매니페스트 SettingsActivity 등록 회귀 방지 · 네 패널 실행 계약 · queries 네이버 캘린더 · 감시 목록 7줄 라벨·체크 상태 · v1.1 저장값 6개 체크 · 커스텀 조합 보존 · 1회성 마이그레이션 · 자동 펌업 항상 켜짐·상태 표시·토글 제거 · 비밀번호 통과/차단 · 솔트+SHA-256 · 평문 비노출 · 다이얼로그 게이트 · 게이트 배선 · 자동 펌업 캐시 전용 · v1.3 버전·자산 이름)
  - **v1.2 추가 테스트** — `MailNotificationFilterTest` 12 · `V12SimpleUiTest` 7 · `KoreanScheduleParserTest` 31(점/하이픈 날짜) · `AppSourceFilterTest` 8
- **끝에서 끝까지 시뮬레이션** — 알림 수신 → (메일이면 광고·요약 필터) → 키워드 필터 → 한국어 파싱 → 중복 방지 → 캘린더 매핑 → BT 패킷 → 안경 480×640 HUD 겹침 0건. 50회 무작위 스트레스 포함.
- **키워드 알림 검증** — 날짜·시간 없는 키워드 일치 → 키워드 알림만 전송·일정 등록 0건, 같은 알림 반복 시 1회만, 키워드 알림 OFF 시 날짜+시간 메시지만 처리, 네이버 캘린더 알림 재수신 → `DuplicateGuard` 중복 차단.
- **HUD 겹침 검사** — 요약·상세·대기·키워드 알림·긴 문구·오늘 목록 16건(외 N건) 모두 `HudOverlapChecker.check` 빈 결과.
- **APK** — `aapt2 dump badging` → 폰·안경 둘 다 `versionCode='4' versionName='1.3'`, `targetSdkVersion:'36'` (`package: com.balni.autoplan.phone` / `com.balni.autoplan.glasses`), `apksigner` 인증서 SHA-256 `e1044484…7a8462` (기존 Balni 앱과 같은 debug 키).
- **원격 재다운로드 검증** — `apk-latest` 릴리스에서 두 APK 와 `sha256.txt` 를 다시 받아 `sha256sum -c sha256.txt` OK.
  - `BalniAutoPlan-Phone-v1.3.apk` — `a536c633a3291ed0074515d7bf746857da158cddfaf502c8d30d062eb1f5fa77`
  - `BalniAutoPlan-Glasses-v1.3.apk` — `9f7e699ac1f5f3e2b9f1c1e1f2bb0088ea8535b5082cf886c40f7978ad1371f5`
- **APK 매니페스트·dex 문구 확인** — `com.balni.autoplan.phone.SettingsActivity` · `queries com.nhn.android.calendar` · `감시 목록 (앱·메일)` · `watched_apps_mail_merged` · `펌업 비밀번호` · `비밀번호 입력` · `비밀번호가 맞지 않습니다.` · `자동 펌업: 항상 켜짐` · `UpdatePasswordGate` · `UpdatePasswordPolicy`. 평문 비밀번호는 dex·리소스·매니페스트에 없음.
- 실기기(성실님 휴대폰·로키드 안경) 동작은 직접 설치해 확인해야 합니다 — 여기서 확인한 것은 테스트·빌드·서명·릴리스 배포까지입니다.

## 저장소 구조

```
balni-autoplan/
├── shared/    순수 Kotlin/JVM — 모델·필터·파서·중복 방지·캘린더 매핑·프로토콜·HUD 레이아웃·업데이트·워크플로
│   └── src/main/java/com/balni/autoplan/shared/
│       ├── filter/   KeywordFilter, AppSourceFilter, MailNotificationFilter
│       ├── parser/   KoreanScheduleParser, GeminiScheduleSupport
│       ├── dedup/    DuplicateGuard
│       ├── calendar/ CalendarMapping
│       ├── protocol/ AutoPlanMessages, StateCodec
│       ├── hud/      HudLayoutEngine, HudOverlapChecker
│       ├── workflow/ AutoPlanWorkflow
│       ├── update/   ApkTransfer, ReleaseManifest, UpdatePolicy
│       └── model/, text/, parse/ (MiniJson)
├── phone/     com.balni.autoplan.phone — MainActivity(심플 메인), SettingsActivity(⚙ 4패널), NotificationListenerService, GlassesLinkService,
│              GlassesLink, AndroidCalendarStore, CalendarAppOpener, GeminiClient, UpdateManager,
│              AutoPlanRuntime, AutoPlanNotifier, Prefs, MonitorPolicy, SettingsPolicy, DonationPolicy,
│              UiPolicy, EdgeInsetPolicy, CrashRecorder
├── glasses/   com.balni.autoplan.glasses — HudActivity, HudView, HudState, BluetoothClient
├── docs/      릴리스 노트·릴리스 본문·워크플로 원문
├── screenshots/ preview_phone_v1_0.png, preview_glasses_v1_0.png, preview_phone_v1_1.png, preview_glasses_v1_1.png,
│              preview_phone_v1_2_main.png, preview_phone_v1_2_settings.png, preview_phone_v1_3_update.png
├── tools/     render_preview.py
└── dist/      릴리스 자산(BalniAutoPlan-*-v1.3.apk, sha256.txt)
```

## 빌드·테스트

```bash
export JAVA_HOME=/workspace/toolchain/jdk17 ANDROID_HOME=/workspace/toolchain/sdk
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew :shared:testDebugUnitTest :phone:testDebugUnitTest :glasses:testDebugUnitTest
./gradlew :phone:assembleRelease :glasses:assembleRelease
python3 tools/render_preview.py   # 예상화면 (HUD JSON 은 :shared:testDebugUnitTest 가 exports)
```

## 개인정보·권한

- 수집한 알림·문자 내용은 **이 휴대폰 안에서만** 처리합니다. 외부 서버로 보내지 않습니다. (단, `Gemini 무료 API 키`를 입력한 경우 모호한 문장만 Google Gemini API로 전송합니다.)
- API 키(Gemini)는 이 휴대폰의 `SharedPreferences`에만 저장되며 소스·APK·저장소에 들어가지 않습니다.
- 사용 권한: 알림 접근(NotificationListenerService), 캘린더 읽기/쓰기, 블루투스 연결, 알림 표시, 전경 서비스(connectedDevice), 앱 업데이트 설치, 인터넷(업데이트 확인·선택형 Gemini).
- 비공식 크롤링·스크래핑·샘플 키 하드코딩을 하지 않습니다.
