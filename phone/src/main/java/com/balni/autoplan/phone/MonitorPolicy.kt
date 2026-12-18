package com.balni.autoplan.phone

/**
 * 자동 감시(알림 수집) ON/OFF 정책 — v1.1.
 *  · `Prefs.autoMonitorEnabled` 가 true 일 때만 `AutoPlanNotificationListenerService` 가 알림을 처리한다.
 *  · 상단 카드의 `[자동 감시 시작]` / `[자동 감시 중지]` 버튼과 현재 상태 표시가 이 값을 보여 준다.
 *  · 자동 감시를 꺼도 직접 입력·공유 시트는 사용자가 직접 보낸 메시지이므로 그대로 처리한다.
 */
object MonitorPolicy {

    /** 기본값 — 설치 직후부터 알림을 감시한다 */
    const val DEFAULT_ENABLED: Boolean = true

    /** 알림 리스너가 이 알림을 처리해야 하는가 (자동 감시 ON · 자기 앱·진행 중·그룹 요약 제외) */
    fun shouldProcess(
        autoMonitorEnabled: Boolean,
        isOwnPackage: Boolean,
        isOngoing: Boolean,
        isGroupSummary: Boolean
    ): Boolean {
        if (!autoMonitorEnabled) return false
        if (isOwnPackage) return false
        if (isOngoing) return false
        if (isGroupSummary) return false
        return true
    }

    fun isRunningText(enabled: Boolean): String =
        if (enabled) "● 자동 감시: 켜짐 — 알림을 읽어 일정·키워드를 찾습니다"
        else "● 자동 감시: 꺼짐 — 알림을 처리하지 않습니다"

    fun buttonText(enabled: Boolean): String =
        if (enabled) "자동 감시 중지" else "자동 감시 시작"

    fun toggleToast(enabled: Boolean): String =
        if (enabled) "자동 감시를 시작했습니다 — 알림을 읽어 일정을 찾습니다"
        else "자동 감시를 중지했습니다 — 알림을 처리하지 않습니다"
}
