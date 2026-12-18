package com.balni.autoplan.shared

import com.balni.autoplan.shared.dedup.DuplicateGuard
import com.balni.autoplan.shared.model.ExistingCalendarEvent
import com.balni.autoplan.shared.model.ParseSource
import com.balni.autoplan.shared.model.ParsedSchedule
import com.balni.autoplan.shared.model.RegisteredSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class DuplicateGuardTest {

    private fun parsed(title: String, start: LocalDateTime) = ParsedSchedule(
        title = title,
        start = start,
        end = start.plusHours(1),
        source = ParseSource.ON_DEVICE
    )

    private fun registered(title: String, start: LocalDateTime, rawHash: String = "", undone: Boolean = false) =
        RegisteredSchedule(
            id = "r-$title",
            eventId = 10,
            calendarId = 1,
            calendarName = "내 캘린더",
            title = title,
            startMillis = start.atZone(java.time.ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli(),
            endMillis = start.plusHours(1).atZone(java.time.ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli(),
            rawHash = rawHash,
            undone = undone
        )

    @Test
    fun `원문 해시는 공백과 대소문자만 다른 글을 같게 본다`() {
        assertEquals(
            DuplicateGuard.rawHash("내일 3시 치과!!"),
            DuplicateGuard.rawHash("내일   3시  치과!!")
        )
        assertTrue(DuplicateGuard.rawHash("내일 3시 치과!!") != DuplicateGuard.rawHash("내일 3시 회의!!"))
        assertEquals(32, DuplicateGuard.rawHash("abc").length)
    }

    @Test
    fun `제목 유사도`() {
        assertEquals(1.0, DuplicateGuard.titleSimilarity("치과 예약", "치과예약"), 0.0001)
        assertTrue(DuplicateGuard.titleSimilarity("치과 예약", "치과") >= 0.6)
        assertTrue(DuplicateGuard.titleSimilarity("치과 예약", "치과 정기검진") < 0.6)
        assertTrue(DuplicateGuard.titleSimilarity("팀 회의", "팀 미팅") < 0.6)
        assertFalse(DuplicateGuard.isSimilarTitle("치과 예약", "팀 회의"))
        assertTrue(DuplicateGuard.isSimilarTitle("팀 회의", "팀회의"))
    }

    @Test
    fun `같은 원문 해시면 시간이 달라 보여도 중복`() {
        val existing = listOf(registered("치과 예약", LocalDateTime.of(2026, 12, 19, 15, 0), rawHash = "abc123"))
        val dup = DuplicateGuard.findDuplicate(
            parsed("치과 예약", LocalDateTime.of(2026, 12, 20, 9, 0)),
            "abc123",
            existing
        )
        assertNotNull(dup)
    }

    @Test
    fun `같은 시간대에 유사한 제목이면 중복`() {
        val existing = listOf(registered("치과 예약", LocalDateTime.of(2026, 12, 19, 15, 0)))
        val dup = DuplicateGuard.findDuplicate(
            parsed("치과예약", LocalDateTime.of(2026, 12, 19, 15, 0)),
            "different-hash",
            existing
        )
        assertNotNull(dup)

        // 5분 이내도 같은 시간대로 본다
        val near = DuplicateGuard.findDuplicate(
            parsed("치과 예약", LocalDateTime.of(2026, 12, 19, 15, 3)),
            "another-hash",
            existing
        )
        assertNotNull(near)
    }

    @Test
    fun `시간이나 제목이 다르면 중복이 아니다`() {
        val existing = listOf(registered("치과 예약", LocalDateTime.of(2026, 12, 19, 15, 0)))
        assertNull(
            DuplicateGuard.findDuplicate(
                parsed("팀 회의", LocalDateTime.of(2026, 12, 19, 15, 0)),
                "hash-1",
                existing
            )
        )
        assertNull(
            DuplicateGuard.findDuplicate(
                parsed("치과 예약", LocalDateTime.of(2026, 12, 20, 15, 0)),
                "hash-2",
                existing
            )
        )
    }

    @Test
    fun `실행취소된 내역은 중복으로 보지 않는다`() {
        val existing = listOf(registered("치과 예약", LocalDateTime.of(2026, 12, 19, 15, 0), rawHash = "h", undone = true))
        assertNull(
            DuplicateGuard.findDuplicate(
                parsed("치과 예약", LocalDateTime.of(2026, 12, 19, 15, 0)),
                "h",
                existing
            )
        )
    }

    @Test
    fun `기기 캘린더의 기존 일정과도 비교한다`() {
        val start = LocalDateTime.of(2026, 12, 19, 15, 0)
        val millis = start.atZone(java.time.ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli()
        val events = listOf(
            ExistingCalendarEvent(eventId = 77, title = "치과 예약", beginMillis = millis, description = "직접 적은 일정"),
            ExistingCalendarEvent(eventId = 78, title = "다른 제목", beginMillis = millis - 3_600_000, description = "원문 해시: autoplan:deadbeef")
        )
        assertNotNull(
            DuplicateGuard.findDuplicateInCalendar(parsed("치과예약", start), "no-hash", events)
        )
        assertNotNull(
            DuplicateGuard.findDuplicateInCalendar(parsed("아무 제목", start.plusHours(1)), "deadbeef", events)
        )
        assertNull(
            DuplicateGuard.findDuplicateInCalendar(parsed("아무 제목", start.plusHours(5)), "no-hash", events)
        )
    }
}
