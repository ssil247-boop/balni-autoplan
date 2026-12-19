package com.balni.autoplan.shared.model

import java.time.ZoneId

/** 앱 전체가 쓰는 시간대 — 성실님 휴대폰·구글 캘린더가 모두 한국 시간이다. */
object AutoPlanTime {
    const val ZONE_ID: String = "Asia/Seoul"
    val ZONE: ZoneId = ZoneId.of(ZONE_ID)
}

/** 메시지 출처 — 알림 패키지 이름과 사람이 읽는 이름. */
object MessageSources {
    const val KAKAO = "com.kakao.talk"
    const val SAMSUNG_MSG = "com.samsung.android.messaging"
    const val GOOGLE_MSG = "com.google.android.apps.messaging"
    const val LEGACY_SMS = "com.android.mms"
    const val NAVER_CALENDAR = "com.nhn.android.calendar"
    const val NAVER = "com.nhn.android.search"
    /** v1.2 메일 감시 — 네이버 메일 앱 */
    const val NAVER_MAIL = "com.nhn.android.mail"
    /** v1.2 메일 감시 — 지메일 앱 */
    const val GMAIL = "com.google.android.gm"
    const val SHARE = "share-sheet"
    const val MANUAL = "manual"

    private val labels: Map<String, String> = mapOf(
        KAKAO to "카카오톡",
        SAMSUNG_MSG to "삼성 메시지",
        GOOGLE_MSG to "구글 메시지",
        LEGACY_SMS to "문자",
        NAVER_CALENDAR to "네이버 캘린더",
        NAVER to "네이버",
        NAVER_MAIL to "네이버 메일",
        GMAIL to "지메일",
        SHARE to "공유 시트",
        MANUAL to "직접 입력"
    )

    fun labelFor(packageName: String): String =
        labels[packageName] ?: packageName.substringAfterLast('.').ifBlank { "알림" }

    /**
     * 알림 수집 대상인가.
     *  · 카카오톡(`com.kakao.talk`), 삼성 메시지(`com.samsung.android.messaging`),
     *    구글 메시지(`com.google.android.apps.messaging`), 구 문자(`com.android.mms`)
     *  · 그 밖에 이름에 messaging / mms / sms 가 들어간 메신저·문자 앱도 포함한다.
     *  · 공유 시트·직접 입력은 알림이 아니므로 false.
     */
    fun isSupportedNotification(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        if (packageName == SHARE || packageName == MANUAL) return false
        if (packageName in labels) return true
        val p = packageName.lowercase()
        return p.contains("messaging") || p.contains("mms") || p.endsWith(".sms") || p.contains("sms")
    }

    /** 알림 제목(방 이름·보낸 사람)과 본문을 함께 쓸 때 구분선 없이 합친다. */
    fun joinTitleAndText(title: String, text: String): String =
        listOf(title.trim(), text.trim()).filter { it.isNotEmpty() }.joinToString("\n")
}

/** 알림·공유 시트·직접 입력 어디서 오든 파이프라인에 넣는 한 건의 메시지. */
data class MessageEnvelope(
    val packageName: String,
    val title: String = "",
    val text: String,
    val postedAtMillis: Long = 0L
) {
    val appLabel: String get() = MessageSources.labelFor(packageName)
    val fullText: String get() = MessageSources.joinTitleAndText(title, text)
}

enum class ParseSource { ON_DEVICE, GEMINI }

/** 온디바이스 파서(또는 선택형 Gemini 보강)가 뽑아낸 일정. */
data class ParsedSchedule(
    val title: String,
    val start: java.time.LocalDateTime,
    val end: java.time.LocalDateTime,
    val location: String = "",
    val dateText: String = "",
    val timeText: String = "",
    val durationMinutes: Int = 60,
    /** 날짜 토큰이 없어 오늘/내일로 추정했을 때 true */
    val dateInferred: Boolean = false,
    /** 0~100 — 낮을수록 모호한 문장이라 Gemini 보강 대상이 된다. */
    val confidence: Int = 85,
    val source: ParseSource = ParseSource.ON_DEVICE
) {
    fun startMillis(): Long = start.atZone(AutoPlanTime.ZONE).toInstant().toEpochMilli()
    fun endMillis(): Long = end.atZone(AutoPlanTime.ZONE).toInstant().toEpochMilli()

    /** Gemini 로 보강할 만큼 모호한가 (날짜 추정·낮은 신뢰도·제목 없음). */
    val isAmbiguous: Boolean get() = dateInferred || confidence < 70 || title.isBlank()
}

/** 「확인 후 등록」 모드에서 사용자의 [등록] 확인을 기다리는 후보. */
data class PendingCandidate(
    val id: String,
    val parsed: ParsedSchedule,
    val matchedKeyword: String,
    val sourcePackage: String,
    val sourceLabel: String,
    val rawText: String,
    val rawHash: String,
    val receivedAtMillis: Long
)

/** 캘린더에 실제로 등록된 일정 한 건(등록 내역·HUD·BT 프로토콜 공용). */
data class RegisteredSchedule(
    val id: String,
    val eventId: Long,
    val calendarId: Long,
    val calendarName: String,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val location: String = "",
    val matchedKeyword: String = "",
    val sourcePackage: String = "",
    val sourceLabel: String = "",
    val rawHash: String = "",
    val rawPreview: String = "",
    val registeredAtMillis: Long = 0L,
    val parseSource: ParseSource = ParseSource.ON_DEVICE,
    val undone: Boolean = false
)

/** 기기에 이미 들어 있는 캘린더 일정 — 중복 검사용. */
data class ExistingCalendarEvent(
    val eventId: Long,
    val calendarId: Long = 0L,
    val title: String,
    val beginMillis: Long,
    val endMillis: Long = 0L,
    val description: String = "",
    val location: String = ""
)

/** 기기에 동기화된 쓰기 가능 캘린더 하나. */
data class DeviceCalendar(
    val id: Long,
    val displayName: String,
    val accountName: String = "",
    val accountType: String = "",
    val ownerAccount: String = "",
    val accessLevel: Int = 0,
    val color: Int = 0
) {
    /** 예: `ssil247@gmail.com · 내 캘린더` */
    fun label(): String = buildString {
        if (accountName.isNotBlank()) append(accountName).append(" · ")
        append(displayName.ifBlank { "캘린더 #$id" })
    }
}

/**
 * 대상 캘린더 선택 규칙 — `CalendarContract.Calendars` 의 ACCESS_LEVEL 이
 * `CAL_ACCESS_CONTRIBUTOR(500)` 이상인 것만 고를 수 있다.
 * 선호 계정(`ssil247@gmail.com`)을 첫 후보로 두되, 사용자가 고른 캘린더가 있으면 그것을 따른다.
 */
object CalendarSelection {
    const val CAL_ACCESS_CONTRIBUTOR: Int = 500
    const val CAL_ACCESS_OWNER: Int = 700
    const val PREFERRED_ACCOUNT: String = "ssil247@gmail.com"

    fun isWritable(calendar: DeviceCalendar): Boolean =
        calendar.accessLevel >= CAL_ACCESS_CONTRIBUTOR

    /** 쓰기 가능한 캘린더만 — 선호 계정 → 계정 이름 → 표시 이름 순. */
    fun writable(calendars: List<DeviceCalendar>): List<DeviceCalendar> =
        calendars.filter { isWritable(it) }.sortedWith(
            compareBy(
                { if (it.accountName.equals(PREFERRED_ACCOUNT, ignoreCase = true)) 0 else 1 },
                { it.accountName.lowercase() },
                { it.displayName.lowercase() },
                { it.id }
            )
        )

    /** 저장된 id 가 아직 있으면 유지, 없으면 선호 계정, 그래도 없으면 첫 쓰기 가능 캘린더. */
    fun pickDefault(calendars: List<DeviceCalendar>, savedId: Long? = null): DeviceCalendar? {
        val list = writable(calendars)
        if (list.isEmpty()) return null
        if (savedId != null) {
            list.firstOrNull { it.id == savedId }?.let { return it }
        }
        list.firstOrNull { it.accountName.equals(PREFERRED_ACCOUNT, ignoreCase = true) }?.let { return it }
        return list.first()
    }
}
