package com.balni.autoplan.shared.text

import com.balni.autoplan.shared.model.AutoPlanTime
import com.balni.autoplan.shared.model.RegisteredSchedule
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 날짜·시간 문구를 폰 카드와 안경 HUD 가 같은 모양으로 쓰게 모은 것. */
object ScheduleTexts {

    private val DATE_FMT = DateTimeFormatter.ofPattern("yyyy.MM.dd (E)", Locale.KOREAN)
    private val SHORT_DATE_FMT = DateTimeFormatter.ofPattern("MM.dd (E)", Locale.KOREAN)
    private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm", Locale.KOREAN)

    private fun at(millis: Long): LocalDateTime =
        Instant.ofEpochMilli(millis).atZone(AutoPlanTime.ZONE).toLocalDateTime()

    fun formatDate(millis: Long): String = at(millis).format(DATE_FMT)

    fun formatShortDate(millis: Long): String = at(millis).format(SHORT_DATE_FMT)

    fun formatTime(millis: Long): String = at(millis).format(TIME_FMT)

    /** `15:00~16:00` — 날짜가 넘어가면 `23:00~다음날 01:00` */
    fun formatTimeRange(startMillis: Long, endMillis: Long): String {
        if (endMillis <= startMillis) return formatTime(startMillis)
        val s = at(startMillis)
        val e = at(endMillis)
        return if (s.toLocalDate() == e.toLocalDate()) {
            "${s.format(TIME_FMT)}~${e.format(TIME_FMT)}"
        } else {
            "${s.format(TIME_FMT)}~다음날 ${e.format(TIME_FMT)}"
        }
    }

    /** `2026.12.18 (금) 15:00~16:00` */
    fun formatDateTimeRange(startMillis: Long, endMillis: Long): String =
        "${formatDate(startMillis)} ${formatTimeRange(startMillis, endMillis)}"

    /** `2026.12.18 (금) 15:00` */
    fun formatDateTime(startMillis: Long): String = "${formatDate(startMillis)} ${formatTime(startMillis)}"

    fun weekdayKorean(millis: Long): String =
        when (at(millis).dayOfWeek.value) {
            1 -> "월요일"
            2 -> "화요일"
            3 -> "수요일"
            4 -> "목요일"
            5 -> "금요일"
            6 -> "토요일"
            else -> "일요일"
        }

    /** `12월 18일 금요일` */
    fun formatKoreanDate(millis: Long): String {
        val d = at(millis)
        return "${d.monthValue}월 ${d.dayOfMonth}일 ${weekdayKorean(millis)}"
    }

    /** `오후 3시 30분` / `오전 9시` */
    fun formatKoreanTime(millis: Long): String {
        val t = at(millis)
        val am = t.hour < 12
        val h12 = when (val h = t.hour % 12) { 0 -> 12; else -> h }
        val prefix = if (am) "오전" else "오후"
        val minute = if (t.minute == 0) "" else " ${t.minute}분"
        return "$prefix ${h12}시$minute"
    }

    /** 오늘·내일·모레면 그 낱말, 아니면 `12.18 (금)` */
    fun relativeDayLabel(millis: Long, nowMillis: Long): String {
        val target = at(millis).toLocalDate()
        val today = at(nowMillis).toLocalDate()
        return when {
            target == today -> "오늘"
            target == today.plusDays(1) -> "내일"
            target == today.plusDays(2) -> "모레"
            else -> formatShortDate(millis)
        }
    }

    fun isSameDay(aMillis: Long, bMillis: Long): Boolean {
        val a: LocalDate = at(aMillis).toLocalDate()
        val b: LocalDate = at(bMillis).toLocalDate()
        return a == b
    }

    /** HUD·폰 카드의 키워드 문구 — 키워드가 없으면 전체 규칙으로 걸린 메시지 */
    fun keywordLine(matchedKeyword: String): String =
        if (matchedKeyword.isBlank()) "매칭 키워드: (전체 · 날짜+시간 메시지)" else "매칭 키워드: $matchedKeyword"

    fun locationLine(location: String): String =
        if (location.isBlank()) "장소: —" else "장소: $location"

    /** 안경 TTS 가 새 일정을 한 번 읽는 문장 */
    fun speakNewSchedule(schedule: RegisteredSchedule): String = buildString {
        append("새 일정이 등록되었습니다. ")
        append(formatKoreanDate(schedule.startMillis)).append(' ')
        append(formatKoreanTime(schedule.startMillis)).append(". ")
        append(schedule.title.ifBlank { "일정" }).append(". ")
        if (schedule.location.isNotBlank()) append("장소 ${schedule.location}. ")
        if (schedule.matchedKeyword.isNotBlank()) append("키워드 ${schedule.matchedKeyword}.")
    }.trim()

    /** 폰 등록 내역 카드의 한 줄 요약 — `2026.12.18 (금) 15:00~16:00 · 치과 예약` */
    fun historyTitleLine(schedule: RegisteredSchedule): String =
        "${formatDateTimeRange(schedule.startMillis, schedule.endMillis)} · ${schedule.title}"
}
