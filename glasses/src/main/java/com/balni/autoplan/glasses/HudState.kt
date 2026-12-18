package com.balni.autoplan.glasses

import com.balni.autoplan.shared.protocol.AutoPlanStatus
import com.balni.autoplan.shared.protocol.KeywordAlertMessage
import com.balni.autoplan.shared.protocol.ScheduleMessage

/**
 * 안경 HUD 상태 — 폰이 보낸 마지막 `schedule` 메시지(방금 등록된 일정 + 오늘 등록된 일정 목록)
 * 또는 `keyword_alert` 메시지(날짜·시간 없이 키워드만 맞은 알림).
 * 길게 누르면 상세 화면, 한 번 탭하면 폰에 다시 보내 달라고 요청(`next`), 두 번 탭하면 종료.
 */
data class HudState(
    val message: ScheduleMessage? = null,
    val keywordAlert: KeywordAlertMessage? = null,
    val status: AutoPlanStatus = AutoPlanStatus(),
    val btConnected: Boolean = false,
    val detail: Boolean = false,
    val batteryLevel: Int = -1,
    val closingMessage: String = "",
    val notice: String = ""
) {
    val newSchedule get() = message?.newSchedule

    fun withSchedule(message: ScheduleMessage): HudState =
        copy(message = message, keywordAlert = null, detail = false, notice = "")

    fun withKeywordAlert(alert: KeywordAlertMessage): HudState =
        copy(message = null, keywordAlert = alert, detail = false, notice = "")

    fun withStatus(status: AutoPlanStatus): HudState = copy(status = status)

    fun toggleDetail(): HudState = if (message == null) this else copy(detail = !detail)

    fun withNotice(text: String): HudState = copy(notice = text)

    /** 폰의 `clear` — 화면을 대기 상태로 돌린다 */
    fun cleared(): HudState = copy(message = null, keywordAlert = null, detail = false, closingMessage = "", notice = "")
}
