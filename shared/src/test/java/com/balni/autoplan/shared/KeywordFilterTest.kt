package com.balni.autoplan.shared

import com.balni.autoplan.shared.filter.KeywordFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeywordFilterTest {

    @Test
    fun `쉼표 하이픈 줄바꿈으로 복수 키워드를 나눈다`() {
        val list = KeywordFilter.parseKeywords("예약, 치과 - 병원\n모임 ,, 예약")
        assertEquals(listOf("예약", "치과", "병원", "모임"), list)
    }

    @Test
    fun `포함 키워드 중 하나라도 있으면 통과하고 매칭 키워드를 남긴다`() {
        val r = KeywordFilter.match("내일 오후 3시 치과 예약 있어요", "예약,회의", "")
        assertTrue(r.accepted)
        assertEquals("예약", r.matchedKeyword)
    }

    @Test
    fun `제외 키워드가 있으면 포함 키워드가 있어도 탈락한다`() {
        val r = KeywordFilter.match("내일 3시 치과 예약 취소됐어", "예약", "취소")
        assertFalse(r.accepted)
        assertTrue(r.reason.contains("취소"))
    }

    @Test
    fun `포함 키워드가 없으면 날짜와 시간이 모두 있는 메시지만 통과한다`() {
        val ok = KeywordFilter.match("내일 오후 3시 치과", "", "")
        assertTrue(ok.accepted)
        assertEquals("", ok.matchedKeyword)

        val noTime = KeywordFilter.match("내일 치과 가자", "", "")
        assertFalse(noTime.accepted)

        val noDate = KeywordFilter.match("오후 3시에 커피", "", "")
        assertFalse(noDate.accepted)
    }

    @Test
    fun `제외 키워드는 포함 키워드가 비어 있어도 먼저 걸러 낸다`() {
        val r = KeywordFilter.match("내일 오후 3시 치과 예약", "", "광고,홍보")
        assertTrue(r.accepted)
        val rejected = KeywordFilter.match("내일 오후 3시 치과 광고", "", "광고,홍보")
        assertFalse(rejected.accepted)
    }

    @Test
    fun `영문 키워드는 대소문자를 가리지 않는다`() {
        val r = KeywordFilter.match("내일 오후 3시 Team Meeting", "meeting", "")
        assertTrue(r.accepted)
        assertEquals("meeting", r.matchedKeyword)
    }

    @Test
    fun `하이픈 구분 키워드`() {
        val r = KeywordFilter.match("내일 오후 3시 병원 정기검진", "치과-예약-병원", "")
        assertTrue(r.accepted)
        assertEquals("병원", r.matchedKeyword)
    }

    @Test
    fun `빈 입력은 빈 목록`() {
        assertEquals(emptyList<String>(), KeywordFilter.parseKeywords(""))
        assertEquals(emptyList<String>(), KeywordFilter.parseKeywords(" , - \n "))
    }
}
