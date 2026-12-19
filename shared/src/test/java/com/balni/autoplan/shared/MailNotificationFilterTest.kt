package com.balni.autoplan.shared

import com.balni.autoplan.shared.calendar.CalendarEventDraft
import com.balni.autoplan.shared.filter.AppSourceFilter
import com.balni.autoplan.shared.filter.MailNotificationFilter
import com.balni.autoplan.shared.model.ExistingCalendarEvent
import com.balni.autoplan.shared.model.MessageEnvelope
import com.balni.autoplan.shared.model.MessageSources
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

/**
 * v1.2 — 메일 알림(네이버 메일 · 지메일) 감시.
 * 광고·프로모션·요약·인증 알림 필터, 예약/마감 키워드, 날짜·시간·장소 추출, 중복 알림 차단을 검증한다.
 */
class MailNotificationFilterTest {

    private val now: LocalDateTime = LocalDateTime.of(2026, 12, 18, 11, 10)
    private val defaultInclude = listOf("생일", "약속", "모임", "예약")

    private class FakeCalendar : CalendarStore {
        val drafts = mutableListOf<CalendarEventDraft>()
        val events = mutableListOf<ExistingCalendarEvent>()
        private var nextId = 3000L
        override fun findExisting(calendarId: Long, fromMillis: Long, toMillis: Long): List<ExistingCalendarEvent> =
            events.filter { it.calendarId == calendarId && it.beginMillis in fromMillis..toMillis }

        override fun insert(draft: CalendarEventDraft): Long? {
            val id = nextId++
            drafts.add(draft)
            events.add(ExistingCalendarEvent(id, draft.calendarId, draft.title, draft.beginMillis, draft.endMillis, draft.description, draft.location))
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
        include: List<String> = defaultInclude,
        autoRegister: Boolean = true,
        keywordAlertOn: Boolean = true
    ) = AutoPlanWorkflow(
        config = WorkflowConfig(
            includeKeywords = include,
            excludeKeywords = listOf("취소", "광고"),
            autoRegister = autoRegister,
            calendarId = 7L,
            calendarName = "ssil247@gmail.com · 내 캘린더",
            keywordAlertOn = keywordAlertOn
        ),
        calendar = calendar,
        glasses = glasses
    )

    // ── 패키지·소스 이름 ─────────────────────────────────────────────

    @Test
    fun `메일 패키지와 이름`() {
        assertTrue(MailNotificationFilter.isMailPackage("com.nhn.android.mail"))
        assertTrue(MailNotificationFilter.isMailPackage("com.google.android.gm"))
        assertFalse(MailNotificationFilter.isMailPackage("com.kakao.talk"))
        assertEquals("네이버 메일", MessageSources.labelFor("com.nhn.android.mail"))
        assertEquals("지메일", MessageSources.labelFor("com.google.android.gm"))
        assertTrue(MessageSources.isSupportedNotification("com.nhn.android.mail"))
        assertTrue(MessageSources.isSupportedNotification("com.google.android.gm"))
        assertEquals("com.nhn.android.mail", MessageSources.NAVER_MAIL)
        assertEquals("com.google.android.gm", MessageSources.GMAIL)
        // 기본 감시 목록에 메일이 들어 있다
        assertTrue(AppSourceFilter.DEFAULT.allows("com.nhn.android.mail"))
        assertTrue(AppSourceFilter.DEFAULT.allows("com.google.android.gm"))
    }

    // ── 광고 · 프로모션 필터 ──────────────────────────────────────────

    @Test
    fun `광고와 프로모션 메일은 일정으로 보지 않는다`() {
        val ad = MailNotificationFilter.check(
            "[광고] 연말 특가 세일",
            "12월 22일 오후 2시까지 예약하면 50% 할인! 수신거부 링크"
        )
        assertTrue(ad.isMail)
        assertFalse(ad.accepted)
        assertTrue(ad.reason.contains("광고"))

        val promo = MailNotificationFilter.check(
            "이벤트 안내",
            "12월 20일 오후 3시에 열리는 프로모션 — 쿠폰 증정 이벤트"
        )
        assertFalse(promo.accepted)

        val newsletter = MailNotificationFilter.check(
            "뉴스레터",
            "12/22 오후 2시 신상품 출시 기념 소식"
        )
        assertFalse(newsletter.accepted)
    }

    @Test
    fun `예약 확정 메일은 약한 광고 표현이 있어도 받아들인다`() {
        val r = MailNotificationFilter.check(
            "○○호텔",
            "예약 확정 안내 — 2026.12.22 (화) 14:00 체크인\n회원 할인 혜택 안내 포함"
        )
        assertTrue(r.accepted)
        assertEquals("예약", r.scheduleKeyword)
        assertFalse(r.text.contains("네이버 메일"))
    }

    // ── 요약 · 인증 · 보안 알림 ───────────────────────────────────────

    @Test
    fun `요약 알림과 인증 보안 메일은 건너뛴다`() {
        val summary = MailNotificationFilter.check("네이버 메일", "새 메일 3통이 도착했습니다")
        assertFalse(summary.accepted)
        assertTrue(summary.reason.contains("요약") || summary.reason.contains("메일"))

        val empty = MailNotificationFilter.check("네이버 메일", "")
        assertFalse(empty.accepted)

        val code = MailNotificationFilter.check("Gmail", "인증번호 123456 — 12월 22일 오후 2시까지 입력")
        assertFalse(code.accepted)

        val login = MailNotificationFilter.check("네이버", "새 기기에서 로그인 시도가 있었습니다")
        assertFalse(login.accepted)
    }

    // ── 예약 · 마감 키워드 ───────────────────────────────────────────

    @Test
    fun `메일에서 예약과 마감 키워드를 찾는다`() {
        assertEquals("예약", MailNotificationFilter.scheduleKeyword("치과 예약 확정 안내"))
        assertEquals("마감", MailNotificationFilter.scheduleKeyword("신청 마감은 12월 22일"))
        assertEquals("접수", MailNotificationFilter.scheduleKeyword("12월 20일부터 접수 시작"))
        assertEquals("", MailNotificationFilter.scheduleKeyword("안녕하세요 반갑습니다"))
    }

    // ── 워크플로: 메일 → 캘린더 등록 ───────────────────────────────────

    @Test
    fun `지메일 예약 확정 알림에서 날짜 시간 장소를 뽑아 캘린더에 등록한다`() {
        val calendar = FakeCalendar()
        val glasses = FakeGlasses()
        val wf = workflow(calendar, glasses)

        val result = wf.onMessage(
            MessageEnvelope(
                packageName = MessageSources.GMAIL,
                title = "○○호텔",
                text = "예약 확정 안내\n2026.12.22 (화) 14:00\n장소: 서울 강남구 테헤란로 1"
            ),
            now
        )
        assertTrue("등록돼야 한다: $result", result is ProcessResult.RegisteredNow)
        result as ProcessResult.RegisteredNow
        assertEquals("지메일", result.schedule.sourceLabel)
        assertEquals("예약", result.schedule.matchedKeyword)
        assertEquals(2026, result.schedule.startMillis.toLocalDateTime().year)
        assertEquals(12, result.schedule.startMillis.toLocalDateTime().monthValue)
        assertEquals(22, result.schedule.startDateTime().dayOfMonth)
        assertEquals(14, result.schedule.startDateTime().hour)
        assertTrue(result.schedule.location.contains("서울 강남구"))
        assertEquals(1, calendar.drafts.size)
        assertEquals(1, glasses.lines.size)
    }

    @Test
    fun `네이버 메일 마감 키워드는 기본 포함 키워드에 없어도 메일에서 잡는다`() {
        val calendar = FakeCalendar()
        val wf = workflow(calendar, FakeGlasses())
        val result = wf.onMessage(
            MessageEnvelope(
                packageName = MessageSources.NAVER_MAIL,
                title = "복지관 소식",
                text = "2027.01.05 (화) 18:00 프로그램 신청 마감 안내\n장소: 인천 서구 복지관"
            ),
            now
        )
        assertTrue("마감 메일도 등록: $result", result is ProcessResult.RegisteredNow)
        result as ProcessResult.RegisteredNow
        assertEquals("마감", result.schedule.matchedKeyword)
        assertEquals("네이버 메일", result.schedule.sourceLabel)
    }

    @Test
    fun `메일 광고 알림은 무시하고 등록하지 않는다`() {
        val calendar = FakeCalendar()
        val wf = workflow(calendar, FakeGlasses())
        val result = wf.onMessage(
            MessageEnvelope(
                packageName = MessageSources.NAVER_MAIL,
                title = "[광고] 연말 세일",
                text = "12월 22일 오후 2시까지 예약하면 쿠폰 + 할인"
            ),
            now
        )
        assertTrue(result is ProcessResult.Ignored)
        assertTrue((result as ProcessResult.Ignored).reason.contains("광고"))
        assertEquals(0, calendar.drafts.size)
    }

    @Test
    fun `같은 메일 알림이 10분 안에 다시 오면 한 번만 처리한다`() {
        val calendar = FakeCalendar()
        val wf = workflow(calendar, FakeGlasses())
        val env = MessageEnvelope(
            packageName = MessageSources.GMAIL,
            title = "○○병원",
            text = "예약 확정 안내\n2026.12.24 (목) 10:30\n장소: 서울성모병원"
        )
        val first = wf.onMessage(env, now)
        assertTrue(first is ProcessResult.RegisteredNow)
        val second = wf.onMessage(env, now.plusMinutes(2))
        assertTrue(second is ProcessResult.Ignored)
        assertTrue((second as ProcessResult.Ignored).reason.contains("같은 내용"))
        assertEquals(1, calendar.drafts.size)
        // 창(10분)이 지나면 같은 알림도 다시 처리 경로로 들어간다(중복 등록은 DuplicateGuard 가 막는다)
        val later = wf.onMessage(env, now.plusMinutes(15))
        assertTrue(later is ProcessResult.DuplicateDetected)
        assertEquals(1, calendar.drafts.size)
    }

    @Test
    fun `날짜 없는 메일 예약 키워드는 키워드 알림만 보낸다`() {
        val calendar = FakeCalendar()
        val glasses = FakeGlasses()
        val wf = workflow(calendar, glasses)
        val result = wf.onMessage(
            MessageEnvelope(
                packageName = MessageSources.NAVER_MAIL,
                title = "미용실",
                text = "예약 확정되면 문자로 알려 드립니다"
            ),
            now
        )
        assertTrue("키워드 알림이어야 한다: $result", result is ProcessResult.KeywordAlert)
        assertEquals("예약", (result as ProcessResult.KeywordAlert).alert.matchedKeyword)
        assertEquals("네이버 메일", result.alert.sourceLabel)
        assertEquals(0, calendar.drafts.size)
    }

    @Test
    fun `메일 키워드 알림이 꺼져 있으면 날짜와 시간이 있는 메일만 처리한다`() {
        val calendar = FakeCalendar()
        val wf = workflow(calendar, FakeGlasses(), keywordAlertOn = false)
        val noDate = wf.onMessage(
            MessageEnvelope(MessageSources.NAVER_MAIL, "미용실", "예약 확정되면 문자로 알려 드립니다"),
            now
        )
        assertTrue(noDate is ProcessResult.Ignored)

        val dated = wf.onMessage(
            MessageEnvelope(
                MessageSources.NAVER_MAIL, "미용실", "2026.12.23 (수) 11:00 방문 예약"
            ),
            now
        )
        assertTrue("날짜+시간이 있으면 등록: $dated", dated is ProcessResult.RegisteredNow)
    }

    @Test
    fun `메일이 아닌 알림은 메일 필터가 그대로 통과시킨다`() {
        val c = MailNotificationFilter.check(
            MessageEnvelope(MessageSources.KAKAO, "우리 가족방", "[광고] 같은 글도 카톡은 그대로")
        )
        assertFalse(c.isMail)
        assertTrue(c.accepted)
        assertEquals("우리 가족방\n[광고] 같은 글도 카톡은 그대로", c.text)
    }

    private fun com.balni.autoplan.shared.model.RegisteredSchedule.startDateTime(): LocalDateTime =
        java.time.Instant.ofEpochMilli(startMillis)
            .atZone(java.time.ZoneId.of("Asia/Seoul"))
            .toLocalDateTime()

    private fun Long.toLocalDateTime(): LocalDateTime =
        java.time.Instant.ofEpochMilli(this)
            .atZone(java.time.ZoneId.of("Asia/Seoul"))
            .toLocalDateTime()
}
