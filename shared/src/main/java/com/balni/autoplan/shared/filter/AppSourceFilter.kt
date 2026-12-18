package com.balni.autoplan.shared.filter

import java.util.Locale

/**
 * 감시할 앱 선택 — 알림 리스너가 어느 앱의 알림을 읽을지 정한다.
 *
 * 체크박스: 카카오톡 · 문자(삼성/구글 메시지) · 네이버 캘린더 · 네이버 · 전체 앱.
 * 기본값은 앞의 네 앱을 켜고 `전체 앱`은 끈다.
 *  · `전체 앱`이 켜지면 패키지를 가리지 않고 모든 앱 알림을 통과시킨다.
 *  · 아니면 체크한 앱의 패키지에 속한 알림만 통과시킨다.
 */
object AppSourceFilter {

    enum class Source(val key: String, val label: String, val packages: List<String>) {
        KAKAO("kakao", "카카오톡", listOf("com.kakao.talk")),
        SMS(
            "sms", "문자",
            listOf("com.samsung.android.messaging", "com.google.android.apps.messaging", "com.android.mms")
        ),
        NAVER_CALENDAR("naver_calendar", "네이버 캘린더", listOf("com.nhn.android.calendar")),
        NAVER("naver", "네이버", listOf("com.nhn.android.search"));

        companion object {
            fun fromKey(key: String): Source? =
                values().firstOrNull { it.key == key.trim().lowercase(Locale.ROOT) }

            fun byPackage(packageName: String): Source? =
                values().firstOrNull { s -> s.packages.any { it == packageName } }
        }
    }

    data class Selection(
        val kakao: Boolean = true,
        val sms: Boolean = true,
        val naverCalendar: Boolean = true,
        val naver: Boolean = true,
        val allApps: Boolean = false
    ) {
        fun isOn(source: Source): Boolean = when (source) {
            Source.KAKAO -> kakao
            Source.SMS -> sms
            Source.NAVER_CALENDAR -> naverCalendar
            Source.NAVER -> naver
        }

        fun with(source: Source, on: Boolean): Selection = when (source) {
            Source.KAKAO -> copy(kakao = on)
            Source.SMS -> copy(sms = on)
            Source.NAVER_CALENDAR -> copy(naverCalendar = on)
            Source.NAVER -> copy(naver = on)
        }

        fun withAllApps(on: Boolean): Selection = copy(allApps = on)

        /** 실제로 켜진 앱들 (`전체 앱`이면 빈 목록) */
        fun enabledSources(): List<Source> =
            if (allApps) emptyList() else Source.values().filter { isOn(it) }

        fun enabledPackages(): Set<String> =
            Source.values().filter { isOn(it) }.flatMap { it.packages }.toSet()

        /** 이 패키지의 알림을 감시하는가 */
        fun allows(packageName: String): Boolean {
            if (packageName.isBlank()) return false
            if (allApps) return true
            return Source.values().any { isOn(it) && packageName in it.packages }
        }

        /** `카카오톡 · 문자 · 네이버 캘린더 · 네이버` / `전체 앱` / `선택 없음` */
        fun summary(): String = when {
            allApps -> "전체 앱"
            enabledSources().isEmpty() -> "선택 없음"
            else -> enabledSources().joinToString(" · ") { it.label }
        }
    }

    val DEFAULT: Selection = Selection()

    const val KEY_ALL: String = "all"

    /** 기본값을 저장한 문자열 — `kakao,sms,naver_calendar,naver` */
    val DEFAULT_KEY: String = encode(DEFAULT)

    fun encode(selection: Selection): String {
        val keys = ArrayList<String>()
        if (selection.kakao) keys.add(Source.KAKAO.key)
        if (selection.sms) keys.add(Source.SMS.key)
        if (selection.naverCalendar) keys.add(Source.NAVER_CALENDAR.key)
        if (selection.naver) keys.add(Source.NAVER.key)
        if (selection.allApps) keys.add(KEY_ALL)
        return keys.joinToString(",")
    }

    /**
     * 저장 문자열 해석.
     *  · null(한 번도 저장 안 함) → 기본값(네 앱 켜짐)
     *  · 빈 문자열(사용자가 모두 해제) → 모두 꺼짐
     */
    fun parse(stored: String?): Selection {
        if (stored == null) return DEFAULT
        val tokens = stored.split(Regex("[,\\s]+"))
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .toSet()
        if (tokens.isEmpty()) return Selection(kakao = false, sms = false, naverCalendar = false, naver = false, allApps = false)
        return Selection(
            kakao = Source.KAKAO.key in tokens,
            sms = Source.SMS.key in tokens,
            naverCalendar = Source.NAVER_CALENDAR.key in tokens,
            naver = Source.NAVER.key in tokens,
            allApps = KEY_ALL in tokens
        )
    }

    /** 패키지 → 사람이 읽는 감시 앱 이름 (모르면 null) */
    fun sourceLabelOf(packageName: String): String? = Source.byPackage(packageName)?.label
}
