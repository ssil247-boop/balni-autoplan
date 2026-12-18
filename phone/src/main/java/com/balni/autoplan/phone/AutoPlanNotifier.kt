package com.balni.autoplan.phone

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.balni.autoplan.shared.model.RegisteredSchedule
import com.balni.autoplan.shared.protocol.KeywordAlertMessage
import com.balni.autoplan.shared.text.ScheduleTexts

/**
 * 폰 시스템 알림 — 키워드 알림과 일정 등록을 알려 준다.
 * POST_NOTIFICATIONS 권한이 없으면 조용히 건너뛰고, 안경 HUD 알림은 그대로 동작한다.
 */
object AutoPlanNotifier {

    private const val TAG = "AutoPlanNotifier"
    const val CHANNEL_ID = "autoplan_alerts"
    private const val ID_KEYWORD = 201
    private const val ID_REGISTERED = 202

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(CHANNEL_ID, "키워드·일정 알림", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "감시 앱 알림에서 키워드나 일정을 찾으면 알려 줍니다"
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun canNotify(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true

    private fun contentIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun notifyKeywordAlert(context: Context, alert: KeywordAlertMessage) {
        if (!canNotify(context)) return
        try {
            ensureChannel(context)
            val where = alert.sourceLabel.ifBlank { "알림" } + if (alert.title.isNotBlank()) " · ${alert.title}" else ""
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("키워드 알림 · ${alert.matchedKeyword}")
                .setContentText(alert.text.replace('\n', ' ').take(120))
                .setStyle(NotificationCompat.BigTextStyle().bigText("[$where]\n${alert.text}"))
                .setContentIntent(contentIntent(context))
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(ID_KEYWORD, notification)
        } catch (e: Exception) {
            Log.w(TAG, "키워드 알림 표시 실패: ${e.message}")
        }
    }

    fun notifyRegistered(context: Context, schedule: RegisteredSchedule) {
        if (!canNotify(context)) return
        try {
            ensureChannel(context)
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("일정 등록 · ${schedule.title}")
                .setContentText(ScheduleTexts.formatDateTimeRange(schedule.startMillis, schedule.endMillis))
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        buildString {
                            append(ScheduleTexts.formatDateTime(schedule.startMillis))
                            if (schedule.location.isNotBlank()) append("\n장소: ${schedule.location}")
                            if (schedule.matchedKeyword.isNotBlank()) append("\n매칭 키워드: ${schedule.matchedKeyword}")
                            append("\n캘린더: ${schedule.calendarName}")
                        }
                    )
                )
                .setContentIntent(contentIntent(context))
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(ID_REGISTERED, notification)
        } catch (e: Exception) {
            Log.w(TAG, "등록 알림 표시 실패: ${e.message}")
        }
    }
}
