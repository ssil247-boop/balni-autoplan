package com.balni.autoplan.shared.parser

import com.balni.autoplan.shared.model.ParseSource
import com.balni.autoplan.shared.model.ParsedSchedule
import com.balni.autoplan.shared.parse.MiniJson
import com.balni.autoplan.shared.parse.asList
import com.balni.autoplan.shared.parse.asMap
import com.balni.autoplan.shared.parse.str
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * 선택형 Gemini 무료 API 보강 — 사용자가 본인의 무료 API 키를 넣었을 때만 쓴다.
 *
 * · 키는 폰의 `SharedPreferences` 에만 저장하며 소스·APK·저장소에 넣지 않는다.
 * · 온디바이스 [KoreanScheduleParser] 가 날짜·시간을 못 잡거나 모호한 문장일 때만 부른다.
 * · 요청 형식·응답 파싱은 순수 Kotlin 으로 여기 두어 JVM 단위 테스트로 검증한다.
 * · 실패(네트워크·한도·형식 오류)하면 호출한 쪽이 온디바이스 결과로 폴백한다.
 */
object GeminiScheduleSupport {

    /** 2026-12 기준 Gemini API 무료 티어가 열린 Flash 계열 (앞의 것부터 시도) */
    val MODELS: List<String> = listOf("gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite")

    const val API_BASE = "https://generativelanguage.googleapis.com/v1beta/models"

    private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun endpoint(model: String): String = "$API_BASE/$model:generateContent"

    /** 온디바이스 결과가 없거나 모호할 때만 Gemini 로 보강한다. */
    fun shouldEnrich(local: ParsedSchedule?): Boolean = local == null || local.isAmbiguous

    fun buildPrompt(text: String, now: LocalDateTime): String = buildString {
        append("너는 한국어 메신저·문자에서 일정을 뽑는 도우미다. ")
        append("지금 시각은 ").append(now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
        append(" (Asia/Seoul)이다. ")
        append("아래 글에 약속·일정이 있으면 JSON 객체 하나만, 없으면 null 만 답하라.\n")
        append("규칙:\n")
        append("- 상대 날짜(오늘·내일·모레·이번주·다음주 요일)는 지금 시각 기준으로 계산한다.\n")
        append("- date 는 YYYY-MM-DD, time 은 24시간제 HH:MM.\n")
        append("- endTime 은 HH:MM(모르면 빈 문자열), durationMinutes 는 숫자(모르면 60).\n")
        append("- title 은 일정을 짧게(예: 치과 예약, 팀 회의), location 은 장소(없으면 빈 문자열).\n")
        append("- 출력 예: {\"title\":\"치과 예약\",\"date\":\"2026-12-19\",\"time\":\"15:00\",\"endTime\":\"16:00\",\"location\":\"강남역\",\"durationMinutes\":60}\n")
        append("- 설명·코드블록 없이 JSON 만 출력한다.\n")
        append("\n글:\n").append(text.trim().take(2000))
    }

    /** Gemini `generateContent` 요청 본문(JSON) */
    fun buildRequestBody(text: String, now: LocalDateTime): String {
        val prompt = buildPrompt(text, now)
        return "{" +
            "\"contents\":[{\"parts\":[{\"text\":" + MiniJson.quote(prompt) + "}]}]," +
            "\"generationConfig\":{\"temperature\":0,\"responseMimeType\":\"application/json\"}" +
            "}"
    }

    /** `candidates[0].content.parts[0].text` 꺼내기 */
    fun extractResponseText(json: String): String? {
        val root = runCatching { MiniJson.parseObject(json) }.getOrNull() ?: return null
        val candidate = root["candidates"].asList().firstOrNull()?.asMap() ?: return null
        val content = candidate["content"].asMap() ?: return null
        val part = content["parts"].asList().firstOrNull()?.asMap() ?: return null
        return part.str("text").takeIf { it.isNotBlank() }
    }

    /** Gemini 응답(JSON)을 [ParsedSchedule] 로 — 형식이 어긋나면 null(폴백). */
    fun parseResponse(json: String, now: LocalDateTime): ParsedSchedule? {
        val text = extractResponseText(json)?.let { stripFences(it) } ?: return null
        val body = extractJsonObject(text) ?: return null
        val map = runCatching { MiniJson.parseObject(body) }.getOrNull() ?: return null
        val date = map.str("date").trim().let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val time = parseTime(map.str("time")) ?: return null
        val start = date.atTime(time)

        val endTime = parseTime(map.str("endTime"))
        val durationRaw = map.str("durationMinutes").toIntOrNull()
        val duration = when {
            durationRaw != null && durationRaw in 1..24 * 60 -> durationRaw
            endTime != null -> {
                val minutes = java.time.temporal.ChronoUnit.MINUTES.between(start, date.atTime(endTime)).toInt()
                if (minutes > 0) minutes else if (minutes < 0) minutes + 24 * 60 else 60
            }
            else -> 60
        }
        var end = start.plusMinutes(duration.toLong())
        if (endTime != null && endTime.isAfter(time)) end = date.atTime(endTime)

        val title = map.str("title").trim().take(40).ifBlank { "일정" }
        val location = map.str("location").trim().take(30)
        return ParsedSchedule(
            title = title,
            start = start,
            end = end,
            location = location,
            dateText = map.str("date").trim(),
            timeText = map.str("time").trim(),
            durationMinutes = duration,
            dateInferred = false,
            confidence = 95,
            source = ParseSource.GEMINI
        )
    }

    private fun parseTime(raw: String): LocalTime? {
        val t = raw.trim()
        if (t.isEmpty()) return null
        return runCatching { LocalTime.parse(t, TIME_FMT) }.getOrNull()
            ?: runCatching { LocalTime.parse(t) }.getOrNull()
    }

    private fun stripFences(text: String): String {
        var s = text.trim()
        if (s.startsWith("```")) {
            s = s.substringAfter('\n', "").trim()
            if (s.endsWith("```")) s = s.removeSuffix("```").trim()
        }
        return s
    }

    private fun extractJsonObject(text: String): String? {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return text.substring(start, end + 1)
    }
}
