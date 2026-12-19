package com.balni.autoplan.shared.filter

import java.util.Locale

/**
 * 감시할 앱 선택 — 알림 리스너가 어느 앱의 알림을 읽을지 정한다.
 *
 * 체크박스(v1.2): 카카오톡 · 문자(삼성/구글 메시지) · 네이버 캘린더 · 네이버 ·
 *                 **네이버 메일** · **지메일** · 전체 앱.
 * 기본값은 앞의 여섯 소스를 켜고 `전체 앱`은 끈다 (v1.2 에서 메일 두 개를 기본 감시 목록에 추가).
 *  · `전체 앱`이 켜지면 패키지를 가리지 않고 모든 앱 알림을 통과시킨다.
 *  · 아니면 체크한 앱의 패키지에 속한 알림만 통과시킨다.
 */
object AppSourceFilter {

    enum class Source(val key: String, val label: String, val packages: List<String>, val isMail: Boolean = false) {
        KAKAO("kakao", "카카오톡", listOf("com.kakao.talk")),
        SMS(
            "sms", "문자",
            listOf("com.samsung.android.messaging", "com.google.android.apps.messaging", "com.android.mms")
        ),
        NAVER_CALENDAR("naver_calendar", "네이버 캘린더", listOf("com.nhn.android.calendar")),
        NAVER("naver", "네이버", listOf("com.nhn.android.search")),
        NAVER_MAIL("naver_mail", "네이버 메일", listOf(MAIL_NAVER), isMail = true),
        GMAIL("gmail", "지메일", listOf(MAIL_GMAIL), isMail = true);

        companion object {
            fun fromKey(key: String): Source? =
                values().firstOrNull { it.key == key.trim().lowercase(Locale.ROOT) }

            fun byPackage(packageName: String): Source? =
                values().firstOrNull { s -> s.packages.any { it == packageName } }
        }
    }

    /** 네이버 메일 앱 패키지 */
    const val MAIL_NAVER: String = "com.nhn.android.mail"

    /** 지메일 앱 패키지 */
    const val MAIL_GMAIL: String = "com.google.android.gm"

    /** 알림이 메일 앱(네이버 메일 · 지메일)에서 온 것인가 */
    fun isMailPackage(packageName: String): Boolean =
        packageName == MAIL_NAVER || packageName == MAIL_GMAIL

    data class Selection(
        val kakao: Boolean = true,
        val sms: Boolean = true,
        val naverCalendar: Boolean = true,
        val naver: Boolean = true,
        val naverMail: Boolean = true,
        val gmail: Boolean = true,
        val allApps: Boolean = false
    ) {
        fun isOn(source: Source): Boolean = when (source) {
            Source.KAKAO -> kakao
            Source.SMS -> sms
            Source.NAVER_CALENDAR -> naverCalendar
            Source.NAVER -> naver
            Source.NAVER_MAIL -> naverMail
            Source.GMAIL -> gmail
        }

        fun with(source: Source, on: Boolean): Selection = when (source) {
            Source.KAKAO -> copy(kakao = on)
            Source.SMS -> copy(sms = on)
            Source.NAVER_CALENDAR -> copy(naverCalendar = on)
            Source.NAVER -> copy(naver = on)
            Source.NAVER_MAIL -> copy(naverMail = on)
            Source.GMAIL -> copy(gmail = on)
        }

        fun withAllApps(on: Boolean): Selection = copy(allApps = on)

        /** 실제로 켜진 앱들 (`전체 앱`이면 빈 목록) */
        fun enabledSources(): List<Source> =
            if (allApps) emptyList() else Source.values().filter { isOn(it) }

        fun enabledPackages(): Set<String> =
            Source.values().filter { isOn(it) }.flatMap { it.packages }.toSet()

        /** 메일(네이버 메일 · 지메일)을 감시하는가 — `전체 앱`도 메일 알림을 받는다 */
        fun mailWatching(): Boolean = allApps || naverMail || gmail

        /** 이 패키지의 알림을 감시하는가 */
        fun allows(packageName: String): Boolean {
            if (packageName.isBlank()) return false
            if (allApps) return true
            return Source.values().any { isOn(it) && packageName in it.packages }
        }

        /** `카카오톡 · 문자 · 네이버 캘린더 · 네이버 · 네이버 메일 · 지메일` / `전체 앱` / `선택 없음` */
        fun summary(): String = when {
            allApps -> "전체 앱"
            enabledSources().isEmpty() -> "선택 없음"
            else -> enabledSources().joinToString(" · ") { it.label }
        }
    }

    val DEFAULT: Selection = Selection()

    const val KEY_ALL: String = "all"

    /** 기본값을 저장한 문자열 — `kakao,sms,naver_calendar,naver,naver_mail,gmail` */
    val DEFAULT_KEY: String = encode(DEFAULT)

    fun encode(selection: Selection): String {
        val keys = ArrayList<String>()
        if (selection.kakao) keys.add(Source.KAKAO.key)
        if (selection.sms) keys.add(Source.SMS.key)
        if (selection.naverCalendar) keys.add(Source.NAVER_CALENDAR.key)
        if (selection.naver) keys.add(Source.NAVER.key)
        if (selection.naverMail) keys.add(Source.NAVER_MAIL.key)
        if (selection.gmail) keys.add(Source.GMAIL.key)
        if (selection.allApps) keys.add(KEY_ALL)
        return keys.joinToString(",")
    }

    /**
     * 저장 문자열 해석.
     *  · null(한 번도 저장 안 함) → 기본값(여섯 소스 켜짐)
     *  · 빈 문자열(사용자가 모두 해제) → 모두 꺼짐
     *  · v1.1 에서 저장해 둔 문자열(`kakao,sms,naver_calendar,naver`)은 메일이 꺼진 그대로 읽는다.
     */
    fun parse(stored: String?): Selection {
        if (stored == null) return DEFAULT
        val tokens = stored.split(Regex("[,\\s]+"))
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .toSet()
        if (tokens.isEmpty()) return Selection(
            kakao = false, sms = false, naverCalendar = false, naver = false,
            naverMail = false, gmail = false, allApps = false
        )
        return Selection(
            kakao = Source.KAKAO.key in tokens,
            sms = Source.SMS.key in tokens,
            naverCalendar = Source.NAVER_CALENDAR.key in tokens,
            naver = Source.NAVER.key in tokens,
            naverMail = Source.NAVER_MAIL.key in tokens,
            gmail = Source.GMAIL.key in tokens,
            allApps = KEY_ALL in tokens
        )
    }

    /** 패키지 → 사람이 읽는 감시 앱 이름 (모르면 null) */
    fun sourceLabelOf(packageName: String): String? = Source.byPackage(packageName)?.label

    /** v1.1 기본 감시 목록 (`kakao,sms,naver_calendar,naver`) — v1.2 에서 메일 두 개를 기본으로 추가했다 */
    const val LEGACY_V11_KEY: String = "kakao,sms,naver_calendar,naver"

    /**
     * v1.3 — 기존에 저장해 둔 감시 목록은 **그대로 보존**하고, 빠져 있는 새 메일 소스(네이버 메일·지메일)만
     * 뒤에 **추가**한다. (v1.1·v1.2 에서 저장한 목록에는 메일 키 자체가 없을 수 있다.)
     *
     *  · null(한 번도 저장 안 함) → 기본값(여섯 소스 켜짐)
     *  · 기존 토큰(카카오톡·문자·네이버 캘린더·네이버·사용자 커스텀 조합)은 순서까지 그대로 두고 삭제하지 않는다.
     *  · `전체 앱`(all)만 켜 둔 목록과 빈 목록(사용자가 모두 해제)은 건드리지 않는다.
     *  · 이미 메일 키가 하나라도 있는 목록은 사용자가 v1.2/v1.3 설정에서 직접 고른 것이므로 손대지 않는다.
     */
    fun mergeMailSources(stored: String?): String {
        if (stored == null) return DEFAULT_KEY
        val tokens = stored.split(Regex("[,\\s]+"))
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .distinct()
        if (tokens.isEmpty()) return stored
        if (KEY_ALL in tokens) return stored
        if (Source.NAVER_MAIL.key in tokens || Source.GMAIL.key in tokens) return stored
        val out = ArrayList<String>(tokens)
        out.add(Source.NAVER_MAIL.key)
        out.add(Source.GMAIL.key)
        return out.joinToString(",")
    }

    /**
     * v1.1 에서 저장해 둔 기본 감시 목록을 최신 기본값(메일 포함)으로 올린다 — [mergeMailSources] 와 같다.
     * (예전 이름을 쓰는 곳이 있어 남겨 둔다.)
     */
    fun migrateLegacyKey(stored: String?): String? = if (stored == null) null else mergeMailSources(stored)
}
