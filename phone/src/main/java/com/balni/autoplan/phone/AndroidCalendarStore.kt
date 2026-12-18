package com.balni.autoplan.phone

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.balni.autoplan.shared.calendar.CalendarEventDraft
import com.balni.autoplan.shared.model.CalendarSelection
import com.balni.autoplan.shared.model.DeviceCalendar
import com.balni.autoplan.shared.model.ExistingCalendarEvent
import com.balni.autoplan.shared.workflow.CalendarStore

/**
 * 안드로이드 `CalendarContract` 로 기기에 동기화된 캘린더를 읽고 쓴다.
 *
 *  · 대상 캘린더 목록: `CalendarContract.Calendars` 에서 `ACCESS_LEVEL >= CAL_ACCESS_CONTRIBUTOR(500)` 인
 *    쓰기 가능한 캘린더만 — 구글 캘린더(ssil247@gmail.com 등), 삼성/로컬 캘린더, 기기에 동기화된 모든 캘린더.
 *  · 등록: `CalendarContract.Events` 에 일정 행을 넣고 10분 전 알림(`Reminders`)도 함께 넣는다.
 *  · 중복 검사: 같은 캘린더의 ±5분 구간 일정을 읽어 온다.
 *  · 실행취소: `Events` 행을 지운다.
 *
 * 네이버 캘린더 서버 API/크롤링은 쓰지 않는다 — 기기에 동기화된 캘린더만 CalendarContract 로 다룬다.
 */
class AndroidCalendarStore(private val context: Context) : CalendarStore {

    companion object {
        private const val TAG = "AutoPlanCalendar"
    }

    fun hasReadPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun hasWritePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** 기기에 동기화된 쓰기 가능한 캘린더 전체 — 선호 계정(ssil247@gmail.com) 우선 정렬. */
    fun listWritableCalendars(): List<DeviceCalendar> {
        if (!hasReadPermission()) return emptyList()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.OWNER_ACCOUNT,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.CALENDAR_COLOR
        )
        val out = ArrayList<DeviceCalendar>()
        try {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI, projection, null, null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    out.add(
                        DeviceCalendar(
                            id = c.getLong(0),
                            displayName = c.getString(1) ?: "",
                            accountName = c.getString(2) ?: "",
                            accountType = c.getString(3) ?: "",
                            ownerAccount = c.getString(4) ?: "",
                            accessLevel = c.getInt(5),
                            color = if (c.isNull(6)) 0 else c.getInt(6)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "캘린더 목록을 읽지 못했습니다: ${e.message}")
        }
        return CalendarSelection.writable(out)
    }

    override fun findExisting(calendarId: Long, fromMillis: Long, toMillis: Long): List<ExistingCalendarEvent> {
        if (!hasReadPermission()) return emptyList()
        val projection = arrayOf(
            CalendarContract.Events._ID,
            CalendarContract.Events.CALENDAR_ID,
            CalendarContract.Events.TITLE,
            CalendarContract.Events.DTSTART,
            CalendarContract.Events.DTEND,
            CalendarContract.Events.DESCRIPTION,
            CalendarContract.Events.EVENT_LOCATION
        )
        val selection = "${CalendarContract.Events.CALENDAR_ID} = ? AND " +
            "${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DTSTART} <= ?"
        val args = arrayOf(calendarId.toString(), fromMillis.toString(), toMillis.toString())
        val out = ArrayList<ExistingCalendarEvent>()
        try {
            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI, projection, selection, args, null
            )?.use { c ->
                while (c.moveToNext()) {
                    out.add(
                        ExistingCalendarEvent(
                            eventId = c.getLong(0),
                            calendarId = c.getLong(1),
                            title = c.getString(2) ?: "",
                            beginMillis = if (c.isNull(3)) 0L else c.getLong(3),
                            endMillis = if (c.isNull(4)) 0L else c.getLong(4),
                            description = c.getString(5) ?: "",
                            location = c.getString(6) ?: ""
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "기존 일정을 읽지 못했습니다: ${e.message}")
        }
        return out
    }

    override fun insert(draft: CalendarEventDraft): Long? {
        if (!hasWritePermission()) {
            Log.w(TAG, "WRITE_CALENDAR 권한이 없습니다")
            return null
        }
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, draft.calendarId)
            put(CalendarContract.Events.TITLE, draft.title)
            put(CalendarContract.Events.DTSTART, draft.beginMillis)
            put(CalendarContract.Events.DTEND, draft.endMillis)
            put(CalendarContract.Events.EVENT_TIMEZONE, draft.timeZone)
            put(CalendarContract.Events.EVENT_LOCATION, draft.location)
            put(CalendarContract.Events.DESCRIPTION, draft.description)
            put(CalendarContract.Events.HAS_ALARM, 1)
            put(CalendarContract.Events.ALL_DAY, if (draft.allDay) 1 else 0)
        }
        return try {
            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values) ?: return null
            val id = ContentUris.parseId(uri)
            // 10분 전 알림 — 기기 캘린더가 알림을 지원하지 않아도 일정 등록은 유지한다
            try {
                val reminder = ContentValues().apply {
                    put(CalendarContract.Reminders.EVENT_ID, id)
                    put(CalendarContract.Reminders.MINUTES, 10)
                    put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                }
                context.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, reminder)
            } catch (e: Exception) {
                Log.w(TAG, "알림 추가 실패(일정은 등록됨): ${e.message}")
            }
            id
        } catch (e: Exception) {
            Log.w(TAG, "일정 등록 실패: ${e.message}")
            null
        }
    }

    override fun delete(calendarId: Long, eventId: Long): Boolean {
        if (!hasWritePermission()) return false
        return try {
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
            context.contentResolver.delete(uri, null, null) > 0
        } catch (e: Exception) {
            Log.w(TAG, "일정 삭제 실패: ${e.message}")
            false
        }
    }
}
