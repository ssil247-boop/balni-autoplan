package com.balni.autoplan.phone

import android.content.Context
import android.content.SharedPreferences
import com.balni.autoplan.shared.filter.AppSourceFilter

/** 이 휴대폰의 `SharedPreferences` 에만 저장하는 설정·상태. API 키는 여기 밖으로 나가지 않는다. */
class Prefs(context: Context) {

    companion object {
        /** 기본 포함 키워드 — 사용자가 쉼표·하이픈·줄바꿈으로 자유롭게 고친다 */
        const val DEFAULT_INCLUDE_KEYWORDS = "생일, 약속, 모임, 예약"

        /** 자동 감시(알림 수집) 기본값 — 켜짐 */
        const val DEFAULT_AUTO_MONITOR_ENABLED: Boolean = MonitorPolicy.DEFAULT_ENABLED

        /** 연결 시 안경 자동 펌업 기본값 — 켜짐 */
        const val DEFAULT_AUTO_PUSH_GLASSES: Boolean = true

        /** 후원 링크 기본값 — 카카오페이 송금 링크 */
        const val DEFAULT_DONATE_LINK: String = DonationPolicy.DEFAULT_LINK
    }

    private val sp: SharedPreferences =
        context.getSharedPreferences("balni_autoplan_prefs", Context.MODE_PRIVATE)

    /** 자동 감시(알림 수집) ON/OFF — 상단 `[자동 감시 시작/중지]` 버튼, 기본 켜짐 */
    var autoMonitorEnabled: Boolean
        get() = sp.getBoolean("auto_monitor_enabled", DEFAULT_AUTO_MONITOR_ENABLED)
        set(value) { sp.edit().putBoolean("auto_monitor_enabled", value).apply() }

    /** 키워드 알림 ON/OFF */
    var keywordAlertOn: Boolean
        get() = sp.getBoolean("keyword_alert_on", true)
        set(value) { sp.edit().putBoolean("keyword_alert_on", value).apply() }

    /** 감시할 앱 선택 — `kakao,sms,naver_calendar,naver,naver_mail,gmail` (기본: 여섯 소스 · 메일 포함) */
    var watchedApps: String
        get() {
            val stored = sp.getString("watched_apps", null) ?: return AppSourceFilter.DEFAULT_KEY
            // v1.1 기본 목록을 저장해 둔 경우 v1.2 기본값(메일 추가)으로 올린다
            val migrated = AppSourceFilter.migrateLegacyKey(stored) ?: stored
            if (migrated != stored) sp.edit().putString("watched_apps", migrated).apply()
            return migrated
        }
        set(value) { sp.edit().putString("watched_apps", value).apply() }

    /** 포함 키워드 입력란 원문 — 비어 있으면 날짜+시간이 있는 모든 메시지가 대상 */
    var includeKeywords: String
        get() = sp.getString("include_keywords", DEFAULT_INCLUDE_KEYWORDS) ?: DEFAULT_INCLUDE_KEYWORDS
        set(value) { sp.edit().putString("include_keywords", value).apply() }

    /** 제외 키워드 입력란 원문 */
    var excludeKeywords: String
        get() = sp.getString("exclude_keywords", "") ?: ""
        set(value) { sp.edit().putString("exclude_keywords", value).apply() }

    /** 대상 캘린더 id — 0 이하면 미선택 */
    var calendarId: Long
        get() = sp.getLong("calendar_id", -1L)
        set(value) { sp.edit().putLong("calendar_id", value).apply() }

    var calendarName: String
        get() = sp.getString("calendar_name", "") ?: ""
        set(value) { sp.edit().putString("calendar_name", value).apply() }

    /** true = 자동 등록, false = 확인 후 등록 */
    var autoRegister: Boolean
        get() = sp.getBoolean("auto_register", true)
        set(value) { sp.edit().putBoolean("auto_register", value).apply() }

    /** 선택형 Gemini 무료 API 키 — 빈 값이면 온디바이스 파서만 사용 */
    var geminiApiKey: String
        get() = sp.getString("gemini_api_key", "") ?: ""
        set(value) { sp.edit().putString("gemini_api_key", value).apply() }

    var autoPushGlasses: Boolean
        get() = sp.getBoolean("auto_push_glasses", DEFAULT_AUTO_PUSH_GLASSES)
        set(value) { sp.edit().putBoolean("auto_push_glasses", value).apply() }

    /** 후원 링크 — 저장된 값이 없거나 잘못되면 기본 카카오페이 송금 링크 */
    var donateLink: String
        get() = DonationPolicy.resolveLink(sp.getString("donate_link", null))
        set(value) { sp.edit().putString("donate_link", DonationPolicy.normalizeLink(value) ?: "").apply() }

    /** 마지막으로 고른 후원 금액 (기본 1,000원) */
    var lastDonateAmount: Int
        get() = sp.getInt("last_donate_amount", DonationPolicy.AMOUNT_1000)
        set(value) { sp.edit().putInt("last_donate_amount", value).apply() }

    var glassesLinkOn: Boolean
        get() = sp.getBoolean("glasses_link_on", false)
        set(value) { sp.edit().putBoolean("glasses_link_on", value).apply() }

    var glassesVersionCode: Int
        get() = sp.getInt("glasses_version_code", -1)
        set(value) { sp.edit().putInt("glasses_version_code", value).apply() }

    var glassesVersionName: String
        get() = sp.getString("glasses_version_name", "") ?: ""
        set(value) { sp.edit().putString("glasses_version_name", value).apply() }

    var lastPushedGlassesVersionCode: Int
        get() = sp.getInt("last_pushed_glasses_version_code", 0)
        set(value) { sp.edit().putInt("last_pushed_glasses_version_code", value).apply() }

    var lastUpdateCheckAt: Long
        get() = sp.getLong("last_update_check_at", 0L)
        set(value) { sp.edit().putLong("last_update_check_at", value).apply() }

    var historyJson: String
        get() = sp.getString("history_json", "[]") ?: "[]"
        set(value) { sp.edit().putString("history_json", value).apply() }

    var pendingJson: String
        get() = sp.getString("pending_json", "[]") ?: "[]"
        set(value) { sp.edit().putString("pending_json", value).apply() }

    var lastStatus: String
        get() = sp.getString("last_status", "") ?: ""
        set(value) { sp.edit().putString("last_status", value).apply() }
}
