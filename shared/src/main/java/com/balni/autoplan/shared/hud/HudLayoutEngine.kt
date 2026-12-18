package com.balni.autoplan.shared.hud

import com.balni.autoplan.shared.model.RegisteredSchedule
import com.balni.autoplan.shared.protocol.KeywordAlertMessage
import com.balni.autoplan.shared.protocol.ScheduleMessage
import com.balni.autoplan.shared.text.ScheduleTexts

/**
 * 로키드 안경 HUD 레이아웃 엔진 — 480×640 세로 화면, 검정 바탕에 녹색 단색(`#00FF66` 계열 3단계).
 *
 * 좌표 계산을 안드로이드 밖(`:shared`)에 두어
 *  · 안경 기기의 [HudView] 가 그대로 그리는 값과
 *  · 미리보기 이미지 렌더러가 쓰는 값
 * 이 같아지게 한다. [HudOverlapChecker] 로 글자 사각형 겹침 0건을 단위 테스트에서 확인한다.
 *
 * 화면 구성(요약)
 *  · 상태줄(y=60) — 안경 연결 상태 · 오늘 등록 건수 (안경 OS 상단 바 회피)
 *  · [새 일정 등록] — 일시 · 제목 · 매칭 키워드 · 장소 · 캘린더
 *  · ─ 구분선 ─
 *  · 오늘 등록된 일정 (N) — 시간·제목 목록
 *  · 바닥 안내줄
 */
enum class HudShade(val argb: Int) {
    BRIGHT(0xFF00FF66.toInt()),
    NORMAL(0xFF00CC52.toInt()),
    DIM(0xFF007A33.toInt());
}

enum class HudAlign { LEFT, CENTER, RIGHT }

data class HudText(
    val text: String,
    val x: Float,
    val baseline: Float,
    val sizePx: Float,
    val align: HudAlign = HudAlign.LEFT,
    val bold: Boolean = false,
    val shade: HudShade = HudShade.NORMAL,
    val maxWidth: Float = 0f
) {
    val estimatedWidth: Float get() = HudLayoutEngine.estimateWidth(text, sizePx)
    val left: Float
        get() = when (align) {
            HudAlign.LEFT -> x
            HudAlign.CENTER -> x - estimatedWidth / 2f
            HudAlign.RIGHT -> x - estimatedWidth
        }
    val right: Float get() = left + estimatedWidth
    val top: Float get() = baseline - sizePx * 0.82f
    val bottom: Float get() = baseline + sizePx * 0.24f
}

data class HudRule(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val shade: HudShade = HudShade.DIM,
    val strokeWidth: Float = 1f
)

data class HudBox(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val shade: HudShade = HudShade.NORMAL,
    val strokeWidth: Float = 1.5f
)

data class HudFrame(
    val width: Int,
    val height: Int,
    val topMargin: Float,
    val texts: List<HudText>,
    val rules: List<HudRule> = emptyList(),
    val boxes: List<HudBox> = emptyList(),
    val detailMode: Boolean = false,
    val background: Int = 0xFF000000.toInt()
) {
    fun lines(): List<String> = texts.map { it.text }
}

/** HUD 글자 겹침·화면 이탈 검사 — 테스트와 빌드 검증에서 "겹침 0건"을 확인한다. */
object HudOverlapChecker {

    data class Finding(val kind: String, val a: String, val b: String = "")

    fun check(frame: HudFrame): List<Finding> {
        val out = ArrayList<Finding>()
        val texts = frame.texts

        for (t in texts) {
            if (t.left < -0.5f || t.right > frame.width + 0.5f) {
                out.add(Finding("가로 이탈", t.text, "left=${t.left} right=${t.right} width=${frame.width}"))
            }
            if (t.top < -0.5f || t.bottom > frame.height + 0.5f) {
                out.add(Finding("세로 이탈", t.text, "top=${t.top} bottom=${t.bottom} height=${frame.height}"))
            }
            if (t.baseline > frame.topMargin + 1f && t.top < frame.topMargin - 0.5f) {
                out.add(Finding("상단 바 침범", t.text, "top=${t.top} margin=${frame.topMargin}"))
            }
            if (t.sizePx <= 8f || t.sizePx >= 64f) {
                out.add(Finding("글자 크기 이상", t.text, "size=${t.sizePx}"))
            }
            if (t.maxWidth > 0f && t.estimatedWidth > t.maxWidth + 2f) {
                out.add(Finding("폭 초과", t.text, "w=${t.estimatedWidth} max=${t.maxWidth}"))
            }
        }

        for (i in texts.indices) {
            for (j in i + 1 until texts.size) {
                val a = texts[i]
                val b = texts[j]
                val overlapX = a.left < b.right - 0.5f && b.left < a.right - 0.5f
                val overlapY = a.top < b.bottom - 0.5f && b.top < a.bottom - 0.5f
                if (overlapX && overlapY) {
                    out.add(Finding("글자 겹침", a.text, b.text))
                }
            }
        }

        // 구분선이 글자 사각형을 가로지르지 않아야 한다
        for (r in frame.rules) {
            if (r.y1 == r.y2) {
                for (t in texts) {
                    val crossesY = r.y1 > t.top + 1f && r.y1 < t.bottom - 1f
                    val overlapX = r.x1 < t.right - 0.5f && r.x2 > t.left + 0.5f
                    if (crossesY && overlapX) {
                        out.add(Finding("구분선·글자 겹침", t.text, "rule y=${r.y1}"))
                    }
                }
            }
        }

        for (b in frame.boxes) {
            if (b.x < 0f || b.y < frame.topMargin || b.x + b.w > frame.width + 0.5f || b.y + b.h > frame.height + 0.5f) {
                out.add(Finding("박스 이탈", "box", "$b"))
            }
        }
        return out
    }

    fun hasOverlap(frame: HudFrame): Boolean = check(frame).isNotEmpty()
}

object HudLayoutEngine {

    /** 안경 OS 상단 상태 바와 겹치지 않게 내린 상태줄 기준선 */
    const val STATUS_BASELINE = 60f

    /** 상태줄 아래 내용 시작 기준선 여유 */
    const val CONTENT_TOP = 76f

    const val BASE_WIDTH = 480f
    const val BASE_HEIGHT = 640f

    /** 글자 폭 근사 — monospace(한글 1em, 숫자/영문 0.58em, 공백 0.33em) */
    fun estimateWidth(text: String, sizePx: Float): Float {
        var w = 0f
        for (c in text) {
            w += when {
                c == ' ' -> 0.33f
                c.code in 0x2E80..0xD7AF -> 1.0f
                c in '0'..'9' -> 0.6f
                c.isUpperCase() -> 0.66f
                c in "ilj|!'.,:;·()[]…" -> 0.4f
                else -> 0.56f
            }
        }
        return w * sizePx
    }

    /** 한 줄에 자를 필요 없이 들어가는 글자 크기 (넘치면 말줄임 대신 글자를 줄인다) */
    fun fitSize(text: String, maxWidth: Float, preferred: Float, minimum: Float = 11f): Float {
        if (text.isBlank() || maxWidth <= 0f) return preferred
        var size = preferred
        while (size > minimum && estimateWidth(text, size) > maxWidth) size -= 0.5f
        return size
    }

    /** 폭에 맞춰 줄바꿈 — 마지막 줄은 남은 글자를 말줄임으로 붙인다 */
    fun wrap(text: String, maxWidth: Float, sizePx: Float, maxLines: Int = 2): List<String> {
        if (text.isBlank()) return emptyList()
        val out = ArrayList<String>()
        var rest = text.trim()
        while (rest.isNotEmpty() && out.size < maxLines) {
            if (estimateWidth(rest, sizePx) <= maxWidth) {
                out.add(rest)
                return out
            }
            var cut = rest.length
            while (cut > 1 && estimateWidth(rest.substring(0, cut), sizePx) > maxWidth) cut--
            val slice = rest.substring(0, cut)
            val space = slice.lastIndexOf(' ')
            val take = if (space > cut / 2) space else cut
            var line = rest.substring(0, take).trimEnd()
            val last = out.size == maxLines - 1
            if (last && rest.length > take) {
                var shortened = rest
                while (shortened.isNotEmpty() && estimateWidth("$shortened…", sizePx) > maxWidth) {
                    shortened = shortened.dropLast(1)
                }
                line = "$shortened…"
                out.add(line)
                return out
            }
            out.add(line)
            rest = rest.substring(take).trimStart()
        }
        return out
    }

    /** 한 글자씩 줄여 폭 안에 맞춘다 — fitSize 최소 크기에서도 넘칠 때만 사용 */
    fun truncateToWidth(text: String, maxWidth: Float, sizePx: Float): String {
        if (estimateWidth(text, sizePx) <= maxWidth) return text
        var s = text
        while (s.length > 1 && estimateWidth("$s…", sizePx) > maxWidth) s = s.dropLast(1)
        return "$s…"
    }

    /** 목록 한 줄 문구 — `12.18 (금) 15:00  치과 예약` */
    fun todayListLine(event: RegisteredSchedule): String =
        "${ScheduleTexts.formatShortDate(event.startMillis)} ${ScheduleTexts.formatTime(event.startMillis)}  ${event.title}"

    fun build(
        message: ScheduleMessage?,
        btConnected: Boolean = true,
        detail: Boolean = false,
        width: Int = 480,
        height: Int = 640,
        keywordAlert: KeywordAlertMessage? = null
    ): HudFrame {
        val scale = minOf(width / BASE_WIDTH, height / BASE_HEIGHT).coerceIn(0.75f, 1.6f)
        val margin = 14f * scale
        val contentW = width - margin * 2f
        val texts = ArrayList<HudText>()
        val rules = ArrayList<HudRule>()
        val boxes = ArrayList<HudBox>()

        val footerSize = 13f * scale
        val footerBaseline = height - 12f * scale
        val footerRuleY = footerBaseline - footerSize * 2.1f
        val bottomLimit = footerRuleY - 4f * scale

        // ── 상태줄 (y=60) ────────────────────────────────────────────
        val leftStatus = if (btConnected) "안경 연결됨" else "안경 연결 대기"
        texts.add(
            HudText(
                text = leftStatus,
                x = margin,
                baseline = STATUS_BASELINE,
                sizePx = 15f * scale,
                shade = if (btConnected) HudShade.NORMAL else HudShade.DIM,
                maxWidth = contentW * 0.46f
            )
        )
        val rightStatus = when {
            message != null -> "오늘 ${message.todayEvents.size}건"
            keywordAlert != null -> "키워드 알림"
            else -> "오늘 0건"
        }
        texts.add(
            HudText(
                text = rightStatus,
                x = width - margin,
                baseline = STATUS_BASELINE,
                sizePx = 15f * scale,
                align = HudAlign.RIGHT,
                shade = HudShade.DIM,
                maxWidth = contentW * 0.46f
            )
        )
        rules.add(HudRule(margin, STATUS_BASELINE + 8f * scale, width - margin, STATUS_BASELINE + 8f * scale, HudShade.DIM))

        var cy = CONTENT_TOP

        fun put(
            text: String,
            size: Float,
            shade: HudShade = HudShade.NORMAL,
            bold: Boolean = false,
            align: HudAlign = HudAlign.LEFT,
            advance: Float? = null,
            limit: Float = bottomLimit
        ): Boolean {
            if (text.isBlank()) return false
            val baseline = cy + size
            if (baseline + size * 0.24f > limit) return false
            texts.add(
                HudText(
                    text = text,
                    x = when (align) {
                        HudAlign.LEFT -> margin
                        HudAlign.CENTER -> width / 2f
                        HudAlign.RIGHT -> width - margin
                    },
                    baseline = baseline,
                    sizePx = size,
                    align = align,
                    bold = bold,
                    shade = shade,
                    maxWidth = contentW
                )
            )
            cy += (advance ?: (size * 1.28f))
            return true
        }

        /** 한 줄에 맞추되 넘치면 크기를 줄이고, 그래도 넘치면 줄바꿈(2줄까지) */
        fun putFit(
            text: String,
            preferred: Float,
            minimum: Float = 11f * scale,
            shade: HudShade = HudShade.NORMAL,
            bold: Boolean = false,
            advance: Float? = null
        ) {
            if (text.isBlank()) return
            val size = fitSize(text, contentW, preferred, minimum)
            if (estimateWidth(text, size) <= contentW + 0.5f) {
                put(text, size, shade, bold, advance = advance)
            } else {
                for (line in wrap(text, contentW, minimum, 2)) {
                    put(line, minimum, shade, bold, advance = minimum * 1.25f)
                }
            }
        }

        fun divider() {
            cy += 4f * scale
            rules.add(HudRule(margin, cy, width - margin, cy, HudShade.DIM))
            cy += 8f * scale
        }

        fun putFooter(text: String) {
            rules.add(HudRule(margin, footerRuleY, width - margin, footerRuleY, HudShade.DIM))
            texts.add(
                HudText(
                    text = text,
                    x = margin,
                    baseline = footerBaseline,
                    sizePx = footerSize,
                    shade = HudShade.DIM,
                    maxWidth = contentW
                )
            )
        }

        // ── 키워드 알림 화면 (날짜·시간 없이 키워드만 맞은 알림) ───────
        if (message == null && keywordAlert != null) {
            put("[키워드 알림]", 22f * scale, HudShade.BRIGHT, bold = true, advance = 26f * scale)
            putFit(
                "매칭 키워드: ${keywordAlert.matchedKeyword}",
                22f * scale, 12f * scale, HudShade.BRIGHT, bold = true, advance = 26f * scale
            )
            val sourceLine = buildString {
                append("출처: ").append(keywordAlert.sourceLabel.ifBlank { "알림" })
                if (keywordAlert.title.isNotBlank()) append(" · ").append(keywordAlert.title)
            }
            putFit(sourceLine, 16f * scale, 10f * scale, HudShade.NORMAL, advance = 20f * scale)
            divider()
            put("알림 내용", 15f * scale, HudShade.DIM, bold = true, advance = 18f * scale)
            val bodySize = 18f * scale
            val lineAdvance = bodySize * 1.28f
            val reserved = 13f * scale * 1.28f + 6f * scale
            val available = bottomLimit - cy - reserved
            val maxLines = if (available <= 0f) 1 else (available / lineAdvance).toInt().coerceIn(1, 14)
            for (line in wrap(keywordAlert.text.ifBlank { "(내용 없음)" }, contentW, bodySize, maxLines)) {
                put(line, bodySize, HudShade.NORMAL, advance = lineAdvance)
            }
            cy += 2f * scale
            putFit("날짜·시간이 없어 일정으로 등록하지 않았습니다", 13f * scale, 10f * scale, HudShade.DIM, advance = 16f * scale)
            putFooter("탭: 다음   두번: 종료")
            return HudFrame(width, height, STATUS_BASELINE, texts, rules, boxes, detail, 0)
        }

        // ── 대기 화면 ────────────────────────────────────────────────
        if (message == null) {
            put("[일정 대기]", 24f * scale, HudShade.BRIGHT, bold = true)
            cy += 4f * scale
            put("카톡·문자에서 일정을 찾으면", 19f * scale)
            put("이 화면에 바로 알려 드립니다", 19f * scale)
            cy += 6f * scale
            put("오늘 등록된 일정이 없습니다", 15f * scale, HudShade.DIM)
            putFooter("탭: 다음 일정   길게: 상세   두번: 종료")
            return HudFrame(width, height, STATUS_BASELINE, texts, rules, boxes, detail, 0)
        }

        val newSchedule = message.newSchedule
        val todayList = message.todayEvents

        if (!detail) {
            // ── 방금 등록된 일정 ──────────────────────────────────────
            put("[새 일정 등록]", 22f * scale, HudShade.BRIGHT, bold = true, advance = 26f * scale)

            val dateTime = ScheduleTexts.formatDateTimeRange(newSchedule.startMillis, newSchedule.endMillis)
            putFit(dateTime, 20f * scale, 12f * scale, HudShade.BRIGHT, bold = true, advance = 23f * scale)

            for (line in wrap(newSchedule.title.ifBlank { "일정" }, contentW, 27f * scale, 2)) {
                put(line, 27f * scale, HudShade.BRIGHT, bold = true, advance = 31f * scale)
            }

            putFit(
                ScheduleTexts.keywordLine(newSchedule.matchedKeyword),
                17f * scale, 11f * scale, HudShade.NORMAL,
                advance = 20f * scale
            )
            putFit(
                ScheduleTexts.locationLine(newSchedule.location),
                17f * scale, 11f * scale, HudShade.NORMAL,
                advance = 20f * scale
            )
            if (newSchedule.calendarName.isNotBlank()) {
                putFit(
                    "캘린더: ${newSchedule.calendarName}",
                    14f * scale, 10f * scale, HudShade.DIM,
                    advance = 17f * scale
                )
            }

            divider()

            // ── 오늘 등록된 일정 목록 ──────────────────────────────────
            put("오늘 등록된 일정 (${todayList.size})", 16f * scale, HudShade.DIM, bold = true, advance = 19f * scale)

            val listSize = 16f * scale
            val lineAdvance = listSize * 1.32f
            val available = bottomLimit - cy
            val fitCount = if (available <= 0f) 0 else ((available + (lineAdvance - listSize * 1.24f)) / lineAdvance).toInt().coerceAtLeast(0)

            if (todayList.isEmpty()) {
                put("(없음)", listSize, HudShade.DIM)
            } else if (todayList.size <= fitCount) {
                for (event in todayList) {
                    val isNew = event.id == newSchedule.id
                    val text = truncateToWidth(todayListLine(event), contentW, listSize)
                    put(text, listSize, if (isNew) HudShade.BRIGHT else HudShade.NORMAL, bold = isNew, advance = lineAdvance)
                }
            } else {
                // 자리가 모자라면 「외 N건」 한 줄을 남기고, 새 일정은 목록 안에도 반드시 보이게 한다
                val show = (fitCount - 1).coerceAtLeast(0)
                var picked = todayList.take(show).toMutableList()
                if (show > 0 && picked.none { it.id == newSchedule.id }) picked[show - 1] = newSchedule
                for (event in picked) {
                    val isNew = event.id == newSchedule.id
                    val text = truncateToWidth(todayListLine(event), contentW, listSize)
                    put(text, listSize, if (isNew) HudShade.BRIGHT else HudShade.NORMAL, bold = isNew, advance = lineAdvance)
                }
                val hidden = todayList.size - picked.size
                if (hidden > 0) {
                    put("외 ${hidden}건", listSize, HudShade.DIM, advance = lineAdvance)
                }
            }

            putFooter("탭: 다음 일정   길게: 상세   두번: 종료")
        } else {
            // ── 상세 화면 ────────────────────────────────────────────
            put("[등록 일정 상세]", 22f * scale, HudShade.BRIGHT, bold = true, advance = 26f * scale)
            putFit(
                ScheduleTexts.formatDateTimeRange(newSchedule.startMillis, newSchedule.endMillis),
                19f * scale, 12f * scale, HudShade.BRIGHT, bold = true, advance = 22f * scale
            )
            for (line in wrap(newSchedule.title.ifBlank { "일정" }, contentW, 26f * scale, 2)) {
                put(line, 26f * scale, HudShade.BRIGHT, bold = true, advance = 30f * scale)
            }
            divider()
            putFit(ScheduleTexts.keywordLine(newSchedule.matchedKeyword), 16f * scale, 11f * scale, HudShade.NORMAL, advance = 20f * scale)
            putFit(ScheduleTexts.locationLine(newSchedule.location), 16f * scale, 11f * scale, HudShade.NORMAL, advance = 20f * scale)
            if (newSchedule.calendarName.isNotBlank()) {
                putFit("캘린더: ${newSchedule.calendarName}", 15f * scale, 10f * scale, HudShade.NORMAL, advance = 19f * scale)
            }
            if (newSchedule.sourceLabel.isNotBlank()) {
                putFit("출처: ${newSchedule.sourceLabel}", 15f * scale, 10f * scale, HudShade.NORMAL, advance = 19f * scale)
            }
            putFit("등록: ${ScheduleTexts.formatDateTime(newSchedule.registeredAtMillis)}", 14f * scale, 10f * scale, HudShade.DIM, advance = 18f * scale)
            if (newSchedule.rawPreview.isNotBlank()) {
                divider()
                put("원문", 14f * scale, HudShade.DIM, advance = 17f * scale)
                for (line in wrap(newSchedule.rawPreview, contentW, 14f * scale, 5)) {
                    put(line, 14f * scale, HudShade.NORMAL, advance = 17f * scale)
                }
            }
            putFooter("길게: 요약으로   탭: 다음   두번: 종료")
        }

        return HudFrame(width, height, STATUS_BASELINE, texts, rules, boxes, detail, 0)
    }
}
