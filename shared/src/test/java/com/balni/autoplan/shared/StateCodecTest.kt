package com.balni.autoplan.shared

import com.balni.autoplan.shared.model.ParseSource
import com.balni.autoplan.shared.model.ParsedSchedule
import com.balni.autoplan.shared.model.PendingCandidate
import com.balni.autoplan.shared.model.RegisteredSchedule
import com.balni.autoplan.shared.protocol.AutoPlanStateCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class StateCodecTest {

    @Test
    fun `등록 내역과 확인 대기 목록을 JSON 으로 저장하고 되읽는다`() {
        val schedule = RegisteredSchedule(
            id = "s1", eventId = 77, calendarId = 7, calendarName = "ssil247@gmail.com · 내 캘린더",
            title = "치과 \"예약\"", startMillis = 1797564000000L, endMillis = 1797567600000L,
            location = "강남역", matchedKeyword = "예약", sourcePackage = "com.kakao.talk",
            sourceLabel = "카카오톡", rawHash = "abc", rawPreview = "내일 오후 3시\n치과 예약",
            registeredAtMillis = 1797559800000L, parseSource = ParseSource.ON_DEVICE
        )
        val historyJson = AutoPlanStateCodec.encodeHistory(listOf(schedule, schedule.copy(id = "s2", undone = true)))
        val history = AutoPlanStateCodec.decodeHistory(historyJson)
        assertEquals(2, history.size)
        assertEquals("치과 \"예약\"", history[0].title)
        assertEquals(true, history[1].undone)

        val start = LocalDateTime.of(2026, 12, 19, 15, 0)
        val pending = PendingCandidate(
            id = "p1",
            parsed = ParsedSchedule(
                title = "팀 회의", start = start, end = start.plusHours(1), location = "본사",
                dateText = "12/22", timeText = "오전 9시", durationMinutes = 60,
                dateInferred = false, confidence = 85, source = ParseSource.ON_DEVICE
            ),
            matchedKeyword = "회의", sourcePackage = "com.kakao.talk", sourceLabel = "카카오톡",
            rawText = "12/22 오전 9시 팀 회의 @본사", rawHash = "hash", receivedAtMillis = 1797559800000L
        )
        val pendingJson = AutoPlanStateCodec.encodePending(listOf(pending))
        val decoded = AutoPlanStateCodec.decodePending(pendingJson)
        assertEquals(1, decoded.size)
        assertEquals("팀 회의", decoded[0].parsed.title)
        assertEquals(start, decoded[0].parsed.start)
        assertEquals("본사", decoded[0].parsed.location)
        assertEquals("회의", decoded[0].matchedKeyword)
        assertEquals("hash", decoded[0].rawHash)
    }

    @Test
    fun `빈 문자열이나 깨진 JSON 은 빈 목록`() {
        assertTrue(AutoPlanStateCodec.decodeHistory("").isEmpty())
        assertTrue(AutoPlanStateCodec.decodeHistory("not json").isEmpty())
        assertTrue(AutoPlanStateCodec.decodePending("").isEmpty())
        assertTrue(AutoPlanStateCodec.decodePending("{}").isEmpty())
        assertNull(AutoPlanStateCodec.decodePending("[{\"id\":\"x\"}]").firstOrNull())
    }
}
