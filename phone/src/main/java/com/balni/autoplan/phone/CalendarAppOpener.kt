package com.balni.autoplan.phone

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.util.Log

/**
 * `[캘린더 열기]` 버튼의 대상 앱 고르기 규칙.
 *  · `com.nhn.android.calendar`(네이버 캘린더 앱)이 설치되어 있으면 우선 네이버 캘린더 앱으로 연다.
 *  · 없으면 기본 캘린더 앱(`CalendarContract.CONTENT_URI`)으로 연다.
 *
 * 네이버 캘린더는 서버 API·공식 연동이 없으므로 **설치된 앱의 실행 화면을 여는 것만** 한다.
 * 네이버 서버에 직접 요청하거나 크롤링하지 않는다.
 */
object CalendarOpenPolicy {
    const val NAVER_CALENDAR_PACKAGE = "com.nhn.android.calendar"

    enum class Target { NAVER_CALENDAR, DEFAULT_CALENDAR }

    fun chooseTarget(naverInstalled: Boolean): Target =
        if (naverInstalled) Target.NAVER_CALENDAR else Target.DEFAULT_CALENDAR
}

object CalendarAppOpener {

    private const val TAG = "AutoPlanCalendarOpen"

    data class Result(val ok: Boolean, val target: CalendarOpenPolicy.Target?, val message: String)

    /** 네이버 캘린더 앱이 설치되어 있는가 */
    fun isNaverCalendarInstalled(context: Context): Boolean = try {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(CalendarOpenPolicy.NAVER_CALENDAR_PACKAGE, 0)
        true
    } catch (_: Exception) {
        false
    }

    /**
     * 등록 내역의 `[캘린더 열기]` — 네이버 캘린더 앱이 있으면 그 앱을, 없으면 기본 캘린더 앱을 연다.
     * 네이버 앱 실행에 실패하면 기본 캘린더 앱으로 이어서 시도한다.
     */
    fun open(context: Context): Result {
        val naverInstalled = isNaverCalendarInstalled(context)
        val target = CalendarOpenPolicy.chooseTarget(naverInstalled)
        if (target == CalendarOpenPolicy.Target.NAVER_CALENDAR) {
            if (launchNaverCalendar(context)) {
                return Result(true, CalendarOpenPolicy.Target.NAVER_CALENDAR, "네이버 캘린더 앱을 열었습니다")
            }
            Log.w(TAG, "네이버 캘린더 앱 실행 실패 — 기본 캘린더로 시도")
        }
        if (launchDefaultCalendar(context)) {
            return Result(true, CalendarOpenPolicy.Target.DEFAULT_CALENDAR, "기본 캘린더 앱을 열었습니다")
        }
        return Result(false, null, "캘린더 앱을 열지 못했습니다")
    }

    private fun launchNaverCalendar(context: Context): Boolean {
        val pkg = CalendarOpenPolicy.NAVER_CALENDAR_PACKAGE
        val candidates = ArrayList<Intent>()
        context.packageManager.getLaunchIntentForPackage(pkg)?.let { candidates.add(it) }
        candidates.add(
            Intent(Intent.ACTION_VIEW).setData(CalendarContract.CONTENT_URI).setPackage(pkg)
        )
        for (intent in candidates) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "네이버 캘린더 실행 후보 실패: ${e.message}")
            } catch (e: Exception) {
                Log.w(TAG, "네이버 캘린더 실행 후보 실패: ${e.message}")
            }
        }
        return false
    }

    private fun launchDefaultCalendar(context: Context): Boolean {
        val candidates = listOf(
            Intent(Intent.ACTION_VIEW).setData(CalendarContract.CONTENT_URI),
            Intent(Intent.ACTION_VIEW).setData(
                Uri.parse("content://com.android.calendar/time/" + System.currentTimeMillis())
            )
        )
        for (intent in candidates) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            } catch (e: Exception) {
                Log.w(TAG, "기본 캘린더 실행 실패: ${e.message}")
            }
        }
        return false
    }
}
