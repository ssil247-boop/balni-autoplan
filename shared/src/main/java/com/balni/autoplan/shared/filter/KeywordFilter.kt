package com.balni.autoplan.shared.filter

import com.balni.autoplan.shared.parser.KoreanScheduleParser
import java.util.Locale

/**
 * 복수 포함·제외 키워드 필터.
 *
 * · 입력란의 키워드는 `,`(쉼표), `-`(하이픈), 줄바꿈 단위로 나누고 앞뒤 공백을 지운다 —
 *   `Regex("[,\\-\\n]+")`. 빈 칸·중복은 버린다.
 * · 제외 키워드가 하나라도 글에 있으면 무조건 탈락.
 * · 포함 키워드가 있으면 그중 하나 이상이 글에 있어야 통과(대소문자 무시 부분 문자열).
 * · 포함 키워드가 **비어 있으면** 날짜와 시간이 함께 있는 모든 메시지를 대상으로 삼는다.
 */
object KeywordFilter {

    /** 키워드 구분자 — 쉼표·하이픈·줄바꿈 */
    val SPLIT_REGEX: Regex = Regex("[,\\-\\n]+")

    fun parseKeywords(input: String): List<String> =
        input.split(SPLIT_REGEX)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.ROOT) }

    data class Result(
        val accepted: Boolean,
        val matchedKeyword: String,
        val reason: String
    )

    fun match(text: String, includeInput: String, excludeInput: String): Result =
        match(text, parseKeywords(includeInput), parseKeywords(excludeInput))

    fun match(text: String, includeKeywords: List<String>, excludeKeywords: List<String>): Result {
        val lower = text.lowercase(Locale.ROOT)

        for (ex in excludeKeywords) {
            val k = ex.trim()
            if (k.isNotEmpty() && lower.contains(k.lowercase(Locale.ROOT))) {
                return Result(false, "", "제외 키워드: $k")
            }
        }

        if (includeKeywords.isNotEmpty()) {
            val matched = includeKeywords.firstOrNull { k ->
                k.isNotBlank() && lower.contains(k.trim().lowercase(Locale.ROOT))
            }
            return if (matched != null) {
                Result(true, matched.trim(), "포함 키워드: ${matched.trim()}")
            } else {
                Result(false, "", "포함 키워드 없음")
            }
        }

        return if (KoreanScheduleParser.hasDate(text) && KoreanScheduleParser.hasTime(text)) {
            Result(true, "", "포함 키워드 없음 · 날짜+시간 메시지")
        } else {
            Result(false, "", "날짜·시간 없음")
        }
    }
}
