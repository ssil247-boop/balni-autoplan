package com.balni.autoplan.shared

import com.balni.autoplan.shared.calendar.CalendarEventDraft
import com.balni.autoplan.shared.hud.HudLayoutEngine
import com.balni.autoplan.shared.hud.HudOverlapChecker
import com.balni.autoplan.shared.model.ExistingCalendarEvent
import com.balni.autoplan.shared.model.MessageEnvelope
import com.balni.autoplan.shared.model.MessageSources
import com.balni.autoplan.shared.protocol.AutoPlanCodec
import com.balni.autoplan.shared.protocol.KeywordAlertMessage
import com.balni.autoplan.shared.protocol.Protocol
import com.balni.autoplan.shared.workflow.AutoPlanWorkflow
import com.balni.autoplan.shared.workflow.CalendarStore
import com.balni.autoplan.shared.workflow.GlassesChannel
import com.balni.autoplan.shared.workflow.ProcessResult
import com.balni.autoplan.shared.workflow.WorkflowConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** 키워드 알림 ON/OFF · 날짜·시간 없는 키워드 알림 · 네이버 캘린더 알림 재수신 중복 방지. */
class KeywordAlertTest {

    private val now: LocalDateTime = LocalDateTime.of(2026, 12, 18, 11, 10)
    private val defaultInclude = listOf("생일", "약속", "모임", "예약")

    private class FakeCalendar : CalendarStore {
        val drafts = mutableListOf<CalendarEventDraft>()
        val events = mutableListOf<ExistingCalendarEvent>()
        private var nextId = 2000L
        override fun findExisting(calendarId: Long, fromMillis: Long, toMillis: Long): List<ExistingCalendarEvent> =
            events.filter { it.calendarId == calendarId && it.beginMillis in fromMillis..toMillis }

        override fun insert(draft: CalendarEventDraft): Long? {
            val id = nextId++
            drafts.add(draft)
            events.add(ExistingCalendarEvent(id, draft.calendarId, draft.title, draft.beginMillis, draft.endMillis, draft.description))
            return id
        }

        override fun delete(calendarId: Long, eventId: Long): Boolean = true
    }

    private class FakeGlasses : GlassesChannel {
        val lines = mutableListOf<String>()
        override fun send(line: String): Int {
            lines.add(line)
            return 1
        }
    }

    private fun workflow(
        calendar: FakeCalendar,
        glasses: FakeGlasses,
        keywordAlertOn: Boolean = true,
        include: List<String> = defaultInclude
    ) = AutoPlanWorkflow(
        config = WorkflowConfig(
            includeKeywords = include,
            excludeKeywords = listOf("취소"),
            autoRegister = true,
            calendarId = 7L,
            calendarName = "ssil247@gmail.com · 내 캘린더",
            keywordAlertOn = keywordAlertOn
        ),
        calendar = calendar,
        glasses = glasses
    )

    @Test
    fun `keyword_alert 패킷 왕복`() {
        val alert = KeywordAlertMessage(
            id = "k1", matchedKeyword = "생일", title = "우리 가족방",
            sourcePackage = "com.kakao.talk", sourceLabel = "카카오톡",
            text = "다음 주쯤 어머니 생신 생일인데 같이 챙기자", receivedAtMillis = 1797559800000L
        )
        val json = AutoPlanCodec.encodeKeywordAlert(alert)
        assertFalse(json.contains('\n'))
        assertEquals(Protocol.MessageType.KEYWORD_ALERT, AutoPlanCodec.typeOf(json))
        val decoded = AutoPlanCodec.decodeKeywordAlert(json)!!
        assertEquals("k1", decoded.id)
        assertEquals("생일", decoded.matchedKeyword)
        assertEquals("우리 가족방", decoded.title)
        assertEquals("카카오톡", decoded.sourceLabel)
        assertEquals(alert.text, decoded.text)
        assertEquals(1797559800000L, decoded.receivedAtMillis)
    }

    @Test
    fun `날짜 시간이 없어도 키워드가 맞으면 키워드 알림만 보내고 일정은 등록하지 않는다`() {
        val calendar = FakeCalendar()
        val glasses = FakeGlasses()
        val wf = workflow(calendar, glasses)

        val result = wf.onMessage(
            MessageEnvelope(MessageSources.KAKAO, "우리 가족방", "다음 주쯤 어머니 생신 생일인데 같이 챙기자"),
            now
        )
        assertTrue(result is ProcessResult.KeywordAlert)
        result as ProcessResult.KeywordAlert
        assertEquals("생일", result.alert.matchedKeyword)
        assertEquals("카카오톡", result.alert.sourceLabel)
        assertEquals(0, calendar.drafts.size)
        assertTrue(wf.history.isEmpty())
        assertEquals(1, glasses.lines.size)
        val decoded = AutoPlanCodec.decodeKeywordAlert(glasses.lines[0])!!
        assertEquals("생일", decoded.matchedKeyword)
        assertEquals("우리 가족방", decoded.title)

        // 안경 480×640 키워드 알림 화면 — 겹침 0건
        val frame = HudLayoutEngine.build(
            message = null, btConnected = true, detail = false, width = 480, height = 640, keywordAlert = decoded
        )
        val findings = HudOverlapChecker.check(frame)
        assertTrue("키워드 알림 HUD 겹침: $findings", findings.isEmpty())
        val all = frame.lines().joinToString(" | ")
        assertTrue(all.contains("[키워드 알림]"))
        assertTrue(all.contains("매칭 키워드: 생일"))
        assertTrue(all.contains("출처: 카카오톡 · 우리 가족방"))
        assertTrue(all.contains("생신"))
        assertTrue(all.contains("날짜·시간이 없어 일정으로 등록하지 않았습니다"))

        // 같은 알림이 또 와도 반복 알리지 않는다
        val again = wf.onMessage(
            MessageEnvelope(MessageSources.KAKAO, "우리 가족방", "다음 주쯤 어머니 생신 생일인데 같이 챙기자"),
            now
        )
        assertTrue(again is ProcessResult.Ignored)
        assertEquals(1, glasses.lines.size)
    }

    @Test
    fun `키워드 알림이 꺼지면 포함 키워드를 쓰지 않고 날짜+시간 메시지만 처리한다`() {
        val calendar = FakeCalendar()
        val glasses = FakeGlasses()
        val wf = workflow(calendar, glasses, keywordAlertOn = false)

        val keywordOnly = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "다음 주쯤 생일 파티 하자"), now)
        assertTrue(keywordOnly is ProcessResult.Ignored)
        assertEquals(0, glasses.lines.size)

        // 기본 포함 키워드에 없는 문장도 날짜+시간이 있으면 등록된다
        val dated = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "내일 오후 3시 미용실"), now)
        assertTrue(dated is ProcessResult.RegisteredNow)
        assertEquals(1, calendar.drafts.size)
        assertEquals(1, glasses.lines.size)
        assertEquals(Protocol.MessageType.SCHEDULE, AutoPlanCodec.typeOf(glasses.lines[0]))

        // 켜져 있으면 같은 문장은 포함 키워드가 없어 무시된다
        val calendar2 = FakeCalendar()
        val glasses2 = FakeGlasses()
        val wfOn = workflow(calendar2, glasses2, keywordAlertOn = true)
        val ignored = wfOn.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "내일 오후 3시 미용실"), now)
        assertTrue(ignored is ProcessResult.Ignored)
        assertTrue((ignored as ProcessResult.Ignored).reason.contains("포함 키워드"))
        assertEquals(0, calendar2.drafts.size)
    }

    @Test
    fun `날짜와 시간이 함께 있고 키워드가 맞으면 일정 등록 + 키워드 안내`() {
        val calendar = FakeCalendar()
        val glasses = FakeGlasses()
        val wf = workflow(calendar, glasses)

        val result = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "내일 오후 3시 치과 예약"), now)
        assertTrue(result is ProcessResult.RegisteredNow)
        result as ProcessResult.RegisteredNow
        assertEquals("예약", result.schedule.matchedKeyword)
        assertEquals(1, calendar.drafts.size)
        assertEquals(Protocol.MessageType.SCHEDULE, AutoPlanCodec.typeOf(glasses.lines[0]))
        val frame = HudLayoutEngine.build(AutoPlanCodec.decodeSchedule(glasses.lines[0]), width = 480, height = 640)
        assertTrue(HudOverlapChecker.check(frame).isEmpty())
    }

    @Test
    fun `네이버 캘린더 알림이 같은 일정을 다시 보내면 중복 등록하지 않는다`() {
        val calendar = FakeCalendar()
        val glasses = FakeGlasses()
        val wf = workflow(calendar, glasses)

        // 1) 카톡으로 받은 일정 등록
        val first = wf.onMessage(
            MessageEnvelope(MessageSources.KAKAO, "우리 가족방", "내일 오후 3시 강남역에서 치과 예약 있어요"),
            now
        )
        assertTrue(first is ProcessResult.RegisteredNow)
        assertEquals(1, calendar.drafts.size)
        assertEquals(1, glasses.lines.size)

        // 2) 감시 앱에 들어 있는 네이버 캘린더 알림이 같은 일정을 다시 알려 온다
        assertTrue(AppSourceFilterDefaultAllows("com.nhn.android.calendar"))
        val naver = wf.onMessage(
            MessageEnvelope(MessageSources.NAVER_CALENDAR, "치과 예약", "12/19 오후 3시 강남역에서 치과 예약"),
            now
        )
        assertTrue("네이버 캘린더 재수신은 중복: $naver", naver is ProcessResult.DuplicateDetected)
        assertEquals(1, calendar.drafts.size)
        assertEquals(1, glasses.lines.size)

        // 3) 네이버 캘린더에서 온 '새' 일정은 정상 등록된다
        val fresh = wf.onMessage(
            MessageEnvelope(MessageSources.NAVER_CALENDAR, "", "12/24 오후 2시 병원 예약"),
            now
        )
        assertTrue(fresh is ProcessResult.RegisteredNow)
        assertEquals(2, calendar.drafts.size)
    }

    private fun AppSourceFilterDefaultAllows(pkg: String): Boolean =
        com.balni.autoplan.shared.filter.AppSourceFilter.DEFAULT.allows(pkg)

    @Test
    fun `기본 포함 키워드 네 개가 생일 약속 모임 예약이다`() {
        val wf = workflow(FakeCalendar(), FakeGlasses())
        // 기본 키워드 목록을 그대로 넣었을 때 네 단어 모두 각각 매칭된다
        for ((text, expected) in listOf(
            "어머니 생일 잊지마" to "생일",
            "토요일에 약속 있는데 시간 미정" to "약속",
            "동창 모임 하자" to "모임",
            "치과 예약 잡아야 해" to "예약"
        )) {
            val r = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", text), now)
            assertTrue("$expected 키워드 알림이어야 한다: $r", r is ProcessResult.KeywordAlert)
            assertEquals(expected, (r as ProcessResult.KeywordAlert).alert.matchedKeyword)
        }
    }
}
