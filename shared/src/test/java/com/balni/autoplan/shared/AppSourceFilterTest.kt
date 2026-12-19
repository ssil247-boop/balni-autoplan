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
        // v1.3 — 기존 항목은 그대로 보존하고 빠진 메일 두 개만 뒤에 붙인다
        assertEquals("kakao,sms,naver_mail,gmail", AppSourceFilter.migrateLegacyKey("kakao,sms"))
        assertEquals("all", AppSourceFilter.migrateLegacyKey("all"))
        assertNull(AppSourceFilter.migrateLegacyKey(null))
    }

    @Test
    fun `v1_3 기존 감시 목록은 하나도 지우지 않고 메일 두 개만 추가한다`() {
        // v1.1 기본값 → 그대로 + 메일 두 개
        assertEquals(
            "kakao,sms,naver_calendar,naver,naver_mail,gmail",
            AppSourceFilter.mergeMailSources("kakao,sms,naver_calendar,naver")
        )
        // 사용자가 직접 고친 커스텀 조합(순서까지) → 그대로 + 메일 두 개
        assertEquals(
            "sms,kakao,naver,naver_mail,gmail",
            AppSourceFilter.mergeMailSources("sms,kakao,naver")
        )
        assertEquals("kakao,sms,naver_mail,gmail", AppSourceFilter.mergeMailSources("kakao,sms"))
        // 이미 메일 키가 있으면(사용자가 직접 고른 목록) 손대지 않는다
        assertEquals(
            "kakao,sms,naver_calendar,naver,naver_mail,gmail",
            AppSourceFilter.mergeMailSources("kakao,sms,naver_calendar,naver,naver_mail,gmail")
        )
        assertEquals("kakao,naver_mail", AppSourceFilter.mergeMailSources("kakao,naver_mail"))
        assertEquals("gmail", AppSourceFilter.mergeMailSources("gmail"))
        assertEquals("naver_mail,gmail", AppSourceFilter.mergeMailSources("naver_mail,gmail"))
        // 전체 앱만 켜 둔 목록과 모두 해제한 빈 목록은 건드리지 않는다
        assertEquals("all", AppSourceFilter.mergeMailSources("all"))
        assertEquals("kakao,all", AppSourceFilter.mergeMailSources("kakao,all"))
        assertEquals("", AppSourceFilter.mergeMailSources(""))
        // 저장이 아예 없으면 기본값(여섯 소스)
        assertEquals(
            "kakao,sms,naver_calendar,naver,naver_mail,gmail",
            AppSourceFilter.mergeMailSources(null)
        )
        // 합친 결과를 읽으면 기존 항목과 메일 두 개가 모두 켜져 있다
        val merged = AppSourceFilter.parse(AppSourceFilter.mergeMailSources("kakao,sms"))
        assertTrue(merged.kakao)
        assertTrue(merged.sms)
        assertFalse(merged.naver)
        assertFalse(merged.naverCalendar)
        assertTrue(merged.naverMail)
        assertTrue(merged.gmail)
        assertTrue(merged.allows("com.kakao.talk"))
        assertTrue(merged.allows("com.nhn.android.mail"))
        assertTrue(merged.allows("com.google.android.gm"))
        assertFalse(merged.allows("com.nhn.android.search"))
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
