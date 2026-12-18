package com.balni.autoplan.phone

import com.balni.autoplan.shared.filter.AppSourceFilter

/**
 * `[설정 저장]` 버튼 정책 — v1.1.
 *  · 키워드(포함·제외) · 감시할 앱 · 대상 캘린더 · Gemini 키 카드 하단의 `[설정 저장]` 을 누르면
 *    그 카드의 입력값을 한 번에 다듬어 저장하고 `"설정이 저장되었습니다"` 토스트·상태 문구를 띄운다.
 *  · 저장하기 전까지 입력란의 글자는 `Prefs` 에 들어가지 않는다.
 */
object SettingsPolicy {

    const val SAVED_MESSAGE: String = "설정이 저장되었습니다"
    const val DIRTY_MESSAGE: String = "변경 사항이 있습니다 — [설정 저장]을 누르세요"

    fun normalizeInclude(raw: String): String = raw.trim()

    fun normalizeExclude(raw: String): String = raw.trim()

    fun normalizeGeminiKey(raw: String): String = raw.trim()

    /** 감시할 앱을 하나 이상 골랐는가 — 모두 해제한 상태는 저장하지 않는다 */
    fun canSaveWatchedApps(selection: AppSourceFilter.Selection): Boolean =
        selection.kakao || selection.sms || selection.naverCalendar || selection.naver || selection.allApps

    /** 화면의 체크박스 선택을 저장 문자열로 — 하나도 없으면 null */
    fun watchedAppsToStore(selection: AppSourceFilter.Selection): String? =
        if (canSaveWatchedApps(selection)) AppSourceFilter.encode(selection) else null

    /** 대상 캘린더 저장 가능 여부 — id 가 양수여야 한다 */
    fun canSaveCalendar(calendarId: Long): Boolean = calendarId > 0L

    fun savedText(message: String = SAVED_MESSAGE): String = "✓ $message"
}
