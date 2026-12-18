package com.balni.autoplan.shared

import com.balni.autoplan.shared.calendar.CalendarMapping
import com.balni.autoplan.shared.model.CalendarSelection
import com.balni.autoplan.shared.model.DeviceCalendar
import com.balni.autoplan.shared.model.ParseSource
import com.balni.autoplan.shared.model.ParsedSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class CalendarMappingTest {

    private val zone = ZoneId.of("Asia/Seoul")

    @Test
    fun `추출 일정을 CalendarContract event 값으로 옮긴다`() {
        val start = LocalDateTime.of(2026, 12, 19, 15, 0)
        val parsed = ParsedSchedule(
            title = "치과 예약",
            start = start,
            end = start.plusHours(1),
            location = "강남역",
            confidence = 90,
            source = ParseSource.ON_DEVICE
        )
        val draft = CalendarMapping.toDraft(
            calendarId = 7,
            parsed = parsed,
            matchedKeyword = "예약",
            sourceLabel = "카카오톡",
            rawText = "내일 오후 3시 강남역에서 치과 예약 있어요",
            rawHash = "abc123"
        )
        assertEquals(7L, draft.calendarId)
        assertEquals("치과 예약", draft.title)
        assertEquals(start.atZone(zone).toInstant().toEpochMilli(), draft.beginMillis)
        assertEquals(start.plusHours(1).atZone(zone).toInstant().toEpochMilli(), draft.endMillis)
        assertEquals("강남역", draft.location)
        assertEquals("Asia/Seoul", draft.timeZone)
        assertFalse(draft.allDay)
        assertTrue(draft.description.contains("[Balni 오토플랜 자동 등록]"))
        assertTrue(draft.description.contains("매칭 키워드: 예약"))
        assertTrue(draft.description.contains("출처: 카카오톡"))
        assertTrue(draft.description.contains("autoplan:abc123"))
        assertTrue(draft.description.contains("내일 오후 3시"))
    }

    @Test
    fun `키워드가 비어 있으면 전체 규칙 표기`() {
        val start = LocalDateTime.of(2026, 12, 19, 15, 0)
        val parsed = ParsedSchedule("치과", start, start.plusHours(1))
        val draft = CalendarMapping.toDraft(1, parsed, "", "직접 입력", "내일 오후 3시 치과", "h")
        assertTrue(draft.description.contains("(전체 · 날짜+시간 메시지)"))
    }

    @Test
    fun `쓰기 가능한 캘린더만 고른다 - ACCESS_LEVEL 500 이상`() {
        val calendars = listOf(
            DeviceCalendar(1, "내 캘린더", "ssil247@gmail.com", "com.google", accessLevel = 700),
            DeviceCalendar(2, "생일", "ssil247@gmail.com", "com.google", accessLevel = 500),
            DeviceCalendar(3, "읽기 전용 공휴일", "ssil247@gmail.com", "com.google", accessLevel = 200),
            DeviceCalendar(4, "삼성 캘린더", "local", "com.samsung.android.calendar", accessLevel = 600),
            DeviceCalendar(5, "구독", "x@y.com", "com.google", accessLevel = 400)
        )
        val writable = CalendarSelection.writable(calendars)
        assertEquals(listOf(1L, 2L, 4L), writable.map { it.id })
        assertTrue(CalendarSelection.isWritable(calendars[0]))
        assertFalse(CalendarSelection.isWritable(calendars[2]))
    }

    @Test
    fun `기본 캘린더는 ssil247 지메일을 먼저 고르고 저장된 선택을 존중한다`() {
        val calendars = listOf(
            DeviceCalendar(4, "삼성 캘린더", "local", "com.samsung.android.calendar", accessLevel = 600),
            DeviceCalendar(2, "생일", "ssil247@gmail.com", "com.google", accessLevel = 500),
            DeviceCalendar(1, "내 캘린더", "ssil247@gmail.com", "com.google", accessLevel = 700)
        )
        assertEquals(1L, CalendarSelection.pickDefault(calendars)?.id)
        assertEquals(2L, CalendarSelection.pickDefault(calendars, savedId = 2)?.id)
        assertEquals(1L, CalendarSelection.pickDefault(calendars, savedId = 999)?.id)

        val localOnly = listOf(DeviceCalendar(4, "삼성 캘린더", "local", accessLevel = 600))
        assertEquals(4L, CalendarSelection.pickDefault(localOnly)?.id)

        val readOnly = listOf(DeviceCalendar(3, "읽기 전용", "ssil247@gmail.com", accessLevel = 200))
        assertNull(CalendarSelection.pickDefault(readOnly))
    }

    @Test
    fun `캘린더 라벨`() {
        val c = DeviceCalendar(1, "내 캘린더", "ssil247@gmail.com", accessLevel = 700)
        assertEquals("ssil247@gmail.com · 내 캘린더", c.label())
        assertNotNull(CalendarSelection.pickDefault(listOf(c)))
    }
}
