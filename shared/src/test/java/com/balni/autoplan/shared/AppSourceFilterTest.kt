package com.balni.autoplan.shared

import com.balni.autoplan.shared.filter.AppSourceFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSourceFilterTest {

    @Test
    fun `기본값은 카톡 문자 네이버 캘린더 네이버 와 메일 두 개를 켜고 전체 앱은 끈다`() {
        val d = AppSourceFilter.DEFAULT
        assertTrue(d.kakao)
        assertTrue(d.sms)
        assertTrue(d.naverCalendar)
        assertTrue(d.naver)
        // v1.2 — 메일(네이버 메일 · 지메일)이 기본 감시 목록에 추가됐다
        assertTrue(d.naverMail)
        assertTrue(d.gmail)
        assertFalse(d.allApps)
        assertEquals("kakao,sms,naver_calendar,naver,naver_mail,gmail", AppSourceFilter.DEFAULT_KEY)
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
        assertTrue(d.allows("com.nhn.android.mail"))
        assertTrue(d.allows("com.google.android.gm"))
        assertFalse(d.allows("com.other.app"))
        assertFalse(d.allows("com.balni.autoplan.phone"))
        assertFalse(d.allows(""))

        assertEquals(
            listOf(
                AppSourceFilter.Source.KAKAO,
                AppSourceFilter.Source.SMS,
                AppSourceFilter.Source.NAVER_CALENDAR,
                AppSourceFilter.Source.NAVER,
                AppSourceFilter.Source.NAVER_MAIL,
                AppSourceFilter.Source.GMAIL
            ),
            d.enabledSources()
        )
        assertEquals("카카오톡 · 문자 · 네이버 캘린더 · 네이버 · 네이버 메일 · 지메일", d.summary())
        assertTrue(d.mailWatching())
        assertEquals("카카오톡", AppSourceFilter.sourceLabelOf("com.kakao.talk"))
        assertEquals("네이버 메일", AppSourceFilter.sourceLabelOf("com.nhn.android.mail"))
        assertEquals("지메일", AppSourceFilter.sourceLabelOf("com.google.android.gm"))
        assertNull(AppSourceFilter.sourceLabelOf("com.other.app"))
        assertTrue(AppSourceFilter.isMailPackage("com.nhn.android.mail"))
        assertTrue(AppSourceFilter.isMailPackage("com.google.android.gm"))
        assertFalse(AppSourceFilter.isMailPackage("com.kakao.talk"))
    }

    @Test
    fun `앱을 끄면 그 앱 알림은 통과하지 않는다`() {
        val onlySms = AppSourceFilter.DEFAULT
            .with(AppSourceFilter.Source.KAKAO, false)
            .with(AppSourceFilter.Source.NAVER_CALENDAR, false)
            .with(AppSourceFilter.Source.NAVER, false)
            .with(AppSourceFilter.Source.NAVER_MAIL, false)
            .with(AppSourceFilter.Source.GMAIL, false)
        assertFalse(onlySms.allows("com.kakao.talk"))
        assertTrue(onlySms.allows("com.samsung.android.messaging"))
        assertTrue(onlySms.allows("com.google.android.apps.messaging"))
        assertFalse(onlySms.allows("com.nhn.android.calendar"))
        assertFalse(onlySms.allows("com.nhn.android.mail"))
        assertFalse(onlySms.allows("com.google.android.gm"))
        assertFalse(onlySms.mailWatching())
        assertEquals("sms", AppSourceFilter.encode(onlySms))
        assertEquals(onlySms, AppSourceFilter.parse("sms"))
    }

    @Test
    fun `메일만 따로 켜고 끌 수 있다`() {
        val noMail = AppSourceFilter.DEFAULT
            .with(AppSourceFilter.Source.NAVER_MAIL, false)
            .with(AppSourceFilter.Source.GMAIL, false)
        assertFalse(noMail.mailWatching())
        assertFalse(noMail.allows("com.nhn.android.mail"))
        assertFalse(noMail.allows("com.google.android.gm"))
        assertTrue(noMail.allows("com.kakao.talk"))
        assertEquals("kakao,sms,naver_calendar,naver", AppSourceFilter.encode(noMail))

        val gmailOnly = AppSourceFilter.Selection(
            kakao = false, sms = false, naverCalendar = false, naver = false,
            naverMail = false, gmail = true, allApps = false
        )
        assertTrue(gmailOnly.mailWatching())
        assertTrue(gmailOnly.allows("com.google.android.gm"))
        assertFalse(gmailOnly.allows("com.nhn.android.mail"))
        assertEquals(gmailOnly, AppSourceFilter.parse("gmail"))
    }

    @Test
    fun `v1_1 기본 감시 목록은 v1_2 기본값으로 올라간다`() {
        assertEquals(
            "kakao,sms,naver_calendar,naver,naver_mail,gmail",
            AppSourceFilter.migrateLegacyKey("kakao,sms,naver_calendar,naver")
        )
        // 사용자가 직접 바꾼 조합과 전체 앱은 그대로 둔다
        assertEquals("kakao,sms", AppSourceFilter.migrateLegacyKey("kakao,sms"))
        assertEquals("all", AppSourceFilter.migrateLegacyKey("all"))
        assertNull(AppSourceFilter.migrateLegacyKey(null))
    }

    @Test
    fun `전체 앱을 켜면 모든 패키지가 통과한다`() {
        val all = AppSourceFilter.DEFAULT.withAllApps(true)
        assertTrue(all.allows("com.other.app"))
        assertTrue(all.allows("com.kakao.talk"))
        assertTrue(all.allows("com.nhn.android.search"))
        assertTrue(all.allows("com.nhn.android.mail"))
        assertTrue(all.allows("com.google.android.gm"))
        assertTrue(all.mailWatching())
        assertEquals("전체 앱", all.summary())
        assertTrue(all.enabledSources().isEmpty())
        val key = AppSourceFilter.encode(all)
        assertTrue(key.contains("all"))
        assertEquals(all, AppSourceFilter.parse(key))
    }

    @Test
    fun `모두 해제하면 아무 알림도 통과하지 않는다`() {
        val none = AppSourceFilter.Selection(
            kakao = false, sms = false, naverCalendar = false, naver = false,
            naverMail = false, gmail = false, allApps = false
        )
        assertEquals("", AppSourceFilter.encode(none))
        val parsed = AppSourceFilter.parse("")
        assertFalse(parsed.allows("com.kakao.talk"))
        assertFalse(parsed.allows("com.google.android.gm"))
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
        assertFalse(parsed.naverMail)
        assertFalse(parsed.gmail)
        assertFalse(parsed.allApps)
    }
}
