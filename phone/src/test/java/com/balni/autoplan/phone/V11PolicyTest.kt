package com.balni.autoplan.phone

import com.balni.autoplan.shared.filter.AppSourceFilter
import com.balni.autoplan.shared.update.ReleaseInfo
import com.balni.autoplan.shared.update.UpdatePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.1 계약 — 자동 감시 ON/OFF · 설정 저장 정책 · 후원 링크·금액 선택 정책. */
class V11PolicyTest {

    // ── 자동 감시 ON/OFF ───────────────────────────────────────────

    @Test
    fun `자동 감시가 켜져 있을 때만 일반 알림을 처리한다`() {
        assertTrue(MonitorPolicy.shouldProcess(true, isOwnPackage = false, isOngoing = false, isGroupSummary = false))
        // 자동 감시 OFF → 알림을 처리하지 않는다
        assertFalse(MonitorPolicy.shouldProcess(false, isOwnPackage = false, isOngoing = false, isGroupSummary = false))
    }

    @Test
    fun `자기 앱 알림·진행 중·그룹 요약 알림은 자동 감시가 켜져 있어도 건너뛴다`() {
        assertFalse(MonitorPolicy.shouldProcess(true, isOwnPackage = true, isOngoing = false, isGroupSummary = false))
        assertFalse(MonitorPolicy.shouldProcess(true, isOwnPackage = false, isOngoing = true, isGroupSummary = false))
        assertFalse(MonitorPolicy.shouldProcess(true, isOwnPackage = false, isOngoing = false, isGroupSummary = true))
    }

    @Test
    fun `자동 감시 버튼·상태 문구가 ON OFF 를 구분한다`() {
        assertEquals(true, MonitorPolicy.DEFAULT_ENABLED)
        assertEquals(MonitorPolicy.DEFAULT_ENABLED, Prefs.DEFAULT_AUTO_MONITOR_ENABLED)
        assertTrue(Prefs.DEFAULT_AUTO_PUSH_GLASSES)
        assertTrue(MonitorPolicy.isRunningText(true).contains("켜짐"))
        assertTrue(MonitorPolicy.isRunningText(false).contains("꺼짐"))
        assertEquals("자동 감시 중지", MonitorPolicy.buttonText(true))
        assertEquals("자동 감시 시작", MonitorPolicy.buttonText(false))
        assertFalse(MonitorPolicy.toggleToast(false).contains("시작"))
    }

    // ── 설정 저장 ──────────────────────────────────────────────────

    @Test
    fun `설정 저장은 입력값의 앞뒤 공백을 지우고 저장 문구를 돌려준다`() {
        assertEquals("생일, 약속", SettingsPolicy.normalizeInclude("  생일, 약속 \n"))
        assertEquals("광고, 홍보", SettingsPolicy.normalizeExclude(" 광고, 홍보 "))
        assertEquals("AIza-test-key", SettingsPolicy.normalizeGeminiKey("  AIza-test-key  "))
        assertEquals("설정이 저장되었습니다", SettingsPolicy.SAVED_MESSAGE)
        assertEquals("✓ 설정이 저장되었습니다", SettingsPolicy.savedText())
        assertTrue(SettingsPolicy.DIRTY_MESSAGE.contains("설정 저장"))
    }

    @Test
    fun `감시할 앱은 하나 이상 골라야 저장되고 고른 앱만 저장 문자열이 된다`() {
        val allOff = AppSourceFilter.Selection(
            kakao = false, sms = false, naverCalendar = false, naver = false,
            naverMail = false, gmail = false, allApps = false
        )
        assertFalse(SettingsPolicy.canSaveWatchedApps(allOff))
        assertNull(SettingsPolicy.watchedAppsToStore(allOff))

        val default = AppSourceFilter.DEFAULT
        assertTrue(SettingsPolicy.canSaveWatchedApps(default))
        assertEquals("kakao,sms,naver_calendar,naver,naver_mail,gmail", SettingsPolicy.watchedAppsToStore(default))

        val allApps = AppSourceFilter.Selection(
            kakao = false, sms = false, naverCalendar = false, naver = false,
            naverMail = false, gmail = false, allApps = true
        )
        assertTrue(SettingsPolicy.canSaveWatchedApps(allApps))
        assertEquals("all", SettingsPolicy.watchedAppsToStore(allApps))

        val kakaoOnly = AppSourceFilter.Selection(
            kakao = true, sms = false, naverCalendar = false, naver = false,
            naverMail = false, gmail = false, allApps = false
        )
        assertEquals("kakao", SettingsPolicy.watchedAppsToStore(kakaoOnly))

        // v1.2 — 메일만 골라도 저장된다
        val mailOnly = AppSourceFilter.Selection(
            kakao = false, sms = false, naverCalendar = false, naver = false,
            naverMail = true, gmail = true, allApps = false
        )
        assertTrue(SettingsPolicy.canSaveWatchedApps(mailOnly))
        assertEquals("naver_mail,gmail", SettingsPolicy.watchedAppsToStore(mailOnly))
    }

    @Test
    fun `대상 캘린더는 id 가 있을 때만 저장한다`() {
        assertTrue(SettingsPolicy.canSaveCalendar(7L))
        assertFalse(SettingsPolicy.canSaveCalendar(0L))
        assertFalse(SettingsPolicy.canSaveCalendar(-1L))
        // 저장 문자열은 다시 읽어도 같은 선택
        val stored = SettingsPolicy.watchedAppsToStore(
            AppSourceFilter.Selection(
                kakao = true, sms = false, naverCalendar = true, naver = false,
                naverMail = false, gmail = false, allApps = false
            )
        )!!
        val parsed = AppSourceFilter.parse(stored)
        assertTrue(parsed.kakao && parsed.naverCalendar)
        assertFalse(parsed.sms || parsed.naver || parsed.naverMail || parsed.gmail || parsed.allApps)
    }

    // ── 후원 링크·금액 선택 ─────────────────────────────────────────

    @Test
    fun `후원 기본 링크는 Balni 내비·부동산 앱과 같은 카카오페이 송금 링크`() {
        assertEquals("https://qr.kakaopay.com/281006011000037244641399", DonationPolicy.DEFAULT_LINK)
        assertEquals(DonationPolicy.DEFAULT_LINK, Prefs.DEFAULT_DONATE_LINK)
        assertEquals(DonationPolicy.DEFAULT_LINK, DonationPolicy.resolveLink(null))
        assertEquals(DonationPolicy.DEFAULT_LINK, DonationPolicy.resolveLink(""))
        assertEquals(DonationPolicy.DEFAULT_LINK, DonationPolicy.resolveLink("not a url"))
        assertTrue(DonationPolicy.isDefaultLink(null))
    }

    @Test
    fun `후원 금액은 1천원과 2천원 두 가지`() {
        assertEquals(listOf(1000, 2000), DonationPolicy.AMOUNTS)
        assertEquals(listOf("1,000원", "2,000원"), DonationPolicy.choiceLabels())
        assertEquals("1,000원", DonationPolicy.amountLabel(1000))
        assertEquals("2,000원", DonationPolicy.amountLabel(2000))
        assertTrue(DonationPolicy.isAllowedAmount(1000))
        assertTrue(DonationPolicy.isAllowedAmount(2000))
        assertFalse(DonationPolicy.isAllowedAmount(500))
        assertTrue(DonationPolicy.confirmMessage(1000).contains("1,000원"))
    }

    @Test
    fun `후원 링크는 바꿀 수 있고 잘못된 값이면 기본 링크로 돌아간다`() {
        assertEquals("https://example.com/support", DonationPolicy.normalizeLink("https://example.com/support"))
        assertEquals("https://example.com/support", DonationPolicy.normalizeLink("example.com/support"))
        assertEquals("https://example.com/support", DonationPolicy.resolveLink("example.com/support"))
        assertEquals("http://example.com/x", DonationPolicy.normalizeLink("http://example.com/x"))
        assertNull(DonationPolicy.normalizeLink("javascript:alert(1)"))
        assertNull(DonationPolicy.normalizeLink("https://localhost"))
        assertNull(DonationPolicy.normalizeLink("   "))
        assertFalse(DonationPolicy.isDefaultLink("https://example.com/support"))
        assertTrue(DonationPolicy.linkSummary(DonationPolicy.DEFAULT_LINK).contains("기본 카카오페이"))
        assertTrue(DonationPolicy.linkSummary("https://example.com/support").contains("https://example.com/support"))
    }

    @Test
    fun `v1_1 릴리스 자산 이름과 업데이트 배너 문구`() {
        assertEquals("BalniAutoPlan-Phone-v1.1.apk", ReleaseInfo.PHONE_ASSET_V1_1)
        assertEquals("BalniAutoPlan-Glasses-v1.1.apk", ReleaseInfo.GLASSES_ASSET_V1_1)
        val remote = ReleaseInfo(tagName = "apk-latest", versionCode = 2, versionName = "1.1")
        assertTrue(UpdatePolicy.isNewer(remote.versionCode, 1))
        assertFalse(UpdatePolicy.isNewer(remote.versionCode, 2))
        assertEquals("새 버전 v1.1 있음 · 지금 업데이트", UpdatePolicy.bannerText(1, remote))
        assertEquals("", UpdatePolicy.bannerText(2, remote))
    }
}
