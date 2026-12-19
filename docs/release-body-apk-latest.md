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
- **원인**: v1.2 의 `SettingsActivity` 가 `AndroidManifest.xml` 에 등록되지 않아, ⚙ 드롭다운 4줄 중 어느 것을 눌러도 `ActivityNotFoundException` 으로 앱이 즉시 종료됐습니다.
- **수정**: 매니페스트에 `SettingsActivity` 등록(`exported="false"`, `parentActivityName=".MainActivity"`, `adjustResize`) + `MainActivity.openSettingsPanel` 에 예외 방어(크래시 기록+토스트). 4개 패널(📋 감시 목록 · ⚙️ 권한 · 세부 설정 · 🔄 펌업 · ☕ 후원하기) 모두 정상 열립니다.

### 2. 기존 감시 목록(카카오톡 · 문자 · 네이버 캘린더 · 네이버 등) 보존
- 저장돼 있던 감시 항목은 **하나도 지우거나 덮어쓰지 않습니다.** 기존 토큰(순서·사용자 커스텀 조합 포함)을 그대로 둔 채 **네이버 메일 · 지메일 두 개만 뒤에 추가**합니다(`AppSourceFilter.mergeMailSources`).
- 추가는 **1회만**(`watched_apps_mail_merged`) — 이후 설정에서 메일을 꺼 저장하면 다시 켜지 않습니다. 기존 키워드·대상 캘린더·등록 방식 등 다른 설정은 변경 없음.
- 감시 목록 화면: `카카오톡 · 문자 · 네이버 캘린더 · 네이버 · 네이버 메일 · 지메일 · 전체 앱`.

### 3. 앱 전반 꼬임 전수 점검
- `<queries><package android:name="com.nhn.android.calendar" /></queries>` 추가 — Android 11+ 에서 `[캘린더 열기]` 가 네이버 캘린더 앱 설치를 확인하지 못하던 문제 수정.
- 매니페스트 등록 4종(Activity 2 · 알림 리스너 서비스 · 전경 서비스 · FileProvider) 및 예외·누수·lateinit·스레드 정리 전수 확인.

### 4. 자동 펌업 항상 켜짐
- 자동 펌업은 모든 Balni 앱과 같이 항상 켜짐(`UpdatePolicy.AUTO_PUSH_ALWAYS_ON`). 펌업 화면에 `● 자동 펌업: 항상 켜짐 (모든 Balni 앱 공통) …` 상태 줄을 표시하고 토글을 없앴습니다.

### 5. 펌업 다운로드 비밀번호 잠금
- 폰 업데이트 · 안경 펌업 다운로드 전 **4자리 숫자 비밀번호 입력 다이얼로그**(매번 공란 · 숫자 마스킹 · 자동 채우기/저장 없음 · 힌트 `비밀번호 입력`). 틀리면 `비밀번호가 맞지 않습니다.` 후 내려받지 않습니다.
- 비밀번호 원문은 저장소·APK 어디에도 없고 **솔트 + SHA-256 해시**로만 검증합니다. 자동 안경 펌업은 이미 받아 둔 APK 만 전송하며, 새 다운로드는 비밀번호 게이트(수동)만 가능합니다.

### 6. 예상화면 · 검증
- `screenshots/preview_phone_v1_3_update.png` — 펌업 화면 + 비밀번호 다이얼로그.
- 전체 단위·시뮬레이션 테스트 **159개 통과, 실패 0** — shared 116 · phone 38 · glasses 5 (v1.3 신규 `V13FixAndPasswordTest` 17개).
- APK: `versionCode='4' versionName='1.3'`, `targetSdkVersion:'36'`, `apksigner` 인증서 SHA-256 `e1044484…7a8462` (v1.0~v1.2 와 동일 키 → 덮어쓰기 업데이트 가능).
- 원격 `sha256sum -c sha256.txt` OK. 평문 비밀번호는 dex·리소스·매니페스트에 없음.
