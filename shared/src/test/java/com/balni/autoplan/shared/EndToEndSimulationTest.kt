package com.balni.autoplan.shared

import com.balni.autoplan.shared.calendar.CalendarEventDraft
import com.balni.autoplan.shared.hud.HudLayoutEngine
import com.balni.autoplan.shared.hud.HudOverlapChecker
import com.balni.autoplan.shared.model.ExistingCalendarEvent
import com.balni.autoplan.shared.model.MessageEnvelope
import com.balni.autoplan.shared.model.MessageSources
import com.balni.autoplan.shared.model.ParseSource
import com.balni.autoplan.shared.model.ParsedSchedule
import com.balni.autoplan.shared.protocol.AutoPlanCodec
import com.balni.autoplan.shared.protocol.Protocol
import com.balni.autoplan.shared.text.ScheduleTexts
import com.balni.autoplan.shared.workflow.AutoPlanWorkflow
import com.balni.autoplan.shared.workflow.CalendarStore
import com.balni.autoplan.shared.workflow.GeminiEnricher
import com.balni.autoplan.shared.workflow.GlassesChannel
import com.balni.autoplan.shared.workflow.ProcessResult
import com.balni.autoplan.shared.workflow.WorkflowConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * 끝에서 끝까지 시뮬레이션 —
 * 알림 수신 → 키워드 필터 → 한국어 파싱 → 중복 방지 → 캘린더 매핑 → BT 패킷 → 안경 480×640 HUD 겹침 0건.
 *
 * 안드로이드 없이 `:shared` 안에서 가짜 캘린더·가짜 안경 채널로 실제 코드 경로를 그대로 돌린다.
 */
class EndToEndSimulationTest {

    private val now: LocalDateTime = LocalDateTime.of(2026, 12, 18, 11, 10)

    class FakeCalendar : CalendarStore {
        val drafts = mutableListOf<CalendarEventDraft>()
        val events = mutableListOf<ExistingCalendarEvent>()
        val deleted = mutableSetOf<Long>()
        var failInserts = false
        private var nextId = 1000L

        override fun findExisting(calendarId: Long, fromMillis: Long, toMillis: Long): List<ExistingCalendarEvent> =
            events.filter { it.calendarId == calendarId && !deleted.contains(it.eventId) && it.beginMillis in fromMillis..toMillis }

        override fun insert(draft: CalendarEventDraft): Long? {
            if (failInserts) return null
            val id = nextId++
            drafts.add(draft)
            events.add(
                ExistingCalendarEvent(id, draft.calendarId, draft.title, draft.beginMillis, draft.endMillis, draft.description, draft.location)
            )
            return id
        }

        override fun delete(calendarId: Long, eventId: Long): Boolean {
            val exists = events.any { it.calendarId == calendarId && it.eventId == eventId } && !deleted.contains(eventId)
            if (exists) deleted.add(eventId)
            return exists
        }

        fun liveCount(): Int = events.count { !deleted.contains(it.eventId) }
    }

    class FakeGlasses : GlassesChannel {
        val lines = mutableListOf<String>()
        var connected = 1
        override fun send(line: String): Int {
            lines.add(line)
            return connected
        }
    }

    private fun workflow(
        calendar: FakeCalendar,
        glasses: FakeGlasses,
        autoRegister: Boolean = true,
        include: List<String> = listOf("예약", "회의", "병원", "회식", "모임"),
        exclude: List<String> = listOf("취소", "광고"),
        gemini: GeminiEnricher? = null
    ) = AutoPlanWorkflow(
        config = WorkflowConfig(
            includeKeywords = include,
            excludeKeywords = exclude,
            autoRegister = autoRegister,
            calendarId = 7L,
            calendarName = "ssil247@gmail.com · 내 캘린더"
        ),
        calendar = calendar,
        glasses = glasses,
        gemini = gemini
    )

    private fun hudOf(line: String) = HudLayoutEngine.build(
        message = AutoPlanCodec.decodeSchedule(line)!!,
        btConnected = true,
        width = 480,
        height = 640
    )

    private fun assertClean(frame: com.balni.autoplan.shared.hud.HudFrame, label: String) {
        val findings = HudOverlapChecker.check(frame)
        assertTrue("$label 겹침 ${findings.size}건: $findings", findings.isEmpty())
    }

    @Test
    fun `알림 수신부터 안경 HUD 겹침 0건까지 전 구간`() {
        val calendar = FakeCalendar()
        val glasses = FakeGlasses()
        // 기기에 이미 들어 있던 남의 일정 — 같은 시간·제목이면 중복으로 걸러야 한다
        calendar.events.add(
            ExistingCalendarEvent(
                eventId = 501,
                calendarId = 7L,
                title = "가족 모임",
                beginMillis = LocalDateTime.of(2026, 12, 20, 10, 0)
                    .atZone(java.time.ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli(),
                description = "직접 적은 일정"
            )
        )
        val wf = workflow(calendar, glasses)

        // 1) 카카오톡 알림 → 등록 → 안경 전송
        val r1 = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "우리 가족방", "내일 오후 3시 강남역에서 치과 예약 있어요"), now)
        assertTrue(r1 is ProcessResult.RegisteredNow)
        r1 as ProcessResult.RegisteredNow
        assertEquals("치과 예약", r1.schedule.title)
        assertEquals("강남역", r1.schedule.location)
        assertEquals("예약", r1.schedule.matchedKeyword)
        assertEquals(1, r1.todayEvents.size)
        assertEquals(1, r1.glassesSent)
        assertEquals(1, calendar.drafts.size)
        assertEquals("Asia/Seoul", calendar.drafts[0].timeZone)
        assertEquals(1, glasses.lines.size)
        assertEquals(Protocol.MessageType.SCHEDULE, AutoPlanCodec.typeOf(glasses.lines[0]))
        assertFalse(glasses.lines[0].contains('\n'))

        val frame1 = hudOf(glasses.lines[0])
        assertClean(frame1, "1건째 HUD")
        val text1 = frame1.lines().joinToString(" | ")
        assertTrue(text1.contains("2026.12.19 (토) 15:00~16:00"))
        assertTrue(text1.contains("치과 예약"))
        assertTrue(text1.contains("매칭 키워드: 예약"))
        assertTrue(text1.contains("장소: 강남역"))
        assertTrue(text1.contains("오늘 등록된 일정 (1)"))

        // 2) 같은 내용이 문자로 한 번 더 온다 → 원문 해시 중복
        val r2 = wf.onMessage(MessageEnvelope(MessageSources.SAMSUNG_MSG, "", "내일 오후 3시 강남역에서 치과 예약 있어요"), now)
        assertTrue(r2 is ProcessResult.DuplicateDetected)
        assertEquals(1, calendar.drafts.size)
        assertEquals(1, glasses.lines.size)

        // 3) 구글 메시지 — 장소 라벨 + 다른 날짜
        val r3 = wf.onMessage(MessageEnvelope(MessageSources.GOOGLE_MSG, "", "12/25 오전 10시 30분 병원 예약\n장소: 서울성모병원"), now)
        assertTrue(r3 is ProcessResult.RegisteredNow)
        r3 as ProcessResult.RegisteredNow
        assertEquals("병원 예약", r3.schedule.title)
        assertEquals("서울성모병원", r3.schedule.location)
        assertEquals(2, r3.todayEvents.size)
        val frame3 = hudOf(glasses.lines.last())
        assertClean(frame3, "2건째 HUD")
        assertTrue(frame3.lines().joinToString(" | ").contains("장소: 서울성모병원"))

        // 4) 공유 시트 — 다음주 화요일
        val r4 = wf.onMessage(MessageEnvelope(MessageSources.SHARE, "", "다음주 화요일 오전 9시 팀 회의 @본사"), now)
        assertTrue(r4 is ProcessResult.RegisteredNow)
        r4 as ProcessResult.RegisteredNow
        assertEquals(LocalDateTime.of(2026, 12, 22, 9, 0), r4.schedule.startMillis
            .let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.of("Asia/Seoul")).toLocalDateTime() })
        assertEquals("본사", r4.schedule.location)

        // 5) 직접 입력 — 오늘 저녁
        val r5 = wf.onMessage(MessageEnvelope(MessageSources.MANUAL, "", "오늘 저녁 7시 회식 @을지로"), now)
        assertTrue(r5 is ProcessResult.RegisteredNow)
        assertEquals(4, (r5 as ProcessResult.RegisteredNow).todayEvents.size)

        // 6) 제외 키워드
        val r6 = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "내일 3시 회의 취소"), now)
        assertTrue(r6 is ProcessResult.Ignored)
        assertTrue((r6 as ProcessResult.Ignored).reason.contains("취소"))

        // 7) 같은 시간이라도 제목이 다른 일정은 등록된다
        val r7 = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "내일 3시 회의"), now)
        assertTrue(r7 is ProcessResult.RegisteredNow)
        assertEquals(5, (r7 as ProcessResult.RegisteredNow).todayEvents.size)

        // 8) 같은 알림이 또 오면 중복
        val r8 = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "내일 3시 회의"), now)
        assertTrue(r8 is ProcessResult.DuplicateDetected)

        // 9) 포함 키워드가 없는 글
        val r9 = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "나 오늘 좀 늦어"), now)
        assertTrue(r9 is ProcessResult.Ignored)

        // 10) 기기 캘린더에 이미 있는 같은 일정은 중복으로 거른다
        val r10 = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "12/20 오전 10시 가족 모임"), now)
        assertTrue(r10 is ProcessResult.DuplicateDetected)
        assertTrue((r10 as ProcessResult.DuplicateDetected).fromCalendar)

        // 전체 결과 — 5건 등록, 안경 5줄, 모두 겹침 0건
        assertEquals(5, calendar.drafts.size)
        assertEquals(5, glasses.lines.size)
        assertEquals(5, wf.history.size)
        assertEquals(5, wf.registeredToday(millis(now)).size)
        for ((i, line) in glasses.lines.withIndex()) {
            assertClean(hudOf(line), "전체 ${i + 1}번째 HUD")
        }
        val lastFrame = hudOf(glasses.lines.last())
        assertTrue(lastFrame.lines().any { it.contains("오늘 등록된 일정 (5)") })
        // 5건이 모두 목록에 보인다
        val listText = lastFrame.lines().joinToString(" | ")
        assertTrue(listText.contains("치과 예약"))
        assertTrue(listText.contains("병원 예약"))
        assertTrue(listText.contains("팀 회의"))
        assertTrue(listText.contains("회식"))
        assertTrue(listText.contains("회의"))
    }

    private fun millis(t: LocalDateTime): Long =
        t.atZone(java.time.ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli()

    @Test
    fun `확인 후 등록 모드에서는 확인을 눌러야 등록된다`() {
        val calendar = FakeCalendar()
        val glasses = FakeGlasses()
        val wf = workflow(calendar, glasses, autoRegister = false)

        val pending = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "내일 오후 3시 치과 예약"), now)
        assertTrue(pending is ProcessResult.PendingConfirmation)
        pending as ProcessResult.PendingConfirmation
        assertEquals(1, wf.pending.size)
        assertEquals(0, calendar.drafts.size)
        assertEquals(0, glasses.lines.size)

        val confirmed = wf.confirmPending(pending.candidate.id, now)
        assertTrue(confirmed is ProcessResult.RegisteredNow)
        assertEquals(1, calendar.drafts.size)
        assertEquals(1, glasses.lines.size)
        assertEquals(0, wf.pending.size)
        assertClean(hudOf(glasses.lines[0]), "확인 후 등록 HUD")

        // 무시하면 등록되지 않는다
        val p2 = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "내일 오후 5시 병원 예약"), now)
        p2 as ProcessResult.PendingConfirmation
        assertTrue(wf.dismissPending(p2.candidate.id))
        assertEquals(1, calendar.drafts.size)
        assertEquals(0, wf.pending.size)
    }

    @Test
    fun `원터치 실행취소는 캘린더 일정을 지우고 오늘 목록에서 뺀다`() {
        val calendar = FakeCalendar()
        val glasses = FakeGlasses()
        val wf = workflow(calendar, glasses)

        val r = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "내일 오후 3시 치과 예약"), now)
        r as ProcessResult.RegisteredNow
        assertEquals(1, calendar.liveCount())
        assertEquals(1, wf.registeredToday(millis(now)).size)

        assertTrue(wf.undo(r.schedule.id))
        assertEquals(0, calendar.liveCount())
        assertTrue(calendar.deleted.contains(r.schedule.eventId))
        assertTrue(wf.history[0].undone)
        assertTrue(wf.registeredToday(millis(now)).isEmpty())
        assertFalse("이미 취소한 일정은 다시 취소되지 않는다", wf.undo(r.schedule.id))
        assertFalse("없는 id", wf.undo("nope"))

        // 실행취소 뒤 같은 메시지를 다시 받으면 새로 등록된다
        val again = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "내일 오후 3시 치과 예약"), now)
        assertTrue(again is ProcessResult.RegisteredNow)
        assertEquals(1, calendar.liveCount())
    }

    @Test
    fun `선택형 Gemini 는 모호한 문장만 보강하고 실패하면 온디바이스로 폴백한다`() {
        val calendar = FakeCalendar()
        val glasses = FakeGlasses()
        var calls = 0
        val failing = GeminiEnricher { _, _ ->
            calls++
            throw RuntimeException("network down")
        }
        val wf1 = workflow(calendar, glasses, gemini = failing)
        val ambiguous = wf1.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "3시에 치과 예약"), now)
        assertTrue(ambiguous is ProcessResult.RegisteredNow)
        assertEquals(1, calls)
        assertEquals(ParseSource.ON_DEVICE, (ambiguous as ProcessResult.RegisteredNow).schedule.parseSource)

        // 충분히 명확한 문장은 Gemini 를 부르지 않는다
        val clear = wf1.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "내일 오후 5시 병원 예약"), now)
        assertTrue(clear is ProcessResult.RegisteredNow)
        assertEquals(1, calls)

        // Gemini 가 일정을 돌려주면 그 결과를 쓴다 (온디바이스가 못 읽은 문장)
        val calendar2 = FakeCalendar()
        val glasses2 = FakeGlasses()
        val enricher = GeminiEnricher { text, base ->
            calls++
            ParsedSchedule(
                title = "어머니 생신",
                start = LocalDateTime.of(2027, 5, 8, 18, 0),
                end = LocalDateTime.of(2027, 5, 8, 20, 0),
                location = "우리집",
                confidence = 95,
                source = ParseSource.GEMINI
            )
        }
        val wf2 = workflow(calendar2, glasses2, include = listOf("생신"), gemini = enricher)
        val r = wf2.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "다음 달쯤 어머니 생신 있는데 같이 하자"), now)
        assertTrue(r is ProcessResult.RegisteredNow)
        r as ProcessResult.RegisteredNow
        assertEquals("어머니 생신", r.schedule.title)
        assertEquals(ParseSource.GEMINI, r.schedule.parseSource)
        assertEquals("우리집", r.schedule.location)
        assertClean(hudOf(glasses2.lines[0]), "Gemini 보강 HUD")
    }

    @Test
    fun `포함 키워드가 비어 있으면 날짜와 시간이 있는 모든 메시지를 처리한다`() {
        val calendar = FakeCalendar()
        val glasses = FakeGlasses()
        val wf = workflow(calendar, glasses, include = emptyList(), exclude = listOf("광고"))

        val ok = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "내일 오후 4시 약속"), now)
        assertTrue(ok is ProcessResult.RegisteredNow)
        val r = ok as ProcessResult.RegisteredNow
        assertEquals("", r.schedule.matchedKeyword)
        val frame = hudOf(glasses.lines[0])
        assertClean(frame, "전체 규칙 HUD")
        assertTrue(frame.lines().any { it.contains("매칭 키워드: (전체 · 날짜+시간 메시지)") })

        val noTime = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "내일 시간 나면 보자"), now)
        assertTrue(noTime is ProcessResult.Ignored)

        val noDate = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "오후 4시에 커피"), now)
        assertTrue("날짜가 없고 포함 키워드도 비면 날짜+시간 규칙에서 탈락", noDate is ProcessResult.Ignored)

        val excluded = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "내일 오후 4시 광고 행사"), now)
        assertTrue(excluded is ProcessResult.Ignored)
    }

    @Test
    fun `캘린더가 없으면 등록 실패를 돌려주고 내역을 남기지 않는다`() {
        val glasses = FakeGlasses()
        val wf = AutoPlanWorkflow(
            config = WorkflowConfig(includeKeywords = listOf("예약"), calendarId = 0L),
            calendar = FakeCalendar(),
            glasses = glasses
        )
        val r = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "", "내일 오후 3시 치과 예약"), now)
        assertTrue(r is ProcessResult.RegisterFailed)
        assertTrue(wf.history.isEmpty())
        assertTrue(glasses.lines.isEmpty())
    }

    @Test
    fun `알림 앱 판별`() {
        assertTrue(MessageSources.isSupportedNotification("com.kakao.talk"))
        assertTrue(MessageSources.isSupportedNotification("com.samsung.android.messaging"))
        assertTrue(MessageSources.isSupportedNotification("com.google.android.apps.messaging"))
        assertTrue(MessageSources.isSupportedNotification("com.android.mms"))
        assertTrue(MessageSources.isSupportedNotification("com.some.messaging.app"))
        assertFalse(MessageSources.isSupportedNotification("com.balni.autoplan.phone"))
        assertFalse(MessageSources.isSupportedNotification(MessageSources.SHARE))
        assertFalse(MessageSources.isSupportedNotification(MessageSources.MANUAL))
        assertFalse(MessageSources.isSupportedNotification(""))
        assertEquals("카카오톡", MessageSources.labelFor("com.kakao.talk"))
        assertEquals("삼성 메시지", MessageSources.labelFor("com.samsung.android.messaging"))
        assertEquals("구글 메시지", MessageSources.labelFor("com.google.android.apps.messaging"))
        assertEquals("공유 시트", MessageSources.labelFor(MessageSources.SHARE))
    }

    @Test
    fun `문구 도우미`() {
        val start = millis(LocalDateTime.of(2026, 12, 19, 15, 0))
        val end = millis(LocalDateTime.of(2026, 12, 19, 16, 30))
        assertEquals("2026.12.19 (토) 15:00~16:30", ScheduleTexts.formatDateTimeRange(start, end))
        assertEquals("12월 19일 토요일", ScheduleTexts.formatKoreanDate(start))
        assertEquals("오후 3시", ScheduleTexts.formatKoreanTime(start))
        assertEquals("오후 4시 30분", ScheduleTexts.formatKoreanTime(end))
        assertEquals("오전 12시", ScheduleTexts.formatKoreanTime(millis(LocalDateTime.of(2026, 12, 19, 0, 0))))
        assertEquals("오후 12시", ScheduleTexts.formatKoreanTime(millis(LocalDateTime.of(2026, 12, 19, 12, 0))))
        assertEquals("내일", ScheduleTexts.relativeDayLabel(start, millis(now)))
        assertEquals("모레", ScheduleTexts.relativeDayLabel(millis(LocalDateTime.of(2026, 12, 20, 9, 0)), millis(now)))
        assertEquals("오늘", ScheduleTexts.relativeDayLabel(millis(now), millis(now)))
    }

    @Test
    fun `무작위 50회 스트레스 시뮬레이션 - 겹침 0건과 등록 건수`() {
        val calendar = FakeCalendar()
        val glasses = FakeGlasses()
        val wf = workflow(calendar, glasses, include = listOf("모임", "약속", "회의"), exclude = listOf("취소"))
        var expected = 0
        for (i in 0 until 50) {
            // 날짜(i%7) × 시각(i%9) 조합이 0~49 에서 겹치지 않아 매번 새 시간대가 된다 (lcm 63)
            val day = 19 + (i % 7)
            val hour = 1 + (i % 9)
            val minute = if (i % 4 == 3) 30 else 0
            val timeText = "오후 ${hour}시" + if (minute == 30) " 30분" else ""
            val title = "모임 $i"
            val msg = "12/$day $timeText $title @강남역" + if (i % 5 == 0) ", 2시간" else ""
            val result = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "테스트방", msg), now)
            assertTrue("$i 번째 등록: $result", result is ProcessResult.RegisteredNow)
            expected++
            if (i % 10 == 9) {
                // 같은 메시지를 한 번 더 → 중복
                val dup = wf.onMessage(MessageEnvelope(MessageSources.KAKAO, "테스트방", msg), now)
                assertTrue("$i 번째 중복 감지: $dup", dup is ProcessResult.DuplicateDetected)
            }
            val frame = hudOf(glasses.lines.last())
            assertClean(frame, "$i 번째 HUD")
            assertTrue(frame.lines().joinToString(" | ").contains(title))
        }
        assertEquals(expected, calendar.drafts.size)
        assertEquals(expected, glasses.lines.size)
        assertEquals(expected, wf.history.count { !it.undone })
        assertNotNull(wf.registeredToday(millis(now)))
    }
}
