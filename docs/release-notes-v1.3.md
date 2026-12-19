> [!WARNING]
> ### ⚠️ 다운로드 주의 — 개인 개발·테스트용 저장소입니다
>
> **이 저장소와 APK 빌드는 개인 실험·개발 중인 테스트 빌드이며, 모든 기기·환경에서 검증되지 않았습니다. 일반 사용자는 다운로드 및 설치하지 마세요.**

VERSION_CODE=4
VERSION_NAME=1.3

# Balni 오토플랜 v1.3 (versionCode 4)

카카오톡·문자·**메일(네이버 메일 · 지메일)** 알림에서 키워드와 일정을 찾아, 기기에 동기화된 캘린더에 **자동 등록**하고 **로키드 AI 글래스 480×640 HUD**로 알려 주는 폰·안경 두 APK 앱입니다. **사용 제한 0 · 완전 무료**, 비공식 크롤링·서버 없음.

## 내려받기
| 파일 | 설명 |
| --- | --- |
| `BalniAutoPlan-Phone-v1.3.apk` | 폰 앱 — `com.balni.autoplan.phone`, versionCode 4, versionName 1.3 |
| `BalniAutoPlan-Glasses-v1.3.apk` | 로키드 안경 앱 — `com.balni.autoplan.glasses`, versionCode 4, versionName 1.3 |
| `sha256.txt` | 두 APK 의 SHA-256 (앱이 내려받은 APK 를 이 값과 대조한 뒤에만 설치합니다) |

- `BalniAutoPlan-Phone-v1.3.apk` — `a536c633a3291ed0074515d7bf746857da158cddfaf502c8d30d062eb1f5fa77`
- `BalniAutoPlan-Glasses-v1.3.apk` — `9f7e699ac1f5f3e2b9f1c1e1f2bb0088ea8535b5082cf886c40f7978ad1371f5`

## v1.3 변경 사항

### 1. 설정 메뉴 클릭 시 앱이 즉시 종료되던 크래시 수정 (근본 원인)
- **원인**: v1.2 에서 새로 만든 `SettingsActivity` 가 `phone/src/main/AndroidManifest.xml` 에 **등록되지 않았습니다**. 메인 우측 상단 ⚙ 드롭다운 4줄 중 어느 것을 눌러도 `startActivity(SettingsActivity.intent(this, panel))` → `ActivityNotFoundException` 이 나고 앱이 그대로 종료됐습니다.
- **수정**: 매니페스트에 `<activity android:name=".SettingsActivity" android:exported="false" android:parentActivityName=".MainActivity" android:windowSoftInputMode="adjustResize" />` 등록. `MainActivity.openSettingsPanel` 에도 `ActivityNotFoundException` 방어(크래시 기록 + 토스트)를 넣어, 같은 사고가 나도 앱 전체가 죽지 않습니다. 4개 패널(📋 감시 목록 · ⚙️ 권한 · 세부 설정 · 🔄 펌업 · ☕ 후원하기) 모두 정상 열립니다.
- 회귀 방지 계약 테스트: 매니페스트에 `SettingsActivity` 가 있는지 XML 파싱으로 검사하고, 네 패널 키·팝업 줄 순서·`EXTRA_PANEL` 전달을 검증합니다.

### 2. 기존 감시 목록(카카오톡 · 문자 · 네이버 캘린더 · 네이버 등) 보존
- v1.1 메인 화면에 있던 감시 체크박스가 v1.2 에서 `📋 감시 목록` 화면으로 옮겨졌는데, 그 화면이 크래시로 열리지 않아 사라진 것처럼 보였습니다. **저장된 감시 목록은 삭제되지 않았고, 이제 화면에서 그대로 보입니다.**
- **기존 항목은 하나도 지우거나 덮어쓰지 않습니다.** v1.1·v1.2 때 저장된 감시 목록(기본값이든 사용자가 직접 고친 조합이든, 순서까지)을 그대로 보존하고, 빠져 있는 **네이버 메일 · 지메일 두 개만 목록 뒤에 추가**합니다(`AppSourceFilter.mergeMailSources`). 강제 초기화 없음.
- 이 추가는 **1회만** — `Prefs` 의 `watched_apps_mail_merged` 깃발로 처리해, 이후 사용자가 v1.3 설정 화면에서 메일을 꺼 저장하면 다시 켜지 않습니다.
- 감시 목록 화면은 `카카오톡 · 문자(삼성·구글 메시지) · 네이버 캘린더 · 네이버 · 네이버 메일 · 지메일 · 전체 앱` 7줄을 그대로 보여 주며, 기존 키워드(기본 `생일, 약속, 모임, 예약`)·제외 키워드·대상 캘린더·등록 방식·Gemini 키·후원 링크 등 기존 설정값과 기능은 하나도 바꾸지 않았습니다.

### 3. 앱 전반 꼬임 전수 점검
- **Android 11+ 패키지 가시성**: 매니페스트에 `<queries><package android:name="com.nhn.android.calendar" /></queries>` 추가 — 그동안 `[캘린더 열기]` 가 네이버 캘린더 앱 설치 여부를 확인하지 못해 기본 캘린더로만 열리던 문제를 고쳤습니다.
- **AndroidManifest**: 엔트리 Activity(MainActivity·SettingsActivity), 알림 리스너 서비스, 전경 서비스(GlassesLinkService, connectedDevice), FileProvider 4종의 등록·`exported` 명시를 전수 확인.
- **예외·누수 점검**: `MainActivity`·`SettingsActivity`(4 패널 초기화·`EdgeInsetPolicy`·`PopupWindow` 콜백)·`AutoPlanNotificationListenerService`·`GlassesLinkService`·`GlassesLink`·`AutoPlanRuntime`·`UpdateManager`·`CrashRecorder` 의 NPE·lateinit 접근·스레드/리스너 등록 해제·다운로드/설치 콜백 생명주기·미등록 리소스 참조를 훑어 위 수정 외에는 결함을 찾지 못했습니다.
- **감시 목록 화면 라벨**: `UiPolicy.WATCH_ITEMS`·`watchChecklist` 로 옮겨 6개 항목 라벨·체크 상태를 계약 테스트로 고정했습니다.

### 4. 자동 펌업 항상 켜짐
- **자동 펌업은 모든 Balni 앱과 같이 항상 켜짐**입니다(`UpdatePolicy.AUTO_PUSH_ALWAYS_ON`). 예전에 저장된 OFF 값이 있어도 동작은 항상 켜진 상태로 봅니다.
- 🔄 펌업 화면의 `연결 시 안경 자동 펌업` 토글을 없애고, 그 자리에 **`● 자동 펌업: 항상 켜짐 (모든 Balni 앱 공통) — 연결된 안경에는 받아 둔 최신 앱을 자동 전송하고, 새 펌업 다운로드는 비밀번호를 입력하면 시작합니다.`** 상태 줄을 명확히 표시합니다.
- 안경이 연결되면(`hello` · `version_info` · 연결 직후) 최신 릴리스와 안경 버전을 비교해 자동 펌업을 판단하며, 아직 받아 두지 않은 새 안경 앱은 상태줄에 `새 안경 앱 v… 있음 — 🔄 펌업 → 안경 자동 펌업에서 비밀번호를 입력하면 내려받아 보냅니다` 로 안내합니다.

### 5. 펌업 다운로드 비밀번호 잠금
- **폰 업데이트 다운로드 · 안경 펌업(새 안경 APK 내려받기)** 을 시작하기 전에 **4자리 숫자 비밀번호 입력 다이얼로그**를 띄우고, 맞는 비밀번호일 때만 내려받습니다(내비 v5.0 과 같은 방식).
- 입력란은 **매번 완전 공란**에서 시작 · **숫자 마스킹**(`numberPassword`) · 자동 채우기/저장 없음(`importantForAutofill = NO`, `isSaveEnabled = false`) · 힌트는 `비밀번호 입력`(숫자 미노출) · 4자리 길이 제한. 틀리면 `비밀번호가 맞지 않습니다.` 를 보여 주고 다이얼로그를 닫지 않은 채 입력란만 비웁니다.
- 비밀번호 원문은 코드·리소스·주석·문서·테스트 어디에도 남기지 않고, **솔트(`BalniAutoPlanUpdateGate!v1.3#salt-2026`) + SHA-256 해시**로만 상수시간 비교 검증합니다(`UpdatePasswordPolicy`).
- **자동 펌업 경로는 이미 내려받아 둔 APK 만 전송**하며 새로 내려받지 않습니다(`UpdateManager.downloadBlocking(allowNetworkDownload = manual)`). 새 다운로드는 비밀번호 게이트를 거친 수동 경로(폰 업데이트 · 안경 펌업)만 가능합니다.

### 6. 예상화면
- `screenshots/preview_phone_v1_3_update.png` — 왼쪽: 🔄 펌업 (업데이트) 화면(자동 펌업 항상 켜짐 상태 표시) / 오른쪽: 펌업 비밀번호 입력 다이얼로그(공란 · 숫자 마스킹 · 자동채우기 없음).
- 메인·감시 목록·안경 HUD 화면 구성은 v1.2 와 같습니다(`preview_phone_v1_2_main.png` · `preview_phone_v1_2_settings.png` · `preview_glasses_v1_1.png`).

## 검증
- 전체 단위·시뮬레이션 테스트 **159개 통과, 실패 0** — shared 116 · phone 38 · glasses 5 (v1.2 141개 대비 +18)
  - v1.3 추가: `V13FixAndPasswordTest` 17개 — 매니페스트 SettingsActivity 등록·exported·네 패널 실행 계약·queries 네이버 캘린더 · 감시 목록 7줄 라벨/체크 상태·v1.1 저장값 6개 체크·커스텀 조합 보존·1회성 마이그레이션 · 자동 펌업 항상 켜짐·상태 표시·토글 제거 · 비밀번호 통과/차단·솔트+SHA-256·평문 비노출(저장소 전체 스캔) · 다이얼로그 게이트(공란·마스킹·힌트·autofill 차단) · 폰/안경 다운로드 게이트 배선(게이트 2곳) · 자동 펌업 캐시 전용 · v1.3 버전·자산 이름
  - `AppSourceFilterTest` 9개(v1.3 `mergeMailSources` 보존·추가) · `V12SimpleUiTest` 7개 갱신 · `V11PolicyTest` 10 · `PhoneContractTest` 4 · `GlassesHudTest` 5
- **APK** — `aapt2 dump badging` → 폰·안경 둘 다 `versionCode='4' versionName='1.3'`, `targetSdkVersion:'36'` (`com.balni.autoplan.phone` / `com.balni.autoplan.glasses`), `apksigner` 인증서 SHA-256 `e1044484…7a8462` (v1.0~v1.2 와 같은 debug 키 → 덮어쓰기 업데이트 가능)
- **APK 매니페스트·dex 문구 확인** — `com.balni.autoplan.phone.SettingsActivity` · `queries com.nhn.android.calendar` · `감시 목록 (앱·메일)` · `watched_apps_mail_merged` · `펌업 비밀번호` · `비밀번호 입력` · `비밀번호가 맞지 않습니다.` · `자동 펌업: 항상 켜짐` · `UpdatePasswordGate` · `UpdatePasswordPolicy`. 평문 비밀번호는 dex·리소스·매니페스트 어디에도 없음.
- **원격 재다운로드 검증** — `apk-latest` 릴리스에서 두 APK 와 `sha256.txt` 를 다시 받아 `sha256sum -c sha256.txt` OK.
- 실기기(성실님 휴대폰·로키드 안경) 동작은 직접 설치해 확인해야 합니다 — 여기서 확인한 것은 테스트·빌드·서명·릴리스 배포까지입니다.
