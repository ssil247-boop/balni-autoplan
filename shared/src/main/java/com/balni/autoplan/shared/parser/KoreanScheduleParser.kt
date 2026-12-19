package com.balni.autoplan.shared.parser

import com.balni.autoplan.shared.model.ParseSource
import com.balni.autoplan.shared.model.ParsedSchedule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * 무료 온디바이스 한국어 일정 추출기.
 *
 * 외부 API·키 없이 폰 안에서 카톡·문자·공유 글을 읽어 아래를 뽑는다.
 *  · 날짜: 오늘/내일/모레/글피, 이번주·다음주·차주 요일, 주말, `M/D`, `M월 D일`(연도 포함), `YYYY년 M월 D일`
 *  · 시간: `오전/오후/아침/점심/저녁/밤/새벽/낮 N시(M분)`, `N시 반`, `HH:mm`, `N시~M시` 범위
 *  · 소요시간: `2시간`, `1시간 30분`, `두 시간`, `30분` (없으면 1시간)
 *  · 장소: `@장소`, `장소: 장소`, `…에서`
 *  · 제목: 날짜·시간·장소를 지운 나머지에서 인사말·끝맺음 말투를 걷어 낸 것
 *
 * 파서는 `now` 를 인자로 받는 순수 함수라 단위 테스트에서 날짜를 고정해 검증한다.
 */
object KoreanScheduleParser {

    private const val TIME_MARKERS = "오전|오후|아침|점심|저녁|밤|새벽|낮"
    private const val WEEKDAY_CHARS = "월화수목금토일"

    private val DATE_MD = Regex(
        """(?:(\d{4})\s*년\s*)?(\d{1,2})\s*월\s*(\d{1,2})\s*일(?:\s*\(\s*[월화수목금토일]요?일?\s*\))?"""
    )
    private val DATE_SLASH = Regex(
        """(?<![\d/])(\d{1,2})\s*/\s*(\d{1,2})(?![\d/])(?:\s*\(\s*[월화수목금토일]요?일?\s*\))?"""
    )
    /** v1.2 — 메일에서 흔한 `2026.12.22` · `2026-12-22` · `2026. 12. 22. (화)` 형식 (4자리 연도 필수) */
    private val DATE_YMD_DOT = Regex(
        """(?<!\d)(\d{4})\s*[.\-]\s*(\d{1,2})\s*[.\-]\s*(\d{1,2})(?!\d)(?:\s*\(?\s*[월화수목금토일]요?일?\s*\)?)?"""
    )
    private val WEEKDAY_REL = Regex("""(이번\s*주|이번주|다음\s*주|다음주|차주)?\s*([월화수목금토일])\s*요일""")
    private val WEEKEND_REL = Regex("""(이번\s*주\s*주말|이번\s*주말|다음\s*주\s*주말|다음\s*주말|주말)""")
    private val DATE_REL = Regex("""(오늘|내일|모레|글피)""")

    private val KO_TIME = Regex("""($TIME_MARKERS)?\s*(\d{1,2})\s*시(?!간)(?:\s*(\d{1,2})\s*분|\s*(반))?""")
    private val COLON_TIME = Regex("""($TIME_MARKERS)?\s*(\d{1,2})\s*:\s*(\d{2})(?!\d)""")
    private val RANGE_CONNECTOR = Regex("""^\s*(부터|에서|~|-|–|—|부터\s*~?)\s*$""")
    private val DURATION = Regex(
        """(?:(\d+)\s*시간(?:\s*(\d+)\s*분)?|(한|두|세|네|다섯)\s*시간(?:\s*반)?|(\d+)\s*분(?:\s*(?:정도|동안|소요))?)"""
    )

    private val AT_LOCATION = Regex("""@\s*([^\n,;]{1,40})""")
    private val LABEL_LOCATION = Regex("""(?:장소|위치)\s*[:：]\s*([^\n,;]{1,40})""")
    private val ESEO_LOCATION = Regex("""([가-힣A-Za-z0-9]{1,15})\s*에서""")

    private val LOCATION_STOPWORDS = setOf(
        "회의", "약속", "모임", "수업", "이야기", "얘기", "여기", "거기", "저기",
        "우리", "시간", "때", "그것", "이것", "저것", "사람", "친구", "가족", "일정"
    )
    private val PLACE_SUFFIXES = listOf(
        "역", "병원", "카페", "식당", "학교", "회사", "공원", "백화점", "마트", "극장",
        "영화관", "은행", "공항", "터미널", "호텔", "대학교", "학원", "의원", "약국",
        "센터", "집", "가게", "술집", "주점", "관", "원", "점", "층", "동", "리"
    )
    private val LOCATION_TAIL_WORDS = setOf("출구", "입구", "앞", "근처", "쪽", "층", "호", "번")

    private val LEADING_FILLERS = listOf(
        "안녕하세요", "안녕", "하이", "ㅎㅇ", "오케이", "오케이요", "네", "예", "확인", "참고",
        "공지", "알림"
    )
    private val EDGE_WORD_FILLERS = setOf(
        "부터", "까지", "에", "에서", "쯤", "경", "정도", "좀", "꼭", "제발", "잊지마", "잊지마세요"
    )
    private val TRAILING_TOKEN_FILLERS = setOf(
        "있어요", "있습니다", "있어", "있음", "있대요", "있대", "해요", "합니다", "해", "함", "임",
        "예정", "예정입니다", "예정이에요", "예정이야", "예정임",
        "부탁해요", "부탁해", "부탁드려요", "부탁드립니다", "와줘", "와주세요", "해줘", "해주세요",
        "갑시다", "합시다", "입니다", "이에요", "이야", "이다", "요", "다", "까", "죠", "용",
        "만나요", "만나", "봐요", "보자", "하자", "가자", "모여요", "모여", "와요", "놀러와"
    )

    private data class DateHit(
        val date: LocalDate,
        val start: Int,
        val end: Int,
        val raw: String,
        val priority: Int
    )

    private data class TimeHit(
        /** 오전/오후를 반영해 0~23 으로 푼 시각 */
        val hour: Int,
        val minute: Int,
        /** 표기에 적힌 그대로의 시(時) — 범위 뒤쪽이 앞쪽의 오전/오후를 물려받을 때 쓴다 */
        val rawHour: Int,
        val start: Int,
        val end: Int,
        val raw: String,
        val marker: String?,
        val isColon: Boolean
    )

    // ── 공개 API ──────────────────────────────────────────────────────

    fun parse(text: String, now: LocalDateTime): ParsedSchedule? {
        val normalized = normalize(text)
        if (normalized.isBlank()) return null

        val dateHit = findDateHits(normalized, now.toLocalDate()).minWithOrNull(
            compareByDescending<DateHit> { it.priority }.thenBy { it.start }
        )
        val timeHits = findTimeHits(normalized)
        if (timeHits.isEmpty()) return null

        val first = timeHits.first()
        val startTime = LocalTime.of(first.hour, first.minute)

        // 날짜 — 없으면 오늘(이미 지난 시각이면 내일)로 추정
        val today = now.toLocalDate()
        val dateInferred = dateHit == null
        val date: LocalDate = dateHit?.date ?: run {
            val candidate = today.atTime(startTime)
            if (candidate.isAfter(now)) today else today.plusDays(1)
        }

        val start = date.atTime(startTime)
        var end: LocalDateTime? = null
        var rangeConnector: IntRange? = null

        // 두 번째 시각 + 범위 연결어(부터·~·-)가 있으면 종료 시각
        val second = timeHits.getOrNull(1)
        if (second != null) {
            val between = normalized.substring(first.end, second.start)
            if (RANGE_CONNECTOR.matches(between)) {
                val endMinute = second.minute
                var endHour: Int
                if (second.marker != null || first.isColon || second.isColon) {
                    endHour = second.hour
                } else {
                    val inherited = if (first.marker != null) {
                        applyMarker(first.marker, second.rawHour, false)
                    } else {
                        applyMarker(null, second.rawHour, false)
                    }
                    endHour = when {
                        first.hour >= 12 && second.rawHour <= 12 && inherited <= first.hour -> {
                            // 밤 11시~1시 → 다음 날 새벽 1시
                            second.rawHour % 24
                        }
                        first.marker in setOf("오전", "아침", "새벽") && inherited <= first.hour && second.rawHour in 1..12 -> {
                            // 오전 11시~1시 → 오후 1시
                            if (second.rawHour == 12) 12 else second.rawHour + 12
                        }
                        else -> inherited
                    }
                }
                val endTime = LocalTime.of(endHour % 24, endMinute)
                var endDate = date
                if (endTime <= startTime) endDate = endDate.plusDays(1)
                end = endDate.atTime(endTime)
                rangeConnector = first.start until second.end
            }
        }

        // 범위가 없으면 소요시간(2시간·1시간 30분·30분)으로 종료 시각
        val timeSpans = timeHits.map { it.start until it.end }
        val durationMasked = maskSpans(normalized, timeSpans)
        val durationMatch = if (end == null) DURATION.find(durationMasked) else null
        val durationHit = durationMatch?.let { parseDuration(it) }
        val durationMinutes: Int = when {
            end != null -> {
                val minutes = ChronoUnit.MINUTES.between(start, end).toInt()
                if (minutes > 0) minutes else 60
            }
            durationHit != null -> durationHit
            else -> 60
        }
        if (end == null) end = start.plusMinutes(durationMinutes.toLong())
        if (!end.isAfter(start)) end = start.plusMinutes(60)

        // 날짜·시간·(있으면)범위를 지워 제목·장소를 뽑는다
        val maskList = ArrayList<IntRange>()
        dateHit?.let { maskList.add(it.start until it.end) }
        maskList.addAll(timeSpans)
        rangeConnector?.let { maskList.add(it) }
        durationMatch?.let { maskList.add(it.range) }
        val masked = maskSpans(normalized, maskList)

        // 장소
        val (location, locationSpan) = extractLocation(masked)
        val afterLocation = if (locationSpan != null) maskSpans(masked, listOf(locationSpan)) else masked

        // 제목 — 시간(또는 날짜)이 있는 줄을 우선 사용한다 (알림 제목 "방 이름" 줄이 섞이지 않게)
        val anchor = first.start
        val titleSource = pickTitleLine(afterLocation, anchor, dateHit?.start)
        val title = cleanTitle(titleSource, normalized)

        // 신뢰도
        var confidence = 85
        if (!first.isColon && first.marker == null) confidence -= 5
        if (dateInferred) confidence -= 12
        if (title.isBlank()) confidence -= 10
        confidence = confidence.coerceIn(40, 95)

        return ParsedSchedule(
            title = title.ifBlank { "일정" },
            start = start,
            end = end,
            location = location,
            dateText = dateHit?.raw ?: "",
            timeText = first.raw.trim(),
            durationMinutes = durationMinutes,
            dateInferred = dateInferred,
            confidence = confidence,
            source = ParseSource.ON_DEVICE
        )
    }

    /** 날짜 토큰이 있는가 — 포함 키워드가 비었을 때 "날짜+시간" 조건의 날짜 쪽. */
    fun hasDate(text: String): Boolean {
        val t = normalize(text)
        if (t.isBlank()) return false
        return findDateHits(t, LocalDate.now()).isNotEmpty()
    }

    /** 시각 토큰이 있는가 — 포함 키워드가 비었을 때 "날짜+시간" 조건의 시간 쪽. */
    fun hasTime(text: String): Boolean = findTimeHits(normalize(text)).isNotEmpty()

    fun hasDateAndTime(text: String): Boolean = hasDate(text) && hasTime(text)

    // ── 날짜 ─────────────────────────────────────────────────────────

    private fun findDateHits(text: String, today: LocalDate): List<DateHit> {
        val hits = ArrayList<DateHit>()

        for (m in DATE_MD.findAll(text)) {
            val yearGroup = m.groups[1]?.value
            val month = m.groups[2]?.value?.toIntOrNull() ?: continue
            val day = m.groups[3]?.value?.toIntOrNull() ?: continue
            val date = runCatching {
                if (yearGroup != null) {
                    LocalDate.of(yearGroup.toInt(), month, day)
                } else {
                    var d = LocalDate.of(today.year, month, day)
                    if (d.isBefore(today)) d = d.plusYears(1)
                    d
                }
            }.getOrNull() ?: continue
            hits.add(DateHit(date, m.range.first, m.range.last + 1, m.value.trim(), 5))
        }

        for (m in DATE_YMD_DOT.findAll(text)) {
            val year = m.groups[1]?.value?.toIntOrNull() ?: continue
            val month = m.groups[2]?.value?.toIntOrNull() ?: continue
            val day = m.groups[3]?.value?.toIntOrNull() ?: continue
            if (month !in 1..12 || day !in 1..31) continue
            val date = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: continue
            hits.add(DateHit(date, m.range.first, m.range.last + 1, m.value.trim(), 6))
        }

        for (m in DATE_SLASH.findAll(text)) {
            val month = m.groups[1]?.value?.toIntOrNull() ?: continue
            val day = m.groups[2]?.value?.toIntOrNull() ?: continue
            if (month !in 1..12 || day !in 1..31) continue
            val date = runCatching {
                var d = LocalDate.of(today.year, month, day)
                if (d.isBefore(today)) d = d.plusYears(1)
                d
            }.getOrNull() ?: continue
            hits.add(DateHit(date, m.range.first, m.range.last + 1, m.value.trim(), 4))
        }

        for (m in WEEKDAY_REL.findAll(text)) {
            val rel = m.groups[1]?.value?.replace(" ", "") ?: ""
            val ch = m.groups[2]?.value ?: continue
            val targetIdx = WEEKDAY_CHARS.indexOf(ch)
            if (targetIdx < 0) continue
            val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
            val date = when {
                rel.startsWith("이번") -> monday.plusDays(targetIdx.toLong())
                rel == "다음주" || rel == "차주" -> monday.plusDays(7L + targetIdx)
                else -> {
                    val todayIdx = today.dayOfWeek.value - 1
                    val delta = (targetIdx - todayIdx + 7) % 7
                    today.plusDays(delta.toLong())
                }
            }
            hits.add(DateHit(date, m.range.first, m.range.last + 1, m.value.trim(), 3))
        }

        for (m in WEEKEND_REL.findAll(text)) {
            val raw = m.value.replace(" ", "")
            val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
            val date = when {
                raw.startsWith("다음") -> monday.plusDays(12) // 다음 주 토요일
                raw.startsWith("이번") -> monday.plusDays(5) // 이번 주 토요일
                else -> {
                    val todayIdx = today.dayOfWeek.value - 1
                    val delta = (5 - todayIdx + 7) % 7
                    today.plusDays(delta.toLong())
                }
            }
            hits.add(DateHit(date, m.range.first, m.range.last + 1, m.value.trim(), 2))
        }

        val relativeOffsets = mapOf("오늘" to 0L, "내일" to 1L, "모레" to 2L, "글피" to 3L)
        for (m in DATE_REL.findAll(text)) {
            val offset = relativeOffsets[m.value] ?: continue
            hits.add(DateHit(today.plusDays(offset), m.range.first, m.range.last + 1, m.value, 1))
        }

        return hits
    }

    // ── 시간 ─────────────────────────────────────────────────────────

    private fun findTimeHits(text: String): List<TimeHit> {
        val hits = ArrayList<TimeHit>()
        for (m in KO_TIME.findAll(text)) {
            val marker = m.groups[1]?.value?.takeIf { it.isNotBlank() }
            val hour = m.groups[2]?.value?.toIntOrNull() ?: continue
            if (hour !in 0..23) continue
            val minuteText = m.groups[3]?.value
            val half = m.groups[4]?.value != null
            val minute = when {
                minuteText != null -> minuteText.toIntOrNull() ?: 0
                half -> 30
                else -> 0
            }
            if (minute !in 0..59) continue
            val resolvedHour = applyMarker(marker, hour, isColon = false)
            hits.add(TimeHit(resolvedHour, minute, hour, m.range.first, m.range.last + 1, m.value.trim(), marker, false))
        }
        for (m in COLON_TIME.findAll(text)) {
            val marker = m.groups[1]?.value?.takeIf { it.isNotBlank() }
            val hour = m.groups[2]?.value?.toIntOrNull() ?: continue
            if (hour !in 0..23) continue
            val minute = m.groups[3]?.value?.toIntOrNull() ?: continue
            if (minute !in 0..59) continue
            val resolvedHour = applyMarker(marker, hour, isColon = true)
            hits.add(TimeHit(resolvedHour, minute, hour, m.range.first, m.range.last + 1, m.value.trim(), marker, true))
        }
        return hits.sortedBy { it.start }
    }

    private fun applyMarker(marker: String?, hour: Int, isColon: Boolean): Int = when (marker) {
        "오전", "아침", "새벽" -> if (hour == 12) 0 else hour
        "오후" -> if (hour < 12) hour + 12 else hour
        "점심", "낮" -> if (hour in 1..11) hour + 12 else hour
        "저녁", "밤" -> when {
            hour in 1..11 -> hour + 12
            hour == 12 -> 0
            else -> hour
        }
        else -> if (isColon) hour else if (hour in 1..6) hour + 12 else hour
    }

    private fun parseDuration(m: MatchResult): Int? {
        val hours = m.groups[1]?.value?.toIntOrNull()
        val minutes = m.groups[2]?.value?.toIntOrNull()
        val koreanHours = m.groups[3]?.value
        val onlyMinutes = m.groups[4]?.value?.toIntOrNull()
        val total = when {
            hours != null -> hours * 60 + (minutes ?: 0) + if (m.value.contains("반")) 30 else 0
            koreanHours != null -> {
                val h = when (koreanHours) { "한" -> 1; "두" -> 2; "세" -> 3; "네" -> 4; "다섯" -> 5; else -> 1 }
                h * 60 + if (m.value.contains("반")) 30 else 0
            }
            onlyMinutes != null -> onlyMinutes
            else -> null
        } ?: return null
        return total.takeIf { it in 1..24 * 60 }
    }

    // ── 장소 ─────────────────────────────────────────────────────────

    private fun extractLocation(masked: String): Pair<String, IntRange?> {
        AT_LOCATION.find(masked)?.let { m ->
            val loc = cleanLocation(m.groupValues[1])
            if (loc.isNotBlank()) return loc to m.range
        }
        LABEL_LOCATION.find(masked)?.let { m ->
            val loc = cleanLocation(m.groupValues[1])
            if (loc.isNotBlank()) return loc to m.range
        }
        for (m in ESEO_LOCATION.findAll(masked)) {
            val token = m.groupValues[1].trim()
            if (token in LOCATION_STOPWORDS || token.length < 1) continue
            if (token.all { it.isDigit() }) continue
            // 「출구·입구·앞」 같은 꼬리말이면 앞 단어까지 붙여 "강남역 3번 출구" 로 만든다
            var loc = token
            if (token in LOCATION_TAIL_WORDS) {
                val prefix = masked.substring(0, m.range.first).trimEnd()
                val before = Regex("""([가-힣A-Za-z0-9]+(?:\s+[가-힣A-Za-z0-9]+)?)$""").find(prefix)?.groupValues?.get(1)
                if (!before.isNullOrBlank()) loc = "$before $token"
            }
            val matchedStart = if (loc == token) m.range.first else masked.lastIndexOf(loc, m.range.first - 1).coerceAtLeast(0)
            return loc to (matchedStart until m.range.last + 1)
        }
        return "" to null
    }

    private fun cleanLocation(raw: String): String {
        var s = raw.trim()
        s = s.replace(Regex("""\s+"""), " ")
        s = s.replace(Regex("""[\s.,;:!?~·]+$"""), "")
        s = s.removeSuffix("에서").trim()
        s = s.removePrefix("에는").removePrefix("은").removePrefix("는").trim()
        if (s.length > 30) s = s.take(30).trim()
        if (s in LOCATION_STOPWORDS) return ""
        return s
    }

    // ── 제목 ─────────────────────────────────────────────────────────

    private fun pickTitleLine(masked: String, timeAnchor: Int, dateAnchor: Int?): String {
        val lines = masked.split('\n')
        var offset = 0
        var timeLine = -1
        var dateLine = -1
        for ((i, line) in lines.withIndex()) {
            val lineEnd = offset + line.length
            if (timeLine < 0 && timeAnchor in offset..lineEnd) timeLine = i
            if (dateLine < 0 && dateAnchor != null && dateAnchor in offset..lineEnd) dateLine = i
            offset = lineEnd + 1
        }
        val idx = when {
            timeLine >= 0 && lines[timeLine].isNotBlank() -> timeLine
            dateLine >= 0 && lines[dateLine].isNotBlank() -> dateLine
            else -> lines.indexOfFirst { it.isNotBlank() }
        }
        if (idx < 0) return masked
        return lines[idx]
    }

    private fun cleanTitle(line: String, original: String): String {
        var s = line.replace(Regex("""\s+"""), " ").trim()
        // 양끝 문장부호
        s = s.replace(Regex("""^[\s\-–—:;,./!?~·"'“”‘’()\[\]{}<>]+"""), "")
        s = s.replace(Regex("""[\s\-–—:;,./!?~·"'“”‘’()\[\]{}<>]+$"""), "")
        // 앞 인사말·안내말
        var changed = true
        while (changed) {
            changed = false
            for (filler in LEADING_FILLERS) {
                val pattern = Regex("""^${Regex.escape(filler)}(?=\s|[,:!~\-]|$)""")
                val replaced = pattern.replaceFirst(s, "").trimStart(' ', ',', ':', '!', '~', '-')
                if (replaced != s) { s = replaced; changed = true }
            }
            val comma = Regex("""^[\s,:!~\-]+""").replaceFirst(s, "")
            if (comma != s) { s = comma; changed = true }
        }
        // 토큰 단위 앞/뒤 군더더기
        var tokens = s.split(' ').filter { it.isNotBlank() }.toMutableList()
        while (tokens.isNotEmpty() && tokens.first() in EDGE_WORD_FILLERS) tokens.removeAt(0)
        while (tokens.isNotEmpty() && tokens.last() in EDGE_WORD_FILLERS) tokens.removeAt(tokens.size - 1)
        while (tokens.isNotEmpty() && tokens.last() in TRAILING_TOKEN_FILLERS) tokens.removeAt(tokens.size - 1)
        s = tokens.joinToString(" ").trim()
        // 앞에 붙은 "에 " 제거 (예: "3시에 회의" → 마스킹 뒤 "에 회의")
        s = s.replace(Regex("""^에\s+"""), "")
        s = s.replace(Regex("""^[\s\-–—:;,./!?~·]+"""), "")
        s = s.replace(Regex("""[\s\-–—:;,./!?~·]+$"""), "")
        s = s.trim()
        if (s.length > 40) s = s.take(39).trimEnd() + "…"
        if (s.isNotBlank()) return s
        return "일정"
    }

    // ── 공통 ─────────────────────────────────────────────────────────

    private fun normalize(text: String): String = text
        .replace('\u00A0', ' ')
        .replace('\u200B', ' ')
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .trim()

    private fun maskSpans(text: String, spans: List<IntRange>): String {
        if (spans.isEmpty()) return text
        val chars = text.toCharArray()
        for (span in spans) {
            val from = span.first.coerceAtLeast(0)
            val to = span.last.coerceAtMost(chars.size - 1)
            if (from > to) continue
            for (i in from..to) {
                if (chars[i] != '\n') chars[i] = ' '
            }
        }
        return String(chars)
    }

    /** 테스트·디버그용 — 제목 후보가 어떤 토큰인지 확인 */
    internal fun hasPlaceSuffix(token: String): Boolean = PLACE_SUFFIXES.any { token.endsWith(it) }

    /** 내부용 — 오늘 요일 인덱스 (월=0) */
    internal fun mondayIndex(day: DayOfWeek): Int = day.value - 1
}
