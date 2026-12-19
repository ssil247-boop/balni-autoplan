package com.balni.autoplan.phone

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.balni.autoplan.shared.filter.AppSourceFilter
import com.balni.autoplan.shared.model.MessageEnvelope

/**
 * 카카오톡·삼성 메시지·구글 메시지 등 알림을 읽어 일정 파이프라인에 넘긴다.
 *  · 사용자가 [알림 접근 허용]을 켜야 동작한다 (`BIND_NOTIFICATION_LISTENER_SERVICE`).
 *  · `Prefs.autoMonitorEnabled`(자동 감시)가 켜져 있을 때만 알림을 처리한다 — 상단 `[자동 감시 중지]` 로 끈다.
 *  · 이 앱 자신의 알림과 그룹 요약 알림·진행 중 알림은 건너뛴다.
 */
class AutoPlanNotificationListenerService : NotificationListenerService() {

    companion object {
        private const val TAG = "AutoPlanNotifListener"
    }

    override fun onCreate() {
        super.onCreate()
        AutoPlanRuntime.init(this)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        try {
            Log.i(TAG, "알림 접근 연결됨")
            // 프로세스가 다시 뜬 경우에도 켜 둔 안경 연결이 살아나게 한다
            if (AutoPlanRuntime.prefs.glassesLinkOn && !AutoPlanRuntime.glassesLink.isRunning) {
                GlassesLinkService.start(this)
            }
        } catch (e: Exception) {
            Log.w(TAG, "onListenerConnected 처리 오류: ${e.message}")
        }
    }

    override fun onListenerDisconnected() {
        try {
            super.onListenerDisconnected()
        } catch (e: Exception) {
            Log.w(TAG, "onListenerDisconnected 처리 오류: ${e.message}")
        }
    }

    /**
     * v1.2 — targetSdk 36(Android 15+)에서 시스템이 리스너 정리를 요청하면 예외 없이 안전하게 끝난다.
     */
    override fun onTimeout(startId: Int) {
        Log.w(TAG, "알림 리스너 onTimeout(startId=$startId) — 안전하게 종료")
        try {
            stopSelf()
        } catch (e: Exception) {
            Log.w(TAG, "onTimeout 정리 실패: ${e.message}")
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        try {
            val notification: Notification = sbn.notification ?: return
            // 자동 감시 ON/OFF + 자기 앱·진행 중·그룹 요약 필터
            if (!MonitorPolicy.shouldProcess(
                    autoMonitorEnabled = AutoPlanRuntime.prefs.autoMonitorEnabled,
                    isOwnPackage = sbn.packageName == packageName,
                    isOngoing = sbn.isOngoing,
                    isGroupSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
                )
            ) return
            // 감시할 앱 선택(카카오톡·문자·네이버 캘린더·네이버·전체 앱)에 들어온 알림만 통과
            val selection = AppSourceFilter.parse(AutoPlanRuntime.prefs.watchedApps)
            if (!selection.allows(sbn.packageName)) return

            val extras = notification.extras ?: return
            val title = extras.getCharSequence("android.title")?.toString()?.trim().orEmpty()
            val lines = extras.getCharSequenceArray("android.textLines")
                ?.mapNotNull { it?.toString()?.trim() }
                ?.filter { it.isNotEmpty() }
                ?: emptyList()
            val body = when {
                lines.isNotEmpty() -> lines.joinToString("\n")
                else -> extras.getCharSequence("android.text")?.toString()?.trim().orEmpty()
                    .ifEmpty { extras.getCharSequence("android.bigText")?.toString()?.trim().orEmpty() }
            }
            if (body.isBlank() && title.isBlank()) return

            AutoPlanRuntime.handleIncoming(
                MessageEnvelope(
                    packageName = sbn.packageName,
                    title = title,
                    text = body,
                    postedAtMillis = sbn.postTime
                )
            )
        } catch (e: Exception) {
            Log.w(TAG, "알림 처리 오류: ${e.message}")
        }
    }
}
