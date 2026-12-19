package com.balni.autoplan.shared

import com.balni.autoplan.shared.model.ParseSource
import com.balni.autoplan.shared.parser.KoreanScheduleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** 온디바이스 한국어 일정 추출기 — 날짜·시간·소요시간·장소·제목을 고정 시각(2026-12-18 금 11:10)으로 검증. */
class KoreanScheduleParserTest {

    private val now: LocalDateTime = LocalDateTime.of(2026, 12, 18, 11, 10)

    private fun parse(text: String) = KoreanScheduleParser.parse(text, now)

    @Test
    fun `내일 오후 3시 강남역에서 치과 예약`() {
        val p = parse("내일 오후 3시 강남역에서 치과 예약 있어요")!!
        assertEquals(LocalDateTime.of(2026, 12, 19, 15, 0), p.start)
        assertEquals(LocalDateTime.of(2026, 12, 19, 16, 0), p.end)
        assertEquals("강남역", p.location)
        assertEquals("치과 예약", p.title)
        assertEquals(ParseSource.ON_DEVICE, p.source)
        assertFalse(p.dateInferred)
    }

    @Test
    fun `내일 오전 10시 30분 회의 at 회의실`() {
        val p = parse("내일 오전 10시 30분 회의 @회의실")!!
        assertEquals(LocalDateTime.of(2026, 12, 19, 10, 30), p.start)
        assertEquals("회의실", p.location)
        assertEquals("회의", p.title)
    }

    @Test
    fun `모레 24시간제 HH colon 시각`() {
        val p = parse("모레 09:30 병원")!!
        assertEquals(LocalDateTime.of(2026, 12, 20, 9, 30), p.start)
        assertEquals("병원", p.title)
    }

    @Test
    fun `글피 저녁 7시 회식`() {
        val p = parse("글피 저녁 7시 회식")!!
        assertEquals(LocalDateTime.of(2026, 12, 21, 19, 0), p.start)
        assertEquals("회식", p.title)
    }

    @Test
    fun `오늘 밤 11시 약속`() {
        val p = parse("오늘 밤 11시 약속")!!
        assertEquals(LocalDateTime.of(2026, 12, 18, 23, 0), p.start)
        assertEquals("약속", p.title)
    }

    @Test
    fun `이번주 월요일 3시 미팅`() {
        val p = parse("이번주 월요일 3시 미팅")!!
        assertEquals(LocalDateTime.of(2026, 12, 14, 15, 0), p.start)
        assertEquals("미팅", p.title)
    }

    @Test
    fun `다음주 화요일 오전 9시 팀 회의`() {
        val p = parse("다음주 화요일 오전 9시 팀 회의")!!
        assertEquals(LocalDateTime.of(2026, 12, 22, 9, 0), p.start)
        assertEquals("팀 회의", p.title)
    }

    @Test
    fun `오늘이 금요일이면 금요일 저녁 7시는 오늘 저녁`() {
        val p = parse("금요일 저녁 7시 회식")!!
        assertEquals(LocalDateTime.of(2026, 12, 18, 19, 0), p.start)
        assertEquals("회식", p.title)
    }

    @Test
    fun `M월 D일 + 장소 라벨 + 여러 줄`() {
        val p = parse("12/25 오전 10시30분 병원 예약\n장소: 서울성모병원")!!
        assertEquals(LocalDateTime.of(2026, 12, 25, 10, 30), p.start)
        assertEquals("서울성모병원", p.location)
        assertEquals("병원 예약", p.title)
    }

    @Test
    fun `1월 5일은 이미 지났으니 내년으로 넘긴다`() {
        val p = parse("1/5 14:00 신년 계획")!!
        assertEquals(LocalDateTime.of(2027, 1, 5, 14, 0), p.start)
        assertEquals("신년 계획", p.title)
    }

    @Test
    fun `12월 25일 오후 6시 성탄 저녁`() {
        val p = parse("12월 25일 오후 6시 성탄 저녁 @우리집")!!
        assertEquals(LocalDateTime.of(2026, 12, 25, 18, 0), p.start)
        assertEquals("우리집", p.location)
        assertEquals("성탄 저녁", p.title)
    }

    @Test
    fun `연도가 적힌 날짜`() {
        val p = parse("2027년 1월 3일 오전 8시 출발")!!
        assertEquals(LocalDateTime.of(2027, 1, 3, 8, 0), p.start)
        assertEquals("출발", p.title)
    }

    @Test
    fun `소요시간 2시간`() {
        val p = parse("다음주 수요일 오후 2시 2시간 회의")!!
        assertEquals(LocalDateTime.of(2026, 12, 23, 14, 0), p.start)
        assertEquals(LocalDateTime.of(2026, 12, 23, 16, 0), p.end)
        assertEquals(120, p.durationMinutes)
        assertEquals("회의", p.title)
    }

    @Test
    fun `시간 범위 부터 까지`() {
        val p = parse("내일 오후 3시부터 5시까지 상담")!!
        assertEquals(LocalDateTime.of(2026, 12, 19, 15, 0), p.start)
        assertEquals(LocalDateTime.of(2026, 12, 19, 17, 0), p.end)
        assertEquals(120, p.durationMinutes)
        assertEquals("상담", p.title)
    }

    @Test
    fun `colon 시간 범위`() {
        val p = parse("내일 15:00~17:30 워크숍")!!
        assertEquals(LocalDateTime.of(2026, 12, 19, 15, 0), p.start)
        assertEquals(LocalDateTime.of(2026, 12, 19, 17, 30), p.end)
        assertEquals("워크숍", p.title)
    }

    @Test
    fun `오전 시각 범위는 오후로 자연스럽게 이어진다`() {
        val p = parse("오늘 오전 11시~1시 미팅")!!
        assertEquals(LocalDateTime.of(2026, 12, 18, 11, 0), p.start)
        assertEquals(LocalDateTime.of(2026, 12, 18, 13, 0), p.end)
        assertEquals("미팅", p.title)
    }

    @Test
    fun `밤 시각 범위는 자정을 넘겨 다음 날로`() {
        val p = parse("오늘 밤 11시~1시 정비")!!
        assertEquals(LocalDateTime.of(2026, 12, 18, 23, 0), p.start)
        assertEquals(LocalDateTime.of(2026, 12, 19, 1, 0), p.end)
        assertEquals("정비", p.title)
    }

    @Test
    fun `시각만 있고 날짜가 없으면 오늘 또는 내일로 추정한다`() {
        val today = parse("오늘 3시에 은행")!!
        assertEquals(LocalDateTime.of(2026, 12, 18, 15, 0), today.start)
        assertFalse(today.dateInferred)

        val inferred = parse("10시에 치과")!!
        assertEquals(LocalDateTime.of(2026, 12, 19, 10, 0), inferred.start)
        assertTrue(inferred.dateInferred)
    }

    @Test
    fun `N시 M분 과 N시 반`() {
        val a = parse("내일 3시 30분 약속")!!
        assertEquals(LocalDateTime.of(2026, 12, 19, 15, 30), a.start)
        val b = parse("내일 3시 반 약속")!!
        assertEquals(LocalDateTime.of(2026, 12, 19, 15, 30), b.start)
    }

    @Test
    fun `오전 12시는 0시 오후 12시는 12시`() {
        val a = parse("내일 오전 12시 자정")!!
        assertEquals(0, a.start.hour)
        val b = parse("내일 오후 12시 점심")!!
        assertEquals(12, b.start.hour)
    }

    @Test
    fun `주말은 다가오는 토요일`() {
        val p = parse("주말에 3시 약속")!!
        assertEquals(LocalDateTime.of(2026, 12, 19, 15, 0), p.start)
        assertEquals("약속", p.title)
    }

    @Test
    fun `에서 장소와 앞 단어 붙이기`() {
        val a = parse("내일 10시 회사에서 미팅 있어")!!
        assertEquals("회사", a.location)
        assertEquals("미팅", a.title)

        val b = parse("내일 오후 1시 강남역 3번 출구에서 만나요")!!
        assertEquals("강남역 3번 출구", b.location)
        assertEquals("일정", b.title)
    }

    @Test
    fun `약속이라는 단어가 에서 앞에 오면 장소로 읽지 않는다`() {
        val p = parse("내일 4시 회의에서 발표 준비")!!
        assertEquals("", p.location)
    }

    @Test
    fun `카카오톡 알림 제목 줄이 섞여도 시간이 있는 줄에서 제목을 뽑는다`() {
        val p = parse("우리 가족방\n어머니 생신 5월 8일 오후 6시 @우리집")!!
        assertEquals(LocalDateTime.of(2027, 5, 8, 18, 0), p.start)
        assertEquals("어머니 생신", p.title)
        assertEquals("우리집", p.location)
    }

    @Test
    fun `제목이 길면 40자로 줄인다`() {
        val long = "아주아주아주아주아주아주아주아주아주아주 긴 일정 제목을 가진 모임 준비 작업"
        val p = parse("내일 오후 3시 $long")!!
        assertTrue(p.title.length <= 41)
        assertTrue(p.title.endsWith("…"))
    }

    @Test
    fun `시간이 없으면 일정으로 만들지 않는다`() {
        assertNull(parse("내일 병원 가"))
        assertNull(parse("생일 축하해"))
        assertTrue(KoreanScheduleParser.hasDate("내일 병원 가"))
        assertFalse(KoreanScheduleParser.hasTime("내일 병원 가"))
        assertTrue(KoreanScheduleParser.hasDateAndTime("내일 오후 3시 병원"))
        assertFalse(KoreanScheduleParser.hasDateAndTime("오후 3시에 만나"))
        assertTrue(KoreanScheduleParser.hasTime("오후 3시에 만나"))
    }

    @Test
    fun `소요시간 1시간 30분과 두 시간`() {
        val a = parse("내일 오후 2시 1시간 30분 교육")!!
        assertEquals(LocalDateTime.of(2026, 12, 19, 15, 30), a.end)
        val b = parse("내일 오후 2시 두 시간 교육")!!
        assertEquals(LocalDateTime.of(2026, 12, 19, 16, 0), b.end)
        val c = parse("내일 오후 2시, 40분 소요 교육")!!
        assertEquals(LocalDateTime.of(2026, 12, 19, 14, 40), c.end)
    }

    @Test
    fun `신뢰도는 모호한 날짜만 있을 때 낮아진다`() {
        val explicit = parse("내일 오후 3시 치과 예약")!!
        assertFalse(explicit.isAmbiguous)
        val inferred = parse("3시에 치과")!!
        assertTrue(inferred.isAmbiguous)
        assertTrue(explicit.confidence > inferred.confidence)
    }

    @Test
    fun `빈 문자열은 null`() {
        assertNull(parse(""))
        assertNull(parse("   "))
    }

    @Test
    fun `날짜만 있는 긴 알림에서도 시간 줄을 찾는다`() {
        val p = parse("친구야\n이번 주 금요일 오후 7시 반 모임 @종로")
        assertNotNull(p)
        assertEquals(LocalDateTime.of(2026, 12, 18, 19, 30), p!!.start)
        assertEquals("종로", p.location)
        assertEquals("모임", p.title)
    }

    @Test
    fun `v1_2 메일에서 흔한 점과 하이픈 날짜 형식`() {
        val dot = parse("예약 확정 안내\n2026.12.22 (화) 14:00\n장소: 서울 강남구")!!
        assertEquals(LocalDateTime.of(2026, 12, 22, 14, 0), dot.start)
        assertEquals("서울 강남구", dot.location)
        val dash = parse("2026-12-25 10:30 병원 정기검진")!!
        assertEquals(LocalDateTime.of(2026, 12, 25, 10, 30), dash.start)
        assertTrue(KoreanScheduleParser.hasDate("2026.12.22 화요일 오후 2시"))
        assertFalse(KoreanScheduleParser.hasDate("010-1234-5678"))
    }
}
