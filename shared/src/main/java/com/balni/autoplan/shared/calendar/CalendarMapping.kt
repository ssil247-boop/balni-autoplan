package com.balni.autoplan.shared.calendar

import com.balni.autoplan.shared.model.AutoPlanTime
import com.balni.autoplan.shared.model.ParsedSchedule

/** `CalendarContract.Events` 에 넣을 값 — 안드로이드 코드가 그대로 ContentValues 로 옮긴다. */
data class CalendarEventDraft(
    val calendarId: Long,
    val title: String,
    val beginMillis: Long,
    val endMillis: Long,
    val location: String = "",
    val description: String = "",
    val allDay: Boolean = false,
    val timeZone: String = AutoPlanTime.ZONE_ID
)

/** 추출된 일정 → 캘린더 일정 값. 원문 해시를 설명에 넣어 기기 캘린더 쪽 중복 검사에도 쓴다. */
object CalendarMapping {

    const val DESCRIPTION_TAG_PREFIX: String = "autoplan:"

    fun toDraft(
        calendarId: Long,
        parsed: ParsedSchedule,
        matchedKeyword: String,
        sourceLabel: String,
        rawText: String,
        rawHash: String
    ): CalendarEventDraft {
        val keyword = if (matchedKeyword.isBlank()) "(전체 · 날짜+시간 메시지)" else matchedKeyword
        val description = buildString {
            append("[Balni 오토플랜 자동 등록]\n")
            append("매칭 키워드: ").append(keyword).append('\n')
            append("출처: ").append(sourceLabel.ifBlank { "알림" }).append('\n')
            append("원문 해시: ").append(DESCRIPTION_TAG_PREFIX).append(rawHash).append('\n')
            append("원문: ").append(rawText.trim().replace('\n', ' ').take(300))
        }
        return CalendarEventDraft(
            calendarId = calendarId,
            title = parsed.title,
            beginMillis = parsed.startMillis(),
            endMillis = parsed.endMillis(),
            location = parsed.location,
            description = description,
            allDay = false,
            timeZone = AutoPlanTime.ZONE_ID
        )
    }
}
