package com.balni.autoplan.phone

import android.content.Context
import android.content.SharedPreferences
import com.balni.autoplan.shared.filter.AppSourceFilter
import com.balni.autoplan.shared.update.UpdatePolicy

/** 이 휴대폰의 `SharedPreferences` 에만 저장하는 설정·상태. API 키는 여기 밖으로 나가지 않는다. */
class Prefs(context: Context) {

    companion object {
        /** 기본 포함 키워드 — 사용자가 쉼표·하이픈·줄바꿈으로 자유롭게 고친다 */
        const val DEFAULT_INCLUDE_KEYWORDS = "생일, 약속, 모임, 예약"

        /** 자동 감시(알림 수집) 기본값 — 켜짐 */
        const val DEFAULT_AUTO_MONITOR_ENABLED: Boolean = MonitorPolicy.DEFAULT_ENABLED

        /** 연결 시 안경 자동 펌업 기본값 — v1.3 부터 항상 켜짐 (모든 Balni 앱 공통) */
        const val DEFAULT_AUTO_PUSH_GLASSES: Boolean = UpdatePolicy.AUTO_PUSH_ALWAYS_ON

        /** 후원 링크 기본값 — 카카오페이 송금 링크 */
        const val DEFAULT_DONATE_LINK: String = DonationPolicy.DEFAULT_LINK

        /** 감시 목록 저장 키 — `kakao,sms,naver_calendar,naver,naver_mail,gmail` 형식 */
        const val KEY_WATCHED_APPS = "watched_apps"

        /**
         * v1.3 — 감시 목록에 메일 소스(네이버 메일 · 지메일)를 "추가"한 뒤 한 번만 표시하는 깃발.
         * 이 깃발이 켜진 뒤에는 사용자가 v1.3 설정에서 메일을 꺼도 다시 켜지 않는다.
         */
        const val KEY_WATCH_MAIL_MERGED = "watched_apps_mail_merged"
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
            val stored = sp.getString(KEY_WATCHED_APPS, null) ?: return AppSourceFilter.DEFAULT_KEY
            // v1.3 — 기존에 저장해 둔 항목은 그대로 보존하고, 빠져 있는 메일 두 개만 뒤에 추가한다(1회만).
            if (sp.getBoolean(KEY_WATCH_MAIL_MERGED, false)) return stored
            val merged = AppSourceFilter.mergeMailSources(stored)
            sp.edit()
                .putString(KEY_WATCHED_APPS, merged)
                .putBoolean(KEY_WATCH_MAIL_MERGED, true)
                .apply()
            return merged
        }
        set(value) {
            // 사용자가 설정 화면에서 직접 저장한 목록은 다시 합치지 않는다
            sp.edit()
                .putString(KEY_WATCHED_APPS, value)
                .putBoolean(KEY_WATCH_MAIL_MERGED, true)
                .apply()
        }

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

    /**
     * 연결 시 안경 자동 펌업 — v1.3 부터 **항상 켜짐**(사용자 지시: "자동펌업은 모든앱에 항상설정").
     * 예전에 저장해 둔 OFF 값이 있어도 동작은 항상 켜진 상태로 본다.
     */
    var autoPushGlasses: Boolean
        get() = UpdatePolicy.glassesAutoPushEnabled()
        set(value) { sp.edit().putBoolean("auto_push_glasses", UpdatePolicy.AUTO_PUSH_ALWAYS_ON).apply() }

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
