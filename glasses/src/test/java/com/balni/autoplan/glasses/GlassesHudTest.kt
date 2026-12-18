package com.balni.autoplan.glasses

import com.balni.autoplan.shared.hud.HudLayoutEngine
import com.balni.autoplan.shared.hud.HudOverlapChecker
import com.balni.autoplan.shared.model.ParseSource
import com.balni.autoplan.shared.model.RegisteredSchedule
import com.balni.autoplan.shared.protocol.AutoPlanCodec
import com.balni.autoplan.shared.protocol.AutoPlanStatus
import com.balni.autoplan.shared.protocol.Protocol
import com.balni.autoplan.shared.protocol.ScheduleMessage
import com.balni.autoplan.shared.update.ReleaseInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** 안경 모듈 상태 전이와 480×640 HUD 렌더 검사 — 수신 패킷을 안경 화면까지 그대로 따라간다. */
class GlassesHudTest {

    private val zone = ZoneId.of("Asia/Seoul")

    private fun millis(t: LocalDateTime): Long = t.atZone(zone).toInstant().toEpochMilli()

    private fun schedule(id: String, title: String, start: LocalDateTime, location: String = "강남역", keyword: String = "예약") =
        RegisteredSchedule(
            id = id,
            eventId = 100L + id.length,
            calendarId = 7,
            calendarName = "ssil247@gmail.com · 내 캘린더",
            title = title,
            startMillis = millis(start),
            endMillis = millis(start.plusHours(1)),
            location = location,
            matchedKeyword = keyword,
            sourcePackage = "com.kakao.talk",
            sourceLabel = "카카오톡",
            rawHash = "0123456789abcdef0123456789abcdef",
            rawPreview = "내일 오후 3시 강남역에서 치과 예약 있어요",
            registeredAtMillis = millis(LocalDateTime.of(2026, 12, 18, 11, 20)),
            parseSource = ParseSource.ON_DEVICE
        )

    private fun sampleMessage(): ScheduleMessage {
        val newSchedule = schedule("new", "치과 예약", LocalDateTime.of(2026, 12, 19, 15, 0))
        val today = listOf(
            schedule("a", "팀 회의", LocalDateTime.of(2026, 12, 18, 18, 0), location = "본사", keyword = "회의"),
            newSchedule,
            schedule("b", "병원 정기검진", LocalDateTime.of(2026, 12, 22, 10, 30), location = "서울성모병원", keyword = "병원")
        ).sortedBy { it.startMillis }
        return ScheduleMessage(newSchedule, today, millis(LocalDateTime.of(2026, 12, 18, 11, 20)))
    }

    @Test
    fun `폰이 보낸 schedule 패킷을 안경 상태로 옮긴다`() {
        val json = AutoPlanCodec.encodeSchedule(sampleMessage())
        assertEquals(Protocol.MessageType.SCHEDULE, AutoPlanCodec.typeOf(json))
        assertFalse(json.contains('\n'))
        val decoded = AutoPlanCodec.decodeSchedule(json)!!
        val state = HudState(btConnected = true).withSchedule(decoded)
        assertEquals("치과 예약", state.newSchedule?.title)
        assertEquals(3, state.message?.todayEvents?.size)
        assertFalse(state.detail)

        val frame = HudLayoutEngine.build(
            message = state.message,
            btConnected = state.btConnected,
            detail = state.detail,
            width = 480,
            height = 640
        )
        assertEquals(emptyList<Any>(), HudOverlapChecker.check(frame).toList())
        val lines = frame.lines().joinToString(" | ")
        assertTrue(lines.contains("2026.12.19 (토) 15:00~16:00"))
        assertTrue(lines.contains("매칭 키워드: 예약"))
        assertTrue(lines.contains("장소: 강남역"))
        assertTrue(lines.contains("오늘 등록된 일정 (3)"))
    }

    @Test
    fun `길게 눌러 상세 · 한 번 탭 · clear 전환`() {
        val state = HudState(btConnected = true)
        assertNull(state.newSchedule)
        assertEquals(state, state.toggleDetail()) // 일정이 없으면 상세로 가지 않는다

        val withMsg = state.withSchedule(sampleMessage())
        val detail = withMsg.toggleDetail()
        assertTrue(detail.detail)
        val detailFrame = HudLayoutEngine.build(detail.message, btConnected = true, detail = true, width = 480, height = 640)
        assertTrue(HudOverlapChecker.check(detailFrame).isEmpty())
        assertTrue(detailFrame.lines().any { it.contains("[등록 일정 상세]") })

        val notice = withMsg.withNotice("안경 앱 업데이트 중 50%")
        assertEquals("안경 앱 업데이트 중 50%", notice.notice)
        assertEquals(withMsg.withSchedule(sampleMessage()).notice, "")

        val cleared = withMsg.cleared()
        assertNull(cleared.message)
        val waitingFrame = HudLayoutEngine.build(cleared.message, btConnected = true, detail = cleared.detail, width = 480, height = 640)
        assertTrue(HudOverlapChecker.check(waitingFrame).isEmpty())
        assertTrue(waitingFrame.lines().any { it.contains("[일정 대기]") })
    }

    @Test
    fun `상태 메시지와 480x640 대기 화면`() {
        val status = AutoPlanCodec.decodeStatus(AutoPlanCodec.encodeStatus(AutoPlanStatus("등록 완료", 3, "")))!!
        val state = HudState().withStatus(status)
        assertEquals("등록 완료", state.status.text)
        assertEquals(3, state.status.count)

        val frame = HudLayoutEngine.build(state.message, btConnected = false, detail = false, width = 480, height = 640)
        assertTrue(HudOverlapChecker.check(frame).isEmpty())
        assertTrue(frame.lines().any { it.contains("안경 연결 대기") })
    }

    @Test
    fun `키워드 알림 패킷을 안경 화면에 표시한다`() {
        val alert = com.balni.autoplan.shared.protocol.KeywordAlertMessage(
            id = "k1", matchedKeyword = "생일", title = "우리 가족방",
            sourcePackage = "com.kakao.talk", sourceLabel = "카카오톡",
            text = "다음 주쯤 어머니 생신 생일인데 같이 챙기자", receivedAtMillis = millis(LocalDateTime.of(2026, 12, 18, 11, 22))
        )
        val json = AutoPlanCodec.encodeKeywordAlert(alert)
        assertEquals(Protocol.MessageType.KEYWORD_ALERT, AutoPlanCodec.typeOf(json))
        val decoded = AutoPlanCodec.decodeKeywordAlert(json)!!
        val state = HudState(btConnected = true).withKeywordAlert(decoded)
        assertNull(state.message)
        assertEquals("생일", state.keywordAlert?.matchedKeyword)

        val frame = HudLayoutEngine.build(
            message = state.message, btConnected = true, detail = state.detail,
            width = 480, height = 640, keywordAlert = state.keywordAlert
        )
        assertTrue(HudOverlapChecker.check(frame).isEmpty())
        val lines = frame.lines().joinToString(" | ")
        assertTrue(lines.contains("[키워드 알림]"))
        assertTrue(lines.contains("매칭 키워드: 생일"))
        assertTrue(lines.contains("출처: 카카오톡 · 우리 가족방"))

        // 다음 일정이 오면 키워드 알림 화면은 일정 화면으로 바뀐다
        val next = state.withSchedule(sampleMessage())
        assertNull(next.keywordAlert)
        assertEquals("치과 예약", next.newSchedule?.title)

        // clear 면 모두 지운다
        val cleared = state.withSchedule(sampleMessage()).withKeywordAlert(decoded).cleared()
        assertNull(cleared.message)
        assertNull(cleared.keywordAlert)
    }

    @Test
    fun `안경 자산 이름과 펌업 대상`() {
        assertEquals("BalniAutoPlan-Glasses-v1.0.apk", ReleaseInfo.GLASSES_ASSET_V1_0)
        assertTrue(ReleaseInfo.GLASSES_ASSET_V1_0.startsWith(ReleaseInfo.GLASSES_ASSET_PREFIX))
    }
}
