package com.balni.autoplan.shared.workflow

import com.balni.autoplan.shared.calendar.CalendarEventDraft
import com.balni.autoplan.shared.calendar.CalendarMapping
import com.balni.autoplan.shared.dedup.DuplicateGuard
import com.balni.autoplan.shared.filter.KeywordFilter
import com.balni.autoplan.shared.filter.MailNotificationFilter
import com.balni.autoplan.shared.model.AutoPlanTime
import com.balni.autoplan.shared.model.ExistingCalendarEvent
import com.balni.autoplan.shared.model.MessageEnvelope
import com.balni.autoplan.shared.model.ParsedSchedule
import com.balni.autoplan.shared.model.PendingCandidate
import com.balni.autoplan.shared.model.RegisteredSchedule
import com.balni.autoplan.shared.parser.GeminiScheduleSupport
import com.balni.autoplan.shared.parser.KoreanScheduleParser
import com.balni.autoplan.shared.protocol.AutoPlanCodec
import com.balni.autoplan.shared.protocol.ScheduleMessage
import com.balni.autoplan.shared.text.ScheduleTexts
import java.time.LocalDateTime
import java.util.Locale
import java.util.UUID

/** 기기 캘린더 쓰기 — 폰이 `CalendarContract` 로 구현하고, 테스트는 가짜 저장소를 넣는다. */
interface CalendarStore {
    fun findExisting(calendarId: Long, fromMillis: Long, toMillis: Long): List<ExistingCalendarEvent>
    fun insert(draft: CalendarEventDraft): Long?
    fun delete(calendarId: Long, eventId: Long): Boolean
}

/** 안경 SPP 전송 — 보낸 안경 대수(0 = 연결된 안경 없음). */
fun interface GlassesChannel {
    fun send(line: String): Int
}

/** 선택형 Gemini 보강 — 폰이 네트워크로 구현, 실패하면 null. */
fun interface GeminiEnricher {
    fun enrich(text: String, now: LocalDateTime): ParsedSchedule?
}

data class WorkflowConfig(
    val includeKeywords: List<String> = emptyList(),
    val excludeKeywords: List<String> = emptyList(),
    val autoRegister: Boolean = true,
    val calendarId: Long = 0L,
    val calendarName: String = "",
    /** 키워드 알림 ON/OFF — 켜면 포함 키워드가 맞는 알림을 폰·안경으로 알리고, 끄면 날짜+시간 메시지만 일정으로 처리한다. */
    val keywordAlertOn: Boolean = true
)

sealed class ProcessResult {
    data class Ignored(val reason: String, val matchedKeyword: String = "") : ProcessResult()
    data class ParseFailed(val reason: String) : ProcessResult()
    data class DuplicateDetected(
        val existingTitle: String,
        val existingStartMillis: Long,
        val fromCalendar: Boolean = false
    ) : ProcessResult()
    data class PendingConfirmation(val candidate: PendingCandidate) : ProcessResult()
    /** 키워드는 맞았지만 날짜·시간이 없어 일정으로 등록하지 않은 알림 */
    data class KeywordAlert(val alert: com.balni.autoplan.shared.protocol.KeywordAlertMessage) : ProcessResult()
    data class RegisteredNow(
        val schedule: RegisteredSchedule,
        val todayEvents: List<RegisteredSchedule>,
        val glassesSent: Int
    ) : ProcessResult()
    data class RegisterFailed(val reason: String) : ProcessResult()
}

/**
 * 알림/공유/수동 입력 한 건을 처리하는 중심 흐름 —
 * 키워드 필터 → 한국어 파싱(모호하면 선택형 Gemini 보강) → 중복 방지 → 캘린더 매핑·등록
 * → 오늘 등록 목록 갱신 → 블루투스 SPP 패킷 전송 → 실행취소.
 *
 * 안드로이드에 의존하지 않는 순수 Kotlin 이라 `:shared` 단위 테스트에서 끝까지 시뮬레이션할 수 있다.
 */
class AutoPlanWorkflow(
    private var config: WorkflowConfig,
    val history: MutableList<RegisteredSchedule> = ArrayList(),
    val pending: MutableList<PendingCandidate> = ArrayList(),
    val keywordAlerts: MutableList<com.balni.autoplan.shared.protocol.KeywordAlertMessage> = ArrayList(),
    private val calendar: CalendarStore? = null,
    private val glasses: GlassesChannel? = null,
    private val gemini: GeminiEnricher? = null,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() }
) {

    /** 이미 키워드 알림을 보낸 원문 해시 — 같은 알림이 여러 번 올 때 반복 알림을 막는다 */
    private val alertedHashes: MutableSet<String> = HashSet()

    /** v1.2 — 최근 처리한 메일 알림 서명(해시)과 처리 시각. 같은 메일 알림이 잠깐 사이에 다시 오면 한 번만 처리한다. */
    private val recentMailNotices: LinkedHashMap<String, Long> = LinkedHashMap()

    companion object {
        /** 같은 메일 알림을 중복으로 보지 않는 시간 창 (10분) */
        const val MAIL_DEDUPE_WINDOW_MS: Long = 10 * 60_000L
        private const val MAX_RECENT_MAIL_NOTICES: Int = 64
    }

    fun updateConfig(newConfig: WorkflowConfig) {
        config = newConfig
    }

    fun currentConfig(): WorkflowConfig = config

    // ── 알림/공유/수동 입력 처리 ───────────────────────────────────────

    fun onMessage(envelope: MessageEnvelope, now: LocalDateTime): ProcessResult {
        // v1.2 — 메일 알림(네이버 메일 · 지메일)은 광고·프로모션·요약·인증 알림을 먼저 거른다
        val mailCheck = MailNotificationFilter.check(envelope)
        if (!mailCheck.accepted) return ProcessResult.Ignored(mailCheck.reason)
        val text = mailCheck.text
        if (text.isBlank()) return ProcessResult.Ignored("빈 메시지")

        val nowMillis = toMillis(now)

        // v1.2 — 같은 메일 알림이 10분 안에 다시 오면(수신 재알림·요약 갱신) 한 번만 처리한다
        if (mailCheck.isMail) {
            val signature = DuplicateGuard.rawHash(text)
            val seenAt = recentMailNotices[signature]
            if (seenAt != null && nowMillis - seenAt in 0..MAIL_DEDUPE_WINDOW_MS) {
                return ProcessResult.Ignored("최근 처리한 메일 알림과 같은 내용")
            }
            recentMailNotices[signature] = nowMillis
            if (recentMailNotices.size > MAX_RECENT_MAIL_NOTICES) {
                recentMailNotices.entries.minByOrNull { it.value }?.let { recentMailNotices.remove(it.key) }
            }
        }

        // 키워드 알림이 꺼져 있으면 포함 키워드를 쓰지 않고 날짜+시간 메시지만 대상으로 본다.
        // v1.2 — 메일은 예약·마감 계열 키워드(마감·접수·신청·확정·발권 …)도 함께 본다.
        val include = if (config.keywordAlertOn) {
            if (mailCheck.isMail) {
                (config.includeKeywords + MailNotificationFilter.SCHEDULE_KEYWORDS)
                    .distinctBy { it.lowercase(Locale.ROOT) }
            } else {
                config.includeKeywords
            }
        } else emptyList()
        val filter = KeywordFilter.match(text, include, config.excludeKeywords)
        if (!filter.accepted) return ProcessResult.Ignored(filter.reason, filter.matchedKeyword)

        var parsed = KoreanScheduleParser.parse(text, now)
        val enricher = gemini
        if (enricher != null && GeminiScheduleSupport.shouldEnrich(parsed)) {
            val enriched = runCatching { enricher.enrich(text, now) }.getOrNull()
            if (enriched != null) parsed = enriched
        }
        val hash = DuplicateGuard.rawHash(text)

        if (parsed == null) {
            // 키워드는 맞는데 날짜·시간이 없는 알림 → 일정 등록 없이 폰·안경 키워드 알림만
            if (config.keywordAlertOn && filter.matchedKeyword.isNotBlank()) {
                return emitKeywordAlert(envelope, filter.matchedKeyword, text, hash, nowMillis)
            }
            return ProcessResult.ParseFailed("날짜·시간을 찾지 못했습니다")
        }

        findDuplicate(parsed, hash)?.let { return it }

        if (!config.autoRegister) {
            // 같은 후보가 확인 대기 중에 또 들어오면 중복으로 본다
            val pendingDup = pending.firstOrNull { p ->
                p.rawHash == hash || (DuplicateGuard.sameSlot(p.parsed.startMillis(), parsed.startMillis()) &&
                    DuplicateGuard.isSimilarTitle(p.parsed.title, parsed.title))
            }
            if (pendingDup != null) {
                return ProcessResult.DuplicateDetected(pendingDup.parsed.title, pendingDup.parsed.startMillis(), fromCalendar = false)
            }
            val candidate = PendingCandidate(
                id = idGenerator(),
                parsed = parsed,
                matchedKeyword = filter.matchedKeyword,
                sourcePackage = envelope.packageName,
                sourceLabel = envelope.appLabel,
                rawText = text,
                rawHash = hash,
                receivedAtMillis = nowMillis
            )
            pending.add(0, candidate)
            return ProcessResult.PendingConfirmation(candidate)
        }

        return register(
            parsed = parsed,
            matchedKeyword = filter.matchedKeyword,
            sourcePackage = envelope.packageName,
            sourceLabel = envelope.appLabel,
            rawText = text,
            rawHash = hash,
            nowMillis = nowMillis
        )
    }

    /** 「확인 후 등록」 모드에서 사용자가 [등록]을 누른 후보를 실제로 등록한다. */
    fun confirmPending(id: String, now: LocalDateTime): ProcessResult {
        val index = pending.indexOfFirst { it.id == id }
        if (index < 0) return ProcessResult.RegisterFailed("확인 대기 중인 일정이 없습니다")
        val candidate = pending[index]
        findDuplicate(candidate.parsed, candidate.rawHash)?.let {
            pending.removeAt(index)
            return it
        }
        val result = register(
            parsed = candidate.parsed,
            matchedKeyword = candidate.matchedKeyword,
            sourcePackage = candidate.sourcePackage,
            sourceLabel = candidate.sourceLabel,
            rawText = candidate.rawText,
            rawHash = candidate.rawHash,
            nowMillis = toMillis(now)
        )
        if (result is ProcessResult.RegisteredNow) pending.removeAt(index)
        return result
    }

    fun dismissPending(id: String): Boolean = pending.removeAll { it.id == id }

    // ── 키워드 알림 (날짜·시간 없는 키워드 일치) ──────────────────────

    private fun emitKeywordAlert(
        envelope: MessageEnvelope,
        matchedKeyword: String,
        rawText: String,
        rawHash: String,
        nowMillis: Long
    ): ProcessResult {
        if (!alertedHashes.add(rawHash)) {
            return ProcessResult.Ignored("이미 알린 키워드 알림", matchedKeyword)
        }
        val alert = com.balni.autoplan.shared.protocol.KeywordAlertMessage(
            id = idGenerator(),
            matchedKeyword = matchedKeyword,
            title = envelope.title.trim(),
            sourcePackage = envelope.packageName,
            sourceLabel = envelope.appLabel,
            text = rawText.replace('\n', ' ').trim(),
            receivedAtMillis = nowMillis
        )
        keywordAlerts.add(0, alert)
        if (keywordAlerts.size > 30) keywordAlerts.removeAt(keywordAlerts.size - 1)
        runCatching { glasses?.send(AutoPlanCodec.encodeKeywordAlert(alert)) }
        return ProcessResult.KeywordAlert(alert)
    }

    // ── 실행취소(삭제) ────────────────────────────────────────────────

    fun undo(registeredId: String): Boolean {
        val index = history.indexOfFirst { it.id == registeredId }
        if (index < 0) return false
        val target = history[index]
        if (target.undone) return false
        val store = calendar ?: return false
        if (!store.delete(target.calendarId, target.eventId)) return false
        history[index] = target.copy(undone = true)
        return true
    }

    // ── 오늘 등록된 일정 목록 ─────────────────────────────────────────

    /** 오늘(nowMillis 기준) 등록된, 실행취소되지 않은 일정 — 시작 시각 순. */
    fun registeredToday(nowMillis: Long): List<RegisteredSchedule> =
        history.filter { !it.undone && ScheduleTexts.isSameDay(it.registeredAtMillis, nowMillis) }
            .sortedBy { it.startMillis }

    // ── 내부 ─────────────────────────────────────────────────────────

    private fun findDuplicate(parsed: ParsedSchedule, hash: String): ProcessResult.DuplicateDetected? {
        DuplicateGuard.findDuplicate(parsed, hash, history)?.let {
            return ProcessResult.DuplicateDetected(it.title, it.startMillis, fromCalendar = false)
        }
        val store = calendar
        val calId = config.calendarId
        if (store != null && calId > 0L && parsed.startMillis() > 0) {
            val from = parsed.startMillis() - DuplicateGuard.SAME_SLOT_TOLERANCE_MS
            val to = parsed.startMillis() + DuplicateGuard.SAME_SLOT_TOLERANCE_MS
            val existing = runCatching { store.findExisting(calId, from, to) }.getOrDefault(emptyList())
            DuplicateGuard.findDuplicateInCalendar(parsed, hash, existing)?.let {
                return ProcessResult.DuplicateDetected(it.title, it.beginMillis, fromCalendar = true)
            }
        }
        return null
    }

    private fun register(
        parsed: ParsedSchedule,
        matchedKeyword: String,
        sourcePackage: String,
        sourceLabel: String,
        rawText: String,
        rawHash: String,
        nowMillis: Long
    ): ProcessResult {
        val store = calendar
        if (store == null || config.calendarId <= 0L) {
            return ProcessResult.RegisterFailed("대상 캘린더가 없습니다 — 캘린더 권한과 대상 캘린더를 확인해 주세요")
        }
        val draft = CalendarMapping.toDraft(
            calendarId = config.calendarId,
            parsed = parsed,
            matchedKeyword = matchedKeyword,
            sourceLabel = sourceLabel,
            rawText = rawText,
            rawHash = rawHash
        )
        val eventId = runCatching { store.insert(draft) }.getOrNull()
            ?: return ProcessResult.RegisterFailed("캘린더에 일정을 넣지 못했습니다")

        val schedule = RegisteredSchedule(
            id = idGenerator(),
            eventId = eventId,
            calendarId = config.calendarId,
            calendarName = config.calendarName,
            title = parsed.title,
            startMillis = parsed.startMillis(),
            endMillis = parsed.endMillis(),
            location = parsed.location,
            matchedKeyword = matchedKeyword,
            sourcePackage = sourcePackage,
            sourceLabel = sourceLabel,
            rawHash = rawHash,
            rawPreview = rawText.replace('\n', ' ').take(120),
            registeredAtMillis = nowMillis,
            parseSource = parsed.source,
            undone = false
        )
        history.add(0, schedule)
        val todayEvents = registeredToday(nowMillis)

        val json = AutoPlanCodec.encodeSchedule(
            ScheduleMessage(newSchedule = schedule, todayEvents = todayEvents, sentAtMillis = nowMillis)
        )
        val sent = runCatching { glasses?.send(json) ?: 0 }.getOrDefault(0)
        return ProcessResult.RegisteredNow(schedule, todayEvents, sent)
    }

    private fun toMillis(now: LocalDateTime): Long =
        now.atZone(AutoPlanTime.ZONE).toInstant().toEpochMilli()
}
