package com.balni.autoplan.shared

import com.balni.autoplan.shared.model.ParseSource
import com.balni.autoplan.shared.parser.GeminiScheduleSupport
import com.balni.autoplan.shared.parser.KoreanScheduleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class GeminiScheduleSupportTest {

    private val now = LocalDateTime.of(2026, 12, 18, 11, 10)

    @Test
    fun `모델 주소와 요청 본문`() {
        assertTrue(GeminiScheduleSupport.MODELS.isNotEmpty())
        val model = GeminiScheduleSupport.MODELS.first()
        assertTrue(GeminiScheduleSupport.endpoint(model).contains("/models/$model:generateContent"))
        assertTrue(GeminiScheduleSupport.endpoint(model).startsWith("https://generativelanguage.googleapis.com/"))

        val body = GeminiScheduleSupport.buildRequestBody("어머니 생신 다음 주쯤?", now)
        assertTrue(body.contains("\"responseMimeType\":\"application/json\""))
        assertTrue(body.contains("\"temperature\":0"))
        assertTrue(body.contains("2026-12-18 11:10"))
        assertTrue(body.contains("어머니 생신"))
        assertTrue(body.contains("Asia/Seoul"))
    }

    @Test
    fun `정상 응답을 ParsedSchedule 로 읽는다`() {
        val response = """
            {"candidates":[{"content":{"parts":[{"text":"{\"title\":\"치과 예약\",\"date\":\"2026-12-19\",\"time\":\"15:00\",\"endTime\":\"16:30\",\"location\":\"강남역\",\"durationMinutes\":90}"}]}}]}
        """.trimIndent()
        val p = GeminiScheduleSupport.parseResponse(response, now)
        assertNotNull(p)
        assertEquals("치과 예약", p!!.title)
        assertEquals(LocalDateTime.of(2026, 12, 19, 15, 0), p.start)
        assertEquals(LocalDateTime.of(2026, 12, 19, 16, 30), p.end)
        assertEquals("강남역", p.location)
        assertEquals(ParseSource.GEMINI, p.source)
        assertEquals(95, p.confidence)
        assertFalse(p.isAmbiguous)
    }

    @Test
    fun `코드 블록으로 감싼 응답도 읽는다`() {
        val response = """
            {"candidates":[{"content":{"parts":[{"text":"```json\n{\"title\":\"팀 회의\",\"date\":\"2026-12-22\",\"time\":\"09:00\",\"endTime\":\"\",\"location\":\"\",\"durationMinutes\":60}\n```"}]}}]}
        """.trimIndent()
        val p = GeminiScheduleSupport.parseResponse(response, now)
        assertNotNull(p)
        assertEquals("팀 회의", p!!.title)
        assertEquals(LocalDateTime.of(2026, 12, 22, 9, 0), p.start)
        assertEquals(LocalDateTime.of(2026, 12, 22, 10, 0), p.end)
    }

    @Test
    fun `일정이 없다는 응답이나 깨진 응답은 null`() {
        val none = """{"candidates":[{"content":{"parts":[{"text":"null"}]}}]}"""
        assertNull(GeminiScheduleSupport.parseResponse(none, now))
        assertNull(GeminiScheduleSupport.parseResponse("not json", now))
        assertNull(GeminiScheduleSupport.parseResponse("{}", now))
        assertNull(GeminiScheduleSupport.parseResponse("""{"candidates":[{"content":{"parts":[{"text":"{\"title\":\"x\"}"}]}}]}""", now))
        assertNull(GeminiScheduleSupport.parseResponse("""{"error":{"message":"quota"}}""", now))
    }

    @Test
    fun `온디바이스 결과가 모호할 때만 보강한다`() {
        val explicit = KoreanScheduleParser.parse("내일 오후 3시 치과 예약", now)!!
        val ambiguous = KoreanScheduleParser.parse("3시에 치과", now)!!
        assertFalse(GeminiScheduleSupport.shouldEnrich(explicit))
        assertTrue(GeminiScheduleSupport.shouldEnrich(ambiguous))
        assertTrue(GeminiScheduleSupport.shouldEnrich(null))
    }
}
