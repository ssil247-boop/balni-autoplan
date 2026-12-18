package com.balni.autoplan.shared.protocol

import com.balni.autoplan.shared.model.AutoPlanTime
import com.balni.autoplan.shared.model.ParseSource
import com.balni.autoplan.shared.model.ParsedSchedule
import com.balni.autoplan.shared.model.PendingCandidate
import com.balni.autoplan.shared.model.RegisteredSchedule
import com.balni.autoplan.shared.parse.MiniJson
import com.balni.autoplan.shared.parse.asList
import com.balni.autoplan.shared.parse.asMap
import com.balni.autoplan.shared.parse.bool
import com.balni.autoplan.shared.parse.num
import com.balni.autoplan.shared.parse.str
import java.time.Instant

/** 폰 `SharedPreferences` 에 등록 내역·확인 대기 목록을 JSON 문자열로 저장하기 위한 코덱. */
object AutoPlanStateCodec {

    fun encodeHistory(list: List<RegisteredSchedule>): String {
        val sb = StringBuilder(2048)
        sb.append('[')
        list.forEachIndexed { i, s ->
            if (i > 0) sb.append(',')
            AutoPlanCodec.appendScheduleObject(sb, s)
        }
        sb.append(']')
        return sb.toString()
    }

    fun decodeHistory(json: String): List<RegisteredSchedule> {
        if (json.isBlank()) return emptyList()
        val arr = runCatching { MiniJson.parseArray(json) }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { AutoPlanCodec.readScheduleObject(it.asMap()) }
    }

    fun encodePending(list: List<PendingCandidate>): String {
        val sb = StringBuilder(1024)
        sb.append('[')
        list.forEachIndexed { i, p ->
            if (i > 0) sb.append(',')
            val q = { v: String -> MiniJson.quote(v) }
            sb.append('{')
            sb.append(q("id")).append(':').append(q(p.id)).append(',')
            sb.append(q("title")).append(':').append(q(p.parsed.title)).append(',')
            sb.append(q("start")).append(':').append(p.parsed.startMillis()).append(',')
            sb.append(q("end")).append(':').append(p.parsed.endMillis()).append(',')
            sb.append(q("loc")).append(':').append(q(p.parsed.location)).append(',')
            sb.append(q("dateText")).append(':').append(q(p.parsed.dateText)).append(',')
            sb.append(q("timeText")).append(':').append(q(p.parsed.timeText)).append(',')
            sb.append(q("dur")).append(':').append(p.parsed.durationMinutes).append(',')
            sb.append(q("dateInferred")).append(':').append(p.parsed.dateInferred).append(',')
            sb.append(q("conf")).append(':').append(p.parsed.confidence).append(',')
            sb.append(q("parseSrc")).append(':').append(q(p.parsed.source.name)).append(',')
            sb.append(q("kw")).append(':').append(q(p.matchedKeyword)).append(',')
            sb.append(q("srcPkg")).append(':').append(q(p.sourcePackage)).append(',')
            sb.append(q("srcLabel")).append(':').append(q(p.sourceLabel)).append(',')
            sb.append(q("rawText")).append(':').append(q(p.rawText)).append(',')
            sb.append(q("rawHash")).append(':').append(q(p.rawHash)).append(',')
            sb.append(q("receivedAt")).append(':').append(p.receivedAtMillis)
            sb.append('}')
        }
        sb.append(']')
        return sb.toString()
    }

    fun decodePending(json: String): List<PendingCandidate> {
        if (json.isBlank()) return emptyList()
        val arr = runCatching { MiniJson.parseArray(json) }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { node ->
            val m = node.asMap() ?: return@mapNotNull null
            val zone = AutoPlanTime.ZONE
            val startMs = m.num("start").toLong()
            val endMs = m.num("end").toLong()
            if (startMs <= 0L) return@mapNotNull null
            val start = Instant.ofEpochMilli(startMs).atZone(zone).toLocalDateTime()
            val end = if (endMs > startMs) Instant.ofEpochMilli(endMs).atZone(zone).toLocalDateTime() else start.plusHours(1)
            val parsed = ParsedSchedule(
                title = m.str("title").ifBlank { "일정" },
                start = start,
                end = end,
                location = m.str("loc"),
                dateText = m.str("dateText"),
                timeText = m.str("timeText"),
                durationMinutes = m.num("dur").toInt().takeIf { it > 0 } ?: 60,
                dateInferred = m.bool("dateInferred"),
                confidence = m.num("conf").toInt().takeIf { it > 0 } ?: 85,
                source = runCatching { ParseSource.valueOf(m.str("parseSrc")) }.getOrDefault(ParseSource.ON_DEVICE)
            )
            PendingCandidate(
                id = m.str("id"),
                parsed = parsed,
                matchedKeyword = m.str("kw"),
                sourcePackage = m.str("srcPkg"),
                sourceLabel = m.str("srcLabel"),
                rawText = m.str("rawText"),
                rawHash = m.str("rawHash"),
                receivedAtMillis = m.num("receivedAt").toLong()
            )
        }
    }
}
