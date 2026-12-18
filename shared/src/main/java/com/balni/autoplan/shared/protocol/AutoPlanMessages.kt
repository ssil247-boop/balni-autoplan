package com.balni.autoplan.shared.protocol

import com.balni.autoplan.shared.model.ParseSource
import com.balni.autoplan.shared.model.RegisteredSchedule
import com.balni.autoplan.shared.parse.MiniJson
import com.balni.autoplan.shared.parse.asList
import com.balni.autoplan.shared.parse.asMap
import com.balni.autoplan.shared.parse.bool
import com.balni.autoplan.shared.parse.num
import com.balni.autoplan.shared.parse.str

/**
 * 폰 ↔ 안경 블루투스 SPP(JSON 한 줄, `\n` 구분) 프로토콜. Balni 내비 / Balni 부동산 급매와 같은 구조다.
 *
 * 폰 → 안경
 *  · `schedule` — 방금 등록된 일정 + 오늘 등록된 일정 목록
 *  · `keyword_alert` — 키워드만 맞고 날짜·시간이 없는 알림 (일정 등록 없이 키워드 알림 화면)
 *  · `status`   — 상태 한 줄
 *  · `clear`    — 화면 비우기
 *  · `apk_start` / `apk_chunk` / `apk_end` — 안경 앱 무선 펌업
 * 안경 → 폰
 *  · `hello`, `ack`, `next`
 *  · `version_info` — 안경 앱 버전 보고 (폰이 펌업 여부 판단)
 *  · `apk_result`   — 안경 앱 수신·SHA-256 검증 결과
 */
object Protocol {
    const val TYPE = "t"
    const val ID = "id"
    const val TITLE = "title"
    const val START = "start"
    const val END = "end"
    const val LOCATION = "loc"
    const val KEYWORD = "kw"
    const val SOURCE_PKG = "srcPkg"
    const val SOURCE_LABEL = "srcLabel"
    const val RAW_HASH = "rawHash"
    const val RAW_PREVIEW = "rawPreview"
    const val REGISTERED_AT = "regAt"
    const val EVENT_ID = "evId"
    const val CALENDAR_ID = "calId"
    const val CALENDAR_NAME = "calName"
    const val PARSE_SOURCE = "parseSrc"
    const val UNDONE = "undone"
    const val TODAY = "today"
    const val SENT_AT = "sentAt"
    const val STATUS_TEXT = "text"
    const val COUNT = "n"
    const val MESSAGE = "msg"
    const val RECEIVED_AT = "recvAt"

    // 안경 앱 펌업 · 버전 교환
    const val VERSION = "ver"
    const val VERSION_NAME = "verName"
    const val APK_SIZE = "apkSize"
    const val APK_CHUNKS = "apkN"
    const val APK_INDEX = "apkIdx"
    const val APK_DATA = "data"
    const val APK_SHA = "apkSha"
    const val APK_TARGET = "target"
    const val OK = "ok"

    object MessageType {
        const val SCHEDULE = "schedule"
        const val KEYWORD_ALERT = "keyword_alert"
        const val STATUS = "status"
        const val CLEAR = "clear"
        const val HELLO = "hello"
        const val ACK = "ack"
        const val NEXT = "next"
        const val VERSION_INFO = "version_info"
        const val APK_START = "apk_start"
        const val APK_CHUNK = "apk_chunk"
        const val APK_END = "apk_end"
        const val APK_RESULT = "apk_result"
    }
}

/** 폰 → 안경: 방금 등록된 일정 + 오늘 등록된 일정 목록 */
data class ScheduleMessage(
    val newSchedule: RegisteredSchedule,
    val todayEvents: List<RegisteredSchedule> = emptyList(),
    val sentAtMillis: Long = System.currentTimeMillis()
)

/** 폰 → 안경: 상태 한 줄 */
data class AutoPlanStatus(
    val text: String = "",
    val count: Int = 0,
    val message: String = ""
)

/** 안경 앱이 보고하는 버전 */
data class GlassesVersion(
    val versionCode: Int = 0,
    val versionName: String = ""
)

data class ApkStartInfo(
    val totalSize: Long = 0L,
    val totalChunks: Int = 0,
    val sha256: String = "",
    val versionCode: Int = 0,
    val versionName: String = "",
    val target: String = TARGET_GLASSES
) {
    companion object {
        const val TARGET_GLASSES = "glasses"
    }
}

data class ApkChunkInfo(val index: Int = 0, val data: String = "")

data class ApkResult(val ok: Boolean = false, val message: String = "")

/** 폰 → 안경: 키워드만 맞고 날짜·시간이 없는 알림 — 일정 등록 없이 키워드 알림 화면을 보여 준다. */
data class KeywordAlertMessage(
    val id: String,
    val matchedKeyword: String,
    val title: String = "",
    val sourcePackage: String = "",
    val sourceLabel: String = "",
    val text: String = "",
    val receivedAtMillis: Long = 0L
)

object AutoPlanCodec {

    fun encodeSchedule(message: ScheduleMessage): String {
        val sb = StringBuilder(1024)
        sb.append('{')
        sb.append(q(Protocol.TYPE)).append(':').append(q(Protocol.MessageType.SCHEDULE)).append(',')
        sb.append(q(Protocol.SENT_AT)).append(':').append(message.sentAtMillis).append(',')
        sb.append(q("new")).append(':')
        appendScheduleObject(sb, message.newSchedule)
        sb.append(',').append(q(Protocol.TODAY)).append(":[")
        message.todayEvents.forEachIndexed { i, e ->
            if (i > 0) sb.append(',')
            appendScheduleObject(sb, e)
        }
        sb.append("]}")
        return sb.toString()
    }

    fun decodeSchedule(line: String): ScheduleMessage? {
        val map = runCatching { MiniJson.parseObject(line) }.getOrNull() ?: return null
        if (map.str(Protocol.TYPE) != Protocol.MessageType.SCHEDULE) return null
        val newSchedule = readScheduleObject(map["new"].asMap() ?: return null) ?: return null
        val today = map[Protocol.TODAY].asList().mapNotNull { readScheduleObject(it.asMap()) }
        return ScheduleMessage(
            newSchedule = newSchedule,
            todayEvents = today,
            sentAtMillis = map.num(Protocol.SENT_AT).toLong()
        )
    }

    fun appendScheduleObject(sb: StringBuilder, s: RegisteredSchedule) {
        sb.append('{')
        sb.append(q(Protocol.ID)).append(':').append(q(s.id)).append(',')
        sb.append(q(Protocol.EVENT_ID)).append(':').append(s.eventId).append(',')
        sb.append(q(Protocol.CALENDAR_ID)).append(':').append(s.calendarId).append(',')
        sb.append(q(Protocol.CALENDAR_NAME)).append(':').append(q(s.calendarName)).append(',')
        sb.append(q(Protocol.TITLE)).append(':').append(q(s.title)).append(',')
        sb.append(q(Protocol.START)).append(':').append(s.startMillis).append(',')
        sb.append(q(Protocol.END)).append(':').append(s.endMillis).append(',')
        sb.append(q(Protocol.LOCATION)).append(':').append(q(s.location)).append(',')
        sb.append(q(Protocol.KEYWORD)).append(':').append(q(s.matchedKeyword)).append(',')
        sb.append(q(Protocol.SOURCE_PKG)).append(':').append(q(s.sourcePackage)).append(',')
        sb.append(q(Protocol.SOURCE_LABEL)).append(':').append(q(s.sourceLabel)).append(',')
        sb.append(q(Protocol.RAW_HASH)).append(':').append(q(s.rawHash)).append(',')
        sb.append(q(Protocol.RAW_PREVIEW)).append(':').append(q(s.rawPreview)).append(',')
        sb.append(q(Protocol.REGISTERED_AT)).append(':').append(s.registeredAtMillis).append(',')
        sb.append(q(Protocol.PARSE_SOURCE)).append(':').append(q(s.parseSource.name)).append(',')
        sb.append(q(Protocol.UNDONE)).append(':').append(s.undone)
        sb.append('}')
    }

    fun readScheduleObject(m: Map<String, Any?>?): RegisteredSchedule? {
        if (m == null) return null
        val id = m.str(Protocol.ID)
        val title = m.str(Protocol.TITLE)
        if (id.isEmpty() && title.isEmpty()) return null
        return RegisteredSchedule(
            id = id,
            eventId = m.num(Protocol.EVENT_ID).toLong(),
            calendarId = m.num(Protocol.CALENDAR_ID).toLong(),
            calendarName = m.str(Protocol.CALENDAR_NAME),
            title = title,
            startMillis = m.num(Protocol.START).toLong(),
            endMillis = m.num(Protocol.END).toLong(),
            location = m.str(Protocol.LOCATION),
            matchedKeyword = m.str(Protocol.KEYWORD),
            sourcePackage = m.str(Protocol.SOURCE_PKG),
            sourceLabel = m.str(Protocol.SOURCE_LABEL),
            rawHash = m.str(Protocol.RAW_HASH),
            rawPreview = m.str(Protocol.RAW_PREVIEW),
            registeredAtMillis = m.num(Protocol.REGISTERED_AT).toLong(),
            parseSource = runCatching { ParseSource.valueOf(m.str(Protocol.PARSE_SOURCE)) }.getOrDefault(ParseSource.ON_DEVICE),
            undone = m.bool(Protocol.UNDONE)
        )
    }

    fun encodeStatus(status: AutoPlanStatus): String =
        "{" + q(Protocol.TYPE) + ":" + q(Protocol.MessageType.STATUS) + "," +
            q(Protocol.STATUS_TEXT) + ":" + q(status.text) + "," +
            q(Protocol.COUNT) + ":" + status.count + "," +
            q(Protocol.MESSAGE) + ":" + q(status.message) + "}"

    fun decodeStatus(line: String): AutoPlanStatus? {
        val map = runCatching { MiniJson.parseObject(line) }.getOrNull() ?: return null
        if (map.str(Protocol.TYPE) != Protocol.MessageType.STATUS) return null
        return AutoPlanStatus(
            text = map.str(Protocol.STATUS_TEXT),
            count = map.num(Protocol.COUNT).toInt(),
            message = map.str(Protocol.MESSAGE)
        )
    }

    fun encodeClear(): String = "{" + q(Protocol.TYPE) + ":" + q(Protocol.MessageType.CLEAR) + "}"

    fun encodeKeywordAlert(alert: KeywordAlertMessage): String =
        "{" + q(Protocol.TYPE) + ":" + q(Protocol.MessageType.KEYWORD_ALERT) + "," +
            q(Protocol.ID) + ":" + q(alert.id) + "," +
            q(Protocol.KEYWORD) + ":" + q(alert.matchedKeyword) + "," +
            q(Protocol.TITLE) + ":" + q(alert.title) + "," +
            q(Protocol.SOURCE_PKG) + ":" + q(alert.sourcePackage) + "," +
            q(Protocol.SOURCE_LABEL) + ":" + q(alert.sourceLabel) + "," +
            q(Protocol.STATUS_TEXT) + ":" + q(alert.text) + "," +
            q(Protocol.RECEIVED_AT) + ":" + alert.receivedAtMillis + "}"

    fun decodeKeywordAlert(line: String): KeywordAlertMessage? {
        val map = runCatching { MiniJson.parseObject(line) }.getOrNull() ?: return null
        if (map.str(Protocol.TYPE) != Protocol.MessageType.KEYWORD_ALERT) return null
        return KeywordAlertMessage(
            id = map.str(Protocol.ID),
            matchedKeyword = map.str(Protocol.KEYWORD),
            title = map.str(Protocol.TITLE),
            sourcePackage = map.str(Protocol.SOURCE_PKG),
            sourceLabel = map.str(Protocol.SOURCE_LABEL),
            text = map.str(Protocol.STATUS_TEXT),
            receivedAtMillis = map.num(Protocol.RECEIVED_AT).toLong()
        )
    }

    fun encodeHello(): String = "{" + q(Protocol.TYPE) + ":" + q(Protocol.MessageType.HELLO) + "}"

    fun encodeNext(): String = "{" + q(Protocol.TYPE) + ":" + q(Protocol.MessageType.NEXT) + "}"

    fun encodeAck(id: String): String =
        "{" + q(Protocol.TYPE) + ":" + q(Protocol.MessageType.ACK) + "," + q(Protocol.ID) + ":" + q(id) + "}"

    fun encodeVersionInfo(version: GlassesVersion): String =
        "{" + q(Protocol.TYPE) + ":" + q(Protocol.MessageType.VERSION_INFO) + "," +
            q(Protocol.VERSION) + ":" + version.versionCode + "," +
            q(Protocol.VERSION_NAME) + ":" + q(version.versionName) + "}"

    fun decodeVersionInfo(line: String): GlassesVersion? {
        val map = runCatching { MiniJson.parseObject(line) }.getOrNull() ?: return null
        if (map.str(Protocol.TYPE) != Protocol.MessageType.VERSION_INFO) return null
        return GlassesVersion(
            versionCode = map.num(Protocol.VERSION).toInt(),
            versionName = map.str(Protocol.VERSION_NAME)
        )
    }

    fun encodeApkStart(info: ApkStartInfo): String =
        "{" + q(Protocol.TYPE) + ":" + q(Protocol.MessageType.APK_START) + "," +
            q(Protocol.APK_SIZE) + ":" + info.totalSize + "," +
            q(Protocol.APK_CHUNKS) + ":" + info.totalChunks + "," +
            q(Protocol.APK_SHA) + ":" + q(info.sha256) + "," +
            q(Protocol.VERSION) + ":" + info.versionCode + "," +
            q(Protocol.VERSION_NAME) + ":" + q(info.versionName) + "," +
            q(Protocol.APK_TARGET) + ":" + q(info.target) + "}"

    fun decodeApkStart(line: String): ApkStartInfo? {
        val map = runCatching { MiniJson.parseObject(line) }.getOrNull() ?: return null
        if (map.str(Protocol.TYPE) != Protocol.MessageType.APK_START) return null
        return ApkStartInfo(
            totalSize = map.num(Protocol.APK_SIZE).toLong(),
            totalChunks = map.num(Protocol.APK_CHUNKS).toInt(),
            sha256 = map.str(Protocol.APK_SHA),
            versionCode = map.num(Protocol.VERSION).toInt(),
            versionName = map.str(Protocol.VERSION_NAME),
            target = map.str(Protocol.APK_TARGET).ifBlank { ApkStartInfo.TARGET_GLASSES }
        )
    }

    fun encodeApkChunk(index: Int, base64: String): String =
        "{" + q(Protocol.TYPE) + ":" + q(Protocol.MessageType.APK_CHUNK) + "," +
            q(Protocol.APK_INDEX) + ":" + index + "," +
            q(Protocol.APK_DATA) + ":" + q(base64) + "}"

    fun encodeApkChunk(info: ApkChunkInfo): String = encodeApkChunk(info.index, info.data)

    fun decodeApkChunk(line: String): ApkChunkInfo? {
        val map = runCatching { MiniJson.parseObject(line) }.getOrNull() ?: return null
        if (map.str(Protocol.TYPE) != Protocol.MessageType.APK_CHUNK) return null
        return ApkChunkInfo(
            index = map.num(Protocol.APK_INDEX).toInt(),
            data = map.str(Protocol.APK_DATA)
        )
    }

    fun encodeApkEnd(): String = "{" + q(Protocol.TYPE) + ":" + q(Protocol.MessageType.APK_END) + "}"

    fun encodeApkResult(result: ApkResult): String =
        "{" + q(Protocol.TYPE) + ":" + q(Protocol.MessageType.APK_RESULT) + "," +
            q(Protocol.OK) + ":" + result.ok + "," +
            q(Protocol.MESSAGE) + ":" + q(result.message) + "}"

    fun decodeApkResult(line: String): ApkResult? {
        val map = runCatching { MiniJson.parseObject(line) }.getOrNull() ?: return null
        if (map.str(Protocol.TYPE) != Protocol.MessageType.APK_RESULT) return null
        return ApkResult(ok = map.bool(Protocol.OK), message = map.str(Protocol.MESSAGE))
    }

    /** 수신 메시지 종류만 빠르게 */
    fun typeOf(line: String): String =
        Regex("\\\"t\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"").find(line)?.groupValues?.get(1).orEmpty()

    private fun q(value: String): String = MiniJson.quote(value)
}
