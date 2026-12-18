> [!WARNING]
> ### ⚠️ 다운로드 주의 — 개인 개발·테스트용 저장소입니다
>
> **이 저장소와 APK 빌드는 개인 실험·개발 중인 테스트 빌드이며, 모든 기기·환경에서 검증되지 않았습니다. 일반 사용자는 다운로드 및 설치하지 마세요.**

VERSION_CODE=1
VERSION_NAME=1.0

# Balni 오토플랜 v1.0 (versionCode 1)

카카오톡·문자·공유 시트 알림에서 키워드와 일정을 찾아, 기기에 동기화된 캘린더(구글 캘린더·삼성/로컬 캘린더 등)에 **자동 등록**하고 **로키드 AI 글래스 480×640 HUD**로 알려 주는 폰·안경 두 APK 앱입니다. **사용 제한 0 · 완전 무료**, 비공식 크롤링·서버 없음.

## 내려받기
| 파일 | 설명 |
| --- | --- |
| `BalniAutoPlan-Phone-v1.0.apk` | 폰 앱 — `com.balni.autoplan.phone`, versionCode 1, versionName 1.0 |
| `BalniAutoPlan-Glasses-v1.0.apk` | 로키드 안경 앱 — `com.balni.autoplan.glasses`, versionCode 1, versionName 1.0 |
| `sha256.txt` | 두 APK 의 SHA-256 (앱이 내려받은 APK 를 이 값과 대조한 뒤에만 설치합니다) |

- `BalniAutoPlan-Phone-v1.0.apk` — `1f7316738a64bb644cf884e0b1c7e80dd0a2346d583fd4b1cf0d4bf4ff329ef3`
- `BalniAutoPlan-Glasses-v1.0.apk` — `48ce581b30afef971aa41424232a87efd78a4687bae5c2aa09c40cb847137ee6`

## v1.0 기능

### 수집
- **카톡·문자 알림**: `NotificationListenerService` — 카카오톡(`com.kakao.talk`), 삼성 메시지(`com.samsung.android.messaging`), 구글 메시지(`com.google.android.apps.messaging`), 구 문자(`com.android.mms`), 네이버 캘린더(`com.nhn.android.calendar`), 네이버(`com.nhn.android.search`).
- **감시할 앱 선택**: 체크박스 `카카오톡` · `문자` · `네이버 캘린더` · `네이버` · `전체 앱`. 기본값은 앞의 네 앱 켜짐, 전체 앱 꺼짐. 선택한 앱의 알림만 통과시킵니다.
- **공유 시트**: 다른 앱에서 글을 공유(`ACTION_SEND` text/plain) → Balni 오토플랜 → 같은 파이프라인.
- **직접 입력 테스트창**: 메시지 원문을 붙여 넣어 시험.

### 키워드 알림
- **키워드 알림 ON/OFF 스위치** + 포함 키워드/제외 키워드 입력란.
- **기본 포함 키워드 `생일, 약속, 모임, 예약`** — 쉼표(,) · 하이픈(-) · 줄바꿈으로 여러 개, 자유롭게 수정.
- 분리 규칙 `Regex("[,\\-\\n]+")`, 앞뒤 공백 제거·중복 제거. 제외 키워드가 있으면 탈락, 포함 키워드가 있으면 하나 이상 일치해야 통과.
- **포함 키워드가 비어 있으면** 날짜+시간이 있는 모든 메시지를 대상으로 처리.
- 키워드 알림이 꺼져 있으면 포함 키워드를 쓰지 않고 날짜+시간 메시지만 일정으로 처리.
- **키워드는 맞는데 날짜·시간이 없으면** 일정으로 등록하지 않고 **키워드 알림**만 보냅니다(폰 시스템 알림 + 안경 `keyword_alert` 화면). 같은 알림 반복은 한 번만.

### 무료 온디바이스 일정 추출 + 선택형 Gemini 무료 키
- `KoreanScheduleParser` (전부 폰 안에서, 무료): 오늘/내일/모레/글피 · 이번주/다음주/차주 요일 · 주말 · `M/D` · `M월 D일` · `YYYY년 M월 D일` · 오전/오후/아침/점심/저녁/밤/새벽/낮 `N시(M분)` · `N시 반` · `HH:mm` · `N시~M시` 범위 · 소요시간 · `@`/`장소:`/`…에서` 장소 · 제목 추출.
- **선택형 Gemini 무료 키**: 사용자가 본인 키를 입력한 경우에만, 온디바이스 결과가 없거나 모호할 때 호출. 무료 Flash 계열(`gemini-3.8-flash` → `gemini-3.6-flash` → `gemini-3.5-flash-lite`) 시도, 실패 시 온디바이스 결과로 폴백. 키는 이 휴대폰에만 저장.

### 캘린더 자동 등록 (`CalendarContract`)
- **대상 캘린더 선택기**: 기기에 동기화된 모든 쓰기 가능한 캘린더(`CalendarContract.Calendars`, `ACCESS_LEVEL >= CAL_ACCESS_CONTRIBUTOR(500)`)를 목록으로 불러와 고릅니다 — 구글 캘린더(`ssil247@gmail.com` 등), 삼성/로컬 캘린더 등. 기본값은 `ssil247@gmail.com` 계정 캘린더 우선.
- `CalendarContract.Events` 에 제목·시작/종료(Asia/Seoul)·장소·설명·10분 전 알림 등록.
- **자동 등록 / 확인 후 등록** 토글. 확인 후 등록에서는 확인 대기 카드의 `[등록]`/`[무시]`.
- **중복 방지(`DuplicateGuard`)**: 원문 해시 · 동일 시간대(±5분)+유사 제목 · 기기 캘린더 기존 일정(설명 `autoplan:<해시>` 포함). 예) 카톡으로 등록한 일정을 **네이버 캘린더 알림이 다시 알려 와도 중복 등록하지 않습니다.**
- **원터치 실행취소**: 등록 내역의 `[실행취소]` → `CalendarContract.Events` 행 삭제 · `실행취소됨` 표시.
- **`[캘린더 열기]`**: `com.nhn.android.calendar`(네이버 캘린더 앱)이 설치되어 있으면 **우선 네이버 캘린더 앱**으로 열고, 없으면 **기본 캘린더 앱(`CalendarContract.CONTENT_URI`)**으로 엽니다. 네이버 캘린더 서버 직접 API·크롤링은 쓰지 않습니다(공식 지원 없음).

### 로키드 안경 HUD (`:glasses`, 480×640 · `#00FF66` on `#000000`)
- 새 일정 등록 시 블루투스 SPP(`Glasses_7727`)로 `schedule` 패킷 → **방금 등록된 일정(날짜/시간/제목/매칭 키워드/장소/캘린더) + 오늘 등록된 일정 목록**을 겹침 0건으로 표시.
- 키워드 전용 알림은 `keyword_alert` 패킷 → `[키워드 알림]` 화면.
- 길게 = 상세, 한 번 탭 = 마지막 일정 다시 요청, 두 번 탭 = 종료. 새 일정 TTS 안내.
- 상태줄 y=60(안경 OS 상단 바 회피), `HudOverlapChecker`로 글자 겹침 0건 검사.

### 업데이트 · 안경 무선 펌업
- GitHub Release `apk-latest` 확인 → `VERSION_CODE`/`VERSION_NAME` 비교. 자산 이름은 버전마다 바뀌며 접두사(`BalniAutoPlan-Phone-`, `BalniAutoPlan-Glasses-`)로 찾습니다.
- `sha256.txt` 와 내려받은 APK SHA-256 이 같을 때만 설치. `Accept-Encoding: identity` 로 원본 바이트 수신.
- 연결 시 안경 `version_info` 확인 → 자동 펌업(기본 켜짐)·수동 `안경 자동 펌업` → 조각 전송 → 안경 SHA-256 검증 → 설치 화면.

## 검증
- 전체 단위·시뮬레이션 테스트 **108개 통과, 실패 0** — shared 99 · phone 4 · glasses 5
- 끝에서 끝까지 시뮬레이션: 알림 수신 → 키워드 필터 → 한국어 파싱 → 중복 방지 → 캘린더 매핑 → BT 패킷 → 안경 480×640 HUD 겹침 0건 (+ 50회 무작위 스트레스)
- 키워드 알림: 날짜·시간 없음 → 키워드 알림만, 반복 1회, OFF 시 날짜+시간만, 네이버 캘린더 재수신 → 중복 차단
- APK: `aapt2 dump badging` → 폰·안경 모두 `versionCode='1' versionName='1.0'`, `apksigner` debug 인증서 SHA-256 `e1044484…7a8462` (기존 Balni 앱과 동일 키)
- 원격 재다운로드 `sha256sum -c sha256.txt` → 두 APK 모두 OK
- 실기기 설치는 직접 확인이 필요합니다.

## 미리보기
- `screenshots/preview_phone_v1_0.png` — 폰 화면 (키워드 알림 설정·감시 앱·대상 캘린더·등록 내역 `[실행취소]`/`[캘린더 열기]`)
- `screenshots/preview_glasses_v1_0.png` — 안경 480×640 HUD (새 일정 등록 + 오늘 목록 · 키워드 알림 · 상세 · 대기)
