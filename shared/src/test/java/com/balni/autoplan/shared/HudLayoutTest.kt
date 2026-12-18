package com.balni.autoplan.shared

import com.balni.autoplan.shared.hud.HudAlign
import com.balni.autoplan.shared.hud.HudLayoutEngine
import com.balni.autoplan.shared.hud.HudOverlapChecker
import com.balni.autoplan.shared.model.RegisteredSchedule
import com.balni.autoplan.shared.protocol.ScheduleMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** 로키드 안경 480×640 HUD 레이아웃 — 요구된 정보가 모두 보이고 글자 겹침이 0건인지 검사. */
class HudLayoutTest {

    private val zone = ZoneId.of("Asia/Seoul")

    private fun millis(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()

    private fun schedule(
        id: String,
        title: String,
        start: LocalDateTime,
        location: String = "강남역",
        keyword: String = "예약",
        calendarName: String = "ssil247@gmail.com · 내 캘린더",
        registeredAt: LocalDateTime = LocalDateTime.of(2026, 12, 18, 11, 20)
    ) = RegisteredSchedule(
        id = id,
        eventId = 100L + id.hashCode().toLong().mod(1000),
        calendarId = 7,
        calendarName = calendarName,
        title = title,
        startMillis = start.atZone(zone).toInstant().toEpochMilli(),
        endMillis = start.plusHours(1).atZone(zone).toInstant().toEpochMilli(),
        location = location,
        matchedKeyword = keyword,
        sourcePackage = "com.kakao.talk",
        sourceLabel = "카카오톡",
        rawHash = "0123456789abcdef0123456789abcdef",
        rawPreview = "내일 오후 3시 강남역에서 치과 예약 있어요",
        registeredAtMillis = registeredAt.atZone(zone).toInstant().toEpochMilli()
    )

    private fun sampleMessage(): ScheduleMessage {
        val newSchedule = schedule("new", "치과 예약", LocalDateTime.of(2026, 12, 19, 15, 0))
        val a = schedule("a", "팀 회의", LocalDateTime.of(2026, 12, 18, 18, 0), location = "본사 3층", keyword = "회의")
        val b = schedule("b", "병원 정기검진", LocalDateTime.of(2026, 12, 22, 10, 30), location = "서울성모병원", keyword = "병원")
        return ScheduleMessage(newSchedule, listOf(a, newSchedule, b), millis(2026, 12, 18, 11, 20))
    }

    private fun assertClean(frame: com.balni.autoplan.shared.hud.HudFrame, label: String) {
        val findings = HudOverlapChecker.check(frame)
        assertTrue("$label 겹침/이탈 ${findings.size}건: ${findings.joinToString { "${it.kind}(${it.a}/${it.b})" }}", findings.isEmpty())
    }

    @Test
    fun `480x640 요약 HUD 에 날짜 시간 제목 키워드 장소와 오늘 목록이 모두 보인다`() {
        val frame = HudLayoutEngine.build(sampleMessage(), btConnected = true, width = 480, height = 640)
        assertClean(frame, "요약")
        val all = frame.lines().joinToString(" | ")
        assertTrue(all.contains("[새 일정 등록]"))
        assertTrue(all.contains("2026.12.19 (토) 15:00~16:00"))
        assertTrue(all.contains("치과 예약"))
        assertTrue(all.contains("매칭 키워드: 예약"))
        assertTrue(all.contains("장소: 강남역"))
        assertTrue(all.contains("오늘 등록된 일정 (3)"))
        // 오늘 등록된 일정 목록에 세 건이 모두 있다
        assertTrue(frame.lines().any { it.contains("팀 회의") })
        assertTrue(frame.lines().any { it.contains("병원 정기검진") })
        assertTrue(frame.lines().count { it.contains("치과 예약") } >= 2) // 새 일정 + 목록
    }

    @Test
    fun `상태줄은 y=60 이고 오른쪽에 오늘 건수`() {
        val frame = HudLayoutEngine.build(sampleMessage(), width = 480, height = 640)
        assertEquals(60f, HudLayoutEngine.STATUS_BASELINE, 0.001f)
        assertEquals(60f, frame.topMargin, 0.001f)
        val status = frame.texts.filter { it.baseline == 60f }
        assertEquals(2, status.size)
        assertTrue(status.any { it.align == HudAlign.LEFT && it.text == "안경 연결됨" })
        assertTrue(status.any { it.align == HudAlign.RIGHT && it.text == "오늘 3건" })
        // 상태줄 아래 내용은 모두 y=60 아래에서 시작한다
        assertTrue(frame.texts.filter { it.baseline > 60f }.all { it.top > 60f })
    }

    @Test
    fun `긴 제목 긴 장소 빈 키워드 빈 장소에서도 겹침 0건`() {
        val newSchedule = schedule(
            "new",
            "아주 긴 일정 제목을 가진 서울특별시 강남구 역삼동 대형 컨퍼런스 준비 모임",
            LocalDateTime.of(2026, 12, 19, 15, 0),
            location = "서울특별시 강남구 테헤란로 123 강남파이낸스센터 20층 대회의실 앞",
            keyword = ""
        )
        val msg = ScheduleMessage(
            newSchedule,
            listOf(newSchedule, schedule("x", "짧은 일정", LocalDateTime.of(2026, 12, 18, 9, 0), location = "", keyword = "")),
            millis(2026, 12, 18, 11, 20)
        )
        val frame = HudLayoutEngine.build(msg, width = 480, height = 640)
        assertClean(frame, "긴 문구")
        val all = frame.lines().joinToString(" | ")
        assertTrue(all.contains("매칭 키워드: (전체 · 날짜+시간 메시지)"))
        // 장소 문구는 잘림 없이 크기를 줄여 한 줄에 들어간다
        val loc = frame.texts.first { it.text.startsWith("장소: 서울특별시") }
        assertFalse(loc.text.contains("…"))
        assertTrue(loc.x + loc.estimatedWidth <= 480f + 1f)

        // 장소·키워드가 모두 비면 자리표시 문구
        val bare = ScheduleMessage(
            schedule("bare", "간단한 약속", LocalDateTime.of(2026, 12, 19, 15, 0), location = "", keyword = ""),
            emptyList(),
            millis(2026, 12, 18, 11, 20)
        )
        val bareFrame = HudLayoutEngine.build(bare, width = 480, height = 640)
        assertClean(bareFrame, "빈 값")
        assertTrue(bareFrame.lines().any { it == "장소: —" })
        assertTrue(bareFrame.lines().any { it == "매칭 키워드: (전체 · 날짜+시간 메시지)" })
    }

    @Test
    fun `오늘 등록된 일정이 많으면 외 N건으로 줄이고 새 일정은 목록에 남긴다`() {
        val newSchedule = schedule("new", "방금 등록한 치과 예약", LocalDateTime.of(2026, 12, 19, 15, 0))
        val others = (1..19).map { i ->
            schedule("e$i", "일정 $i", LocalDateTime.of(2026, 12, 18, 8 + (i % 10), 0))
        }
        val today = (others + newSchedule).sortedBy { it.startMillis }
        val msg = ScheduleMessage(newSchedule, today, millis(2026, 12, 18, 11, 20))
        val frame = HudLayoutEngine.build(msg, width = 480, height = 640)
        assertClean(frame, "많은 목록")
        assertTrue("외 N건 줄이 있어야 한다: ${frame.lines()}", frame.lines().any { it.startsWith("외 ") && it.endsWith("건") })
        // 새 일정은 목록에도 보인다 (같은 줄에 방금 등록한 치과 예약)
        assertTrue(frame.lines().any { it.contains("방금 등록한 치과 예약") && it.contains("12.19") })
    }

    @Test
    fun `상세 화면과 대기 화면도 겹침 0건`() {
        val detail = HudLayoutEngine.build(sampleMessage(), detail = true, width = 480, height = 640)
        assertClean(detail, "상세")
        assertTrue(detail.lines().any { it.contains("[등록 일정 상세]") })
        assertTrue(detail.lines().any { it.contains("출처: 카카오톡") })

        val idle = HudLayoutEngine.build(null, btConnected = false, width = 480, height = 640)
        assertClean(idle, "대기")
        assertTrue(idle.lines().any { it.contains("[일정 대기]") })
        assertTrue(idle.lines().any { it.contains("안경 연결 대기") })
        assertTrue(idle.lines().any { it.contains("오늘 0건") })
    }

    @Test
    fun `여러 화면 크기에서도 글자가 화면 밖으로 나가지 않는다`() {
        val msg = sampleMessage()
        for ((w, h) in listOf(480 to 640, 480 to 480, 640 to 640, 512 to 512)) {
            val frame = HudLayoutEngine.build(msg, width = w, height = h)
            for (t in frame.texts) {
                assertTrue("$w x $h 위로: '${t.text}'", t.top >= 0f)
                assertTrue("$w x $h 아래로: '${t.text}' bottom=${t.bottom}", t.bottom <= h)
                assertTrue("$w x $h 왼쪽: '${t.text}'", t.left >= -0.5f)
                assertTrue("$w x $h 오른쪽: '${t.text}' right=${t.right}", t.right <= w + 0.5f)
            }
            assertTrue("$w x $h 상태줄", frame.texts.any { it.baseline == 60f })
        }
    }

    @Test
    fun `글자 폭 근사와 줄바꿈과 자르기`() {
        val w = HudLayoutEngine.estimateWidth("치과 예약", 20f)
        assertTrue(w > 50f && w < 200f)
        val lines = HudLayoutEngine.wrap("아주 긴 일정 제목을 가진 서울특별시 강남구 역삼동 모임", 200f, 27f, 2)
        assertEquals(2, lines.size)
        assertTrue(lines.last().endsWith("…"))
        assertTrue(lines.all { HudLayoutEngine.estimateWidth(it, 27f) <= 201f })
        val size = HudLayoutEngine.fitSize("장소: 서울특별시 강남구 테헤란로 123", 200f, 20f)
        assertTrue(size in 11f..20f)
        val truncated = HudLayoutEngine.truncateToWidth("가나다라마바사아자차카타파하가나다라마바사아자차카타파하", 100f, 16f)
        assertTrue(truncated.endsWith("…"))
        assertTrue(HudLayoutEngine.estimateWidth(truncated, 16f) <= 100.5f)
    }

    @Test
    fun `오늘 목록 줄 문구`() {
        val e = schedule("a", "치과 예약", LocalDateTime.of(2026, 12, 19, 15, 0))
        assertEquals("12.19 (토) 15:00  치과 예약", HudLayoutEngine.todayListLine(e))
    }
}
