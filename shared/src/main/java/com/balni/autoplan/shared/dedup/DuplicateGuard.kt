package com.balni.autoplan.shared.dedup

import com.balni.autoplan.shared.model.ExistingCalendarEvent
import com.balni.autoplan.shared.model.ParsedSchedule
import com.balni.autoplan.shared.model.RegisteredSchedule
import java.security.MessageDigest
import java.util.Locale

/**
 * 등록 전 중복 방지.
 *
 * 같은 일정이 두 번 등록되지 않게 두 갈래로 본다.
 *  1. **원문 해시** — 같은 메시지(공백·대소문자만 다른 경우 포함)를 다시 받은 경우
 *  2. **동일 시간대 + 유사 제목** — 다른 문장·다른 앱(카톡 → 문자 공유 등)으로 같은 약속이 오거나,
 *     이미 기기 캘린더에 들어 있는 같은 일정을 다시 읽은 경우
 *
 * 시간대는 시작 시각 차이 5분 이내로 본다(「3시」와 「15:00」처럼 표기만 다른 같은 시각을 포함).
 */
object DuplicateGuard {

    const val SAME_SLOT_TOLERANCE_MS: Long = 5 * 60_000L
    const val TITLE_SIMILARITY_THRESHOLD: Double = 0.60

    /** 공백을 하나로 접고 소문자로 */
    fun normalizeText(text: String): String =
        text.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()

    /** 원문 해시 — SHA-256 앞 32자리 hex */
    fun rawHash(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(normalizeText(text).toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(32)
        for (i in 0 until 16) {
            val v = digest[i].toInt() and 0xFF
            sb.append(HEX[v ushr 4]).append(HEX[v and 0x0F])
        }
        return sb.toString()
    }

    /** 제목 정규화 — 소문자, 글자·숫자만 남김 */
    fun normalizeTitle(title: String): String =
        title.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]"), "")

    /** 제목 유사도 0.0~1.0 — 같은 제목·한쪽이 다른 쪽을 포함·글자 bigram Dice 계수 */
    fun titleSimilarity(a: String, b: String): Double {
        val na = normalizeTitle(a)
        val nb = normalizeTitle(b)
        if (na.isEmpty() || nb.isEmpty()) return 0.0
        if (na == nb) return 1.0
        val shorter = if (na.length <= nb.length) na else nb
        val longer = if (na.length <= nb.length) nb else na
        if (shorter.length >= 2 && longer.contains(shorter)) return 0.9

        val bigramsA = bigrams(na)
        val bigramsB = bigrams(nb)
        if (bigramsA.isEmpty() || bigramsB.isEmpty()) return 0.0
        var overlap = 0
        val pool = bigramsB.toMutableList()
        for (g in bigramsA) {
            val idx = pool.indexOf(g)
            if (idx >= 0) {
                overlap++
                pool.removeAt(idx)
            }
        }
        return 2.0 * overlap / (bigramsA.size + bigramsB.size)
    }

    fun isSimilarTitle(a: String, b: String): Boolean =
        titleSimilarity(a, b) >= TITLE_SIMILARITY_THRESHOLD

    fun sameSlot(aMillis: Long, bMillis: Long): Boolean =
        Math.abs(aMillis - bMillis) <= SAME_SLOT_TOLERANCE_MS

    /**
     * 이미 등록한 내역(실행취소된 것은 제외)과 비교해 중복이면 그 항목을 돌려준다.
     */
    fun findDuplicate(
        candidate: ParsedSchedule,
        rawHash: String,
        existing: List<RegisteredSchedule>
    ): RegisteredSchedule? {
        val start = candidate.startMillis()
        return existing.firstOrNull { e ->
            if (e.undone) return@firstOrNull false
            if (rawHash.isNotBlank() && e.rawHash == rawHash) return@firstOrNull true
            sameSlot(e.startMillis, start) && isSimilarTitle(e.title, candidate.title)
        }
    }

    /**
     * 기기 캘린더에 이미 들어 있는 일정(다른 앱에서 만든 것 포함)과 비교.
     * 우리가 쓴 설명 태그(`autoplan:<해시>`)가 있거나, 같은 시간대에 유사 제목이면 중복.
     */
    fun findDuplicateInCalendar(
        candidate: ParsedSchedule,
        rawHash: String,
        events: List<ExistingCalendarEvent>
    ): ExistingCalendarEvent? {
        val start = candidate.startMillis()
        return events.firstOrNull { ev ->
            if (rawHash.isNotBlank() && ev.description.contains("autoplan:$rawHash")) return@firstOrNull true
            sameSlot(ev.beginMillis, start) && isSimilarTitle(ev.title, candidate.title)
        }
    }

    private fun bigrams(s: String): List<String> {
        if (s.length < 2) return listOf(s)
        return (0 until s.length - 1).map { s.substring(it, it + 2) }
    }

    private val HEX = "0123456789abcdef".toCharArray()
}
