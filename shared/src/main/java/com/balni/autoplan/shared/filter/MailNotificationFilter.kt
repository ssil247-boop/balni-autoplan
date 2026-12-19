package com.balni.autoplan.shared.filter

import com.balni.autoplan.shared.model.MessageEnvelope
import java.util.Locale

/**
 * 메일 알림(네이버 메일 · 지메일) 필터 — v1.2.
 *
 * 알림 리스너가 받은 메일 앱 알림(제목 = 보낸사람/앱 이름, 본문 = 제목·미리보기)을
 * 일정 파이프라인에 넣기 전에 거른다.
 *  · **광고 · 프로모션** — `[광고]`, 쿠폰, 할인, 특가, 세일, 무료배송, 포인트 적립, 뉴스레터, 수신거부 …
 *    같은 마케팅 표시가 있으면 일정으로 보지 않는다.
 *  · **요약 · 보안 · 인증 알림** — `새 메일 3통`, `메일이 도착했습니다`, 인증번호, 로그인 시도, 비밀번호 재설정 …
 *    처럼 일정 내용이 없는 알림은 건너뛴다.
 *  · **예약 · 마감 키워드** — 메일 본문에서 `예약 · 마감 · 접수 · 신청 · 확정 · 발권 · 체크인 …` 를 찾는다.
 *    이 키워드는 사용자의 포함 키워드와 함께 메일 알림에만 적용된다(예: 기본 키워드에 없는 `마감` 도 메일에서는 잡는다).
 *  · 중복 알림은 [com.balni.autoplan.shared.dedup.DuplicateGuard] 와 함께 워크플로가 최근 메일 서명으로 막는다.
 */
object MailNotificationFilter {

    /** 네이버 메일 앱 패키지 */
    const val NAVER_MAIL_PACKAGE: String = AppSourceFilter.MAIL_NAVER

    /** 지메일 앱 패키지 */
    const val GMAIL_PACKAGE: String = AppSourceFilter.MAIL_GMAIL

    /** 메일에서 일정 후보로 보는 예약 · 마감 계열 키워드 (우선순위 순서) */
    val SCHEDULE_KEYWORDS: List<String> = listOf(
        "예약", "마감", "접수", "신청", "확정", "발권", "체크인", "방문", "내방", "예매",
        "출발", "도착", "티켓", "공연", "납부", "결제일", "만료", "반납"
    )

    /** 광고 · 프로모션 표시 — 하나라도 있으면 메일 일정으로 보지 않는다 */
    val PROMO_MARKERS: List<String> = listOf(
        "[광고]", "(광고)", "광고 메일", "광고입니다", "프로모션", "쿠폰", "특가", "세일",
        "최저가", "무료배송", "포인트 적립", "뉴스레터", "웹진",
        "신상품", "신제품", "출시 기념", "오픈 기념", "선착순", "경품", "앱 설치",
        "수신거부", "수신 거부", "unsubscribe", "구독취소",
        "할인코드", "프로모션 코드", "오늘의 특가", "타임세일"
    )

    /**
     * 확정된 예약만 알리는 메일에서도 흔히 보이는 약한 광고 표현 —
     * `예약 확정 · 예약번호 · 발권 · 체크인` 같은 확정 신호가 함께 있으면 광고로 보지 않는다.
     */
    val PROMO_SOFT_MARKERS: List<String> = listOf(
        "할인", "적립금", "리워드", "이벤트 안내", "혜택 안내", "마케팅", "설문", "구독 취소", "메일링", "브랜드 소식"
    )

    /** 예약이 확정된 진짜 메일임을 알려 주는 표시 */
    val CONFIRM_MARKERS: List<String> = listOf(
        "예약 확정", "예약확정", "예약 완료", "예약완료", "예약번호", "예약 번호", "발권", "체크인", "결제 완료", "결제완료", "승인"
    )

    /** 일정 내용이 없는 요약 · 보안 · 인증 알림 표시 */
    val NOISE_MARKERS: List<String> = listOf(
        "메일이 도착", "새 메일", "새로운 메일", "메일함", "받은편지함", "동기화", "남은 용량",
        "용량이 부족", "로그인 시도", "비정상 로그인", "인증번호", "인증 번호", "인증코드", "인증 코드",
        "verification code", "비밀번호 재설정", "비밀번호를 재설정", "2단계 인증", "보안 알림",
        "새 기기에서 로그인", "임시 비밀번호", "계정보호"
    )

    /** 알림 본문에서 걷어 낼 군더더기 줄 */
    private val FRAMING_LINES: List<String> = listOf(
        "네이버 메일", "네이버메일", "지메일", "gmail", "메일", "자세히 보기", "알림", "받은 메일"
    )

    data class MailCheck(
        val isMail: Boolean,
        val accepted: Boolean,
        val reason: String = "",
        /** 파싱·키워드 필터에 넣을 정리된 글 (메일이 아니면 원문 그대로) */
        val text: String = "",
        /** 메일에서 찾은 예약 · 마감 계열 키워드 — 없으면 빈 문자열 */
        val scheduleKeyword: String = ""
    )

    fun isMailPackage(packageName: String): Boolean = AppSourceFilter.isMailPackage(packageName)

    /** 메일 알림 한 건을 검사한다. 메일이 아니면 그대로 통과시킨다. */
    fun check(envelope: MessageEnvelope): MailCheck {
        if (!isMailPackage(envelope.packageName)) {
            return MailCheck(isMail = false, accepted = true, text = envelope.fullText)
        }
        return check(envelope.title, envelope.text)
    }

    fun check(title: String, body: String): MailCheck {
        val rawTitle = title.trim()
        val rawBody = body.trim()
        val combined = listOf(rawTitle, rawBody).filter { it.isNotEmpty() }.joinToString("\n")
        if (combined.isBlank()) {
            return MailCheck(isMail = true, accepted = false, reason = "빈 메일 알림")
        }
        val cleaned = clean(rawTitle, rawBody)
        if (cleaned.isBlank()) {
            return MailCheck(isMail = true, accepted = false, reason = "메일 요약 알림")
        }
        if (isPromotional(rawTitle, rawBody)) {
            return MailCheck(isMail = true, accepted = false, reason = "메일 광고·프로모션")
        }
        if (isNoise(rawTitle, rawBody)) {
            return MailCheck(isMail = true, accepted = false, reason = "메일 요약·인증·보안 알림")
        }
        return MailCheck(
            isMail = true,
            accepted = true,
            text = cleaned,
            scheduleKeyword = scheduleKeyword(cleaned)
        )
    }

    /** 광고 · 프로모션 메일인가 */
    fun isPromotional(title: String, body: String): Boolean {
        if (PROMO_MARKERS.any { containsMarker(title, body, it) }) return true
        val confirmed = CONFIRM_MARKERS.any { containsMarker(title, body, it) }
        if (!confirmed && PROMO_SOFT_MARKERS.any { containsMarker(title, body, it) }) return true
        // 제목이 통째로 "광고" 인 경우
        val t = title.trim().trim('[', ']', '(', ')', ' ', '-', ':').lowercase(Locale.ROOT)
        return t == "광고" || t == "ad" || t == "promo"
    }

    /** 일정 내용이 없는 요약 · 인증 · 보안 알림인가 */
    fun isNoise(title: String, body: String): Boolean {
        if (NOISE_MARKERS.any { containsMarker(title, body, it) }) return true
        // 본문 없이 앱 이름뿐인 알림 (예: 제목 "네이버 메일", 본문 "")
        val t = title.trim().lowercase(Locale.ROOT)
        val generic = setOf("네이버 메일", "네이버메일", "지메일", "gmail", "mail")
        if (body.isBlank() && t in generic) return true
        return false
    }

    /** 메일에서 예약 · 마감 계열 키워드 찾기 (없으면 빈 문자열) */
    fun scheduleKeyword(text: String): String {
        val lower = text.lowercase(Locale.ROOT)
        return SCHEDULE_KEYWORDS.firstOrNull { lower.contains(it) } ?: ""
    }

    /**
     * 알림 틀(앱 이름 줄·"새 메일이 도착했습니다"·"자세히 보기" 등)을 걷어 내고 파싱할 글을 만든다.
     * 제목이 "네이버 메일" 같은 앱 이름이면 빼고, 보낸사람·메일 제목처럼 내용이 있는 제목은 남긴다.
     */
    fun clean(title: String, body: String): String {
        val out = ArrayList<String>()
        val genericTitles = setOf("네이버 메일", "네이버메일", "지메일", "gmail", "mail")
        val t = title.trim()
        if (t.isNotEmpty() && t.lowercase(Locale.ROOT) !in genericTitles) out.add(t)
        for (rawLine in body.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val lower = line.lowercase(Locale.ROOT)
            if (lower in FRAMING_LINES) continue
            if (Regex("""^(새 (메일|편지)|새로운 메일)\s*\d*\s*통?(이|가)?\s*(도착|있습니다|왔).*$""").matches(lower)) continue
            if (lower.startsWith("자세히 보기") || lower.startsWith("메일 열기")) continue
            out.add(line)
        }
        return out.joinToString("\n").trim()
    }

    private fun containsMarker(title: String, body: String, marker: String): Boolean {
        val m = marker.lowercase(Locale.ROOT)
        // 한글은 부분 문자열로, ASCII 약어(unsubscribe 등)는 단어 경계 없이 소문자 포함으로 본다
        return title.lowercase(Locale.ROOT).contains(m) || body.lowercase(Locale.ROOT).contains(m)
    }

    private fun normalize(text: String): String = text.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()
}
