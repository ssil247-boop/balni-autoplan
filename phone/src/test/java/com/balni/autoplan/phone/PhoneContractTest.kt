package com.balni.autoplan.phone

import com.balni.autoplan.shared.update.ReleaseInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 폰 모듈의 순수 계약 — 캘린더 열기 정책·릴리스 주소·안경 블루투스 이름. */
class PhoneContractTest {

    @Test
    fun `네이버 캘린더 앱이 있으면 네이버 캘린더 먼저 없으면 기본 캘린더`() {
        assertEquals("com.nhn.android.calendar", CalendarOpenPolicy.NAVER_CALENDAR_PACKAGE)
        assertEquals(
            CalendarOpenPolicy.Target.NAVER_CALENDAR,
            CalendarOpenPolicy.chooseTarget(naverInstalled = true)
        )
        assertEquals(
            CalendarOpenPolicy.Target.DEFAULT_CALENDAR,
            CalendarOpenPolicy.chooseTarget(naverInstalled = false)
        )
    }

    @Test
    fun `업데이트 확인 주소는 balni-autoplan apk-latest 릴리스`() {
        assertEquals(
            "https://api.github.com/repos/ssil247-boop/balni-autoplan/releases/tags/apk-latest",
            UpdateManager.RELEASE_API
        )
        assertEquals("apk-latest", ReleaseInfo.RELEASE_TAG)
        assertEquals("balni-autoplan", ReleaseInfo.REPO_NAME)
    }

    @Test
    fun `기본 포함 키워드와 감시 앱 기본값`() {
        assertEquals("생일, 약속, 모임, 예약", Prefs.DEFAULT_INCLUDE_KEYWORDS)
        assertEquals(
            "kakao,sms,naver_calendar,naver,naver_mail,gmail",
            com.balni.autoplan.shared.filter.AppSourceFilter.DEFAULT_KEY
        )
    }

    @Test
    fun `안경 블루투스 이름과 자산 이름`() {
        assertEquals("Glasses_7727", GlassesLink.GLASSES_BT_NAME)
        assertEquals("BalniAutoPlan-Phone-v1.0.apk", ReleaseInfo.PHONE_ASSET_V1_0)
        assertEquals("BalniAutoPlan-Glasses-v1.0.apk", ReleaseInfo.GLASSES_ASSET_V1_0)
        assertTrue(ReleaseInfo.PHONE_ASSET_V1_0.startsWith(ReleaseInfo.PHONE_ASSET_PREFIX))
    }
}
