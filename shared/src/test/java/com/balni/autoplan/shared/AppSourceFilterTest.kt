package com.balni.autoplan.shared

import com.balni.autoplan.shared.filter.AppSourceFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSourceFilterTest {

    @Test
    fun `기본값은 카톡 문자 네이버 캘린더 네이버를 켜고 전체 앱은 끈다`() {
        val d = AppSourceFilter.DEFAULT
        assertTrue(d.kakao)
        assertTrue(d.sms)
        assertTrue(d.naverCalendar)
        assertTrue(d.naver)
        assertFalse(d.allApps)
        assertEquals("kakao,sms,naver_calendar,naver", AppSourceFilter.DEFAULT_KEY)
        assertEquals(d, AppSourceFilter.parse(null))
        assertEquals(d, AppSourceFilter.parse(AppSourceFilter.DEFAULT_KEY))
    }

    @Test
    fun `기본 감시 앱 패키지만 통과한다`() {
        val d = AppSourceFilter.DEFAULT
        assertTrue(d.allows("com.kakao.talk"))
        assertTrue(d.allows("com.samsung.android.messaging"))
        assertTrue(d.allows("com.google.android.apps.messaging"))
        assertTrue(d.allows("com.android.mms"))
        assertTrue(d.allows("com.nhn.android.calendar"))
        assertTrue(d.allows("com.nhn.android.search"))
        assertFalse(d.allows("com.other.app"))
        assertFalse(d.allows("com.balni.autoplan.phone"))
        assertFalse(d.allows(""))

        assertEquals(
            listOf(
                AppSourceFilter.Source.KAKAO,
                AppSourceFilter.Source.SMS,
                AppSourceFilter.Source.NAVER_CALENDAR,
                AppSourceFilter.Source.NAVER
            ),
            d.enabledSources()
        )
        assertEquals("카카오톡 · 문자 · 네이버 캘린더 · 네이버", d.summary())
        assertEquals("카카오톡", AppSourceFilter.sourceLabelOf("com.kakao.talk"))
        assertNull(AppSourceFilter.sourceLabelOf("com.other.app"))
    }

    @Test
    fun `앱을 끄면 그 앱 알림은 통과하지 않는다`() {
        val onlySms = AppSourceFilter.DEFAULT
            .with(AppSourceFilter.Source.KAKAO, false)
            .with(AppSourceFilter.Source.NAVER_CALENDAR, false)
            .with(AppSourceFilter.Source.NAVER, false)
        assertFalse(onlySms.allows("com.kakao.talk"))
        assertTrue(onlySms.allows("com.samsung.android.messaging"))
        assertTrue(onlySms.allows("com.google.android.apps.messaging"))
        assertFalse(onlySms.allows("com.nhn.android.calendar"))
        assertEquals("sms", AppSourceFilter.encode(onlySms))
        assertEquals(onlySms, AppSourceFilter.parse("sms"))
    }

    @Test
    fun `전체 앱을 켜면 모든 패키지가 통과한다`() {
        val all = AppSourceFilter.DEFAULT.withAllApps(true)
        assertTrue(all.allows("com.other.app"))
        assertTrue(all.allows("com.kakao.talk"))
        assertTrue(all.allows("com.nhn.android.search"))
        assertEquals("전체 앱", all.summary())
        assertTrue(all.enabledSources().isEmpty())
        val key = AppSourceFilter.encode(all)
        assertTrue(key.contains("all"))
        assertEquals(all, AppSourceFilter.parse(key))
    }

    @Test
    fun `모두 해제하면 아무 알림도 통과하지 않는다`() {
        val none = AppSourceFilter.Selection(false, false, false, false, false)
        assertEquals("", AppSourceFilter.encode(none))
        val parsed = AppSourceFilter.parse("")
        assertFalse(parsed.allows("com.kakao.talk"))
        assertEquals("선택 없음", parsed.summary())
        assertEquals(none, parsed)
    }

    @Test
    fun `알 수 없는 토큰은 무시한다`() {
        val parsed = AppSourceFilter.parse("kakao, unknown_token , naver_calendar")
        assertTrue(parsed.kakao)
        assertTrue(parsed.naverCalendar)
        assertFalse(parsed.sms)
        assertFalse(parsed.naver)
        assertFalse(parsed.allApps)
    }
}
