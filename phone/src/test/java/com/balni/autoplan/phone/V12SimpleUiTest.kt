package com.balni.autoplan.phone

import com.balni.autoplan.shared.filter.AppSourceFilter
import com.balni.autoplan.shared.update.ReleaseInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.2 — 심플 메인 + ⚙ 드롭다운 공식(부동산 급매 v1.17 · 내비 v4.4 와 동일)과
 * 메일 감시 추가의 화면 정책·안전장치 계약을 검증한다.
 */
class V12SimpleUiTest {

    // ── ⚙ 드롭다운 4줄 ───────────────────────────────────────────────

    @Test
    fun `⚙_드롭다운은_네_줄이고_감시목록_권한세부설정_펌업_후원하기_순서다`() {
        val menu = UiPolicy.MENU
        assertEquals(4, menu.size)
        assertEquals(
            listOf(UiPolicy.PANEL_WATCH, UiPolicy.PANEL_DETAIL, UiPolicy.PANEL_UPDATE, UiPolicy.PANEL_SUPPORT),
            menu.map { it.panel }
        )
        assertEquals(
            listOf(
                "📋 감시 목록 (앱·메일)",
                "⚙️ 권한 · 세부 설정",
                "🔄 펌업 (업데이트)",
                "☕ 후원하기"
            ),
            menu.map { it.text }
        )
        // 팝업 줄 id 순서와 같다
        assertEquals(menu.map { it.panel }, UiPolicy.MENU_ORDER)
        assertEquals("감시 목록 (앱·메일)", UiPolicy.panelTitle(UiPolicy.PANEL_WATCH))
        assertEquals("📋", UiPolicy.panelEmoji(UiPolicy.PANEL_WATCH))
        assertEquals("권한 · 세부 설정", UiPolicy.panelTitle(UiPolicy.PANEL_DETAIL))
        assertNotNull(UiPolicy.menuRow(UiPolicy.PANEL_SUPPORT))
        assertNull(UiPolicy.menuRow("nope"))
        // 패널 key 는 서로 다르다
        assertEquals(4, menu.map { it.panel }.toSet().size)
    }

    // ── 감시 요약 1줄 ─────────────────────────────────────────────────

    @Test
    fun `기본_감시_요약은_앱_여섯_개와_메일_포함을_보여준다`() {
        val d = AppSourceFilter.DEFAULT
        assertEquals("앱 6개 · 메일 포함", UiPolicy.watchSummary(d))
        assertEquals("감시 대상: 카카오톡 · 문자 · 네이버 캘린더 · 네이버 · 네이버 메일 · 지메일", UiPolicy.watchSummaryDetail(d))
        assertEquals("● 감시 중 · 앱 6개 · 메일 포함", UiPolicy.headerStatus(true, d))
        assertEquals("● 감시 꺼짐", UiPolicy.headerStatus(false, d))
    }

    @Test
    fun `메일을_끄면_메일_꺼짐으로_전체_앱을_켜면_전체_앱으로_요약한다`() {
        val noMail = AppSourceFilter.DEFAULT
            .with(AppSourceFilter.Source.NAVER_MAIL, false)
            .with(AppSourceFilter.Source.GMAIL, false)
        assertEquals("앱 4개 · 메일 꺼짐", UiPolicy.watchSummary(noMail))

        val mailOnly = AppSourceFilter.Selection(
            kakao = false, sms = false, naverCalendar = false, naver = false,
            naverMail = true, gmail = true, allApps = false
        )
        assertEquals("앱 2개 · 메일 포함", UiPolicy.watchSummary(mailOnly))

        val all = AppSourceFilter.DEFAULT.withAllApps(true)
        assertEquals("전체 앱 · 메일 포함", UiPolicy.watchSummary(all))

        val none = AppSourceFilter.Selection(
            kakao = false, sms = false, naverCalendar = false, naver = false,
            naverMail = false, gmail = false, allApps = false
        )
        assertEquals("선택 없음", UiPolicy.watchSummary(none))
    }

    // ── edge-to-edge 인셋 ─────────────────────────────────────────────

    @Test
    fun `edge_to_edge_인셋은_상태바와_내비게이션_바_키보드_중_큰_쪽을_패딩으로_준다`() {
        val p = EdgeInsetPolicy.padding(
            statusBarsTop = 84, navigationBarsBottom = 60, left = 0, right = 0, imeBottom = 0
        )
        assertEquals(EdgeInsetPolicy.Padding(0, 84, 0, 60), p)

        // 키보드가 올라오면 내비게이션 바보다 큰 쪽을 쓴다
        val withIme = EdgeInsetPolicy.padding(84, 60, 12, 12, imeBottom = 720)
        assertEquals(EdgeInsetPolicy.Padding(12, 84, 12, 720), withIme)

        // 음수 인셋은 0으로 막는다
        assertEquals(EdgeInsetPolicy.Padding(0, 0, 0, 0), EdgeInsetPolicy.padding(-5, -1, -2, -3))

        // 인셋 보고가 늦거나 0이면 최소 상태바 여백으로 대체한다
        assertEquals(66, EdgeInsetPolicy.topWithFallback(0, 66))
        assertEquals(84, EdgeInsetPolicy.topWithFallback(84, 66))
        assertEquals(0, EdgeInsetPolicy.topWithFallback(0, -1))
    }

    // ── CrashRecorder (자체 크래시 기록) ─────────────────────────────

    @Test
    fun `crash_recorder_는_시각_스레드_예외_스택을_한_건으로_남긴다`() {
        val entry = CrashRecorder.formatEntry(
            nowMs = 0L,
            threadName = "main",
            throwable = IllegalStateException("테스트 오류")
        )
        assertTrue(entry.startsWith("═══ "))
        assertTrue(entry.contains("thread=main"))
        assertTrue(entry.contains("java.lang.IllegalStateException: 테스트 오류"))
        assertTrue(entry.contains("at "))
        assertEquals("최근 오류 기록 없음", CrashRecorder.summaryOf(""))
        val summary = CrashRecorder.summaryOf(entry + entry)
        assertTrue(summary.startsWith("최근 오류 2건 · "))
        assertTrue(summary.contains("IllegalStateException"))
    }

    @Test
    fun `crash_recorder_는_최대_크기를_넘으면_오래된_기록부터_버린다`() {
        val e1 = CrashRecorder.formatEntry(1L, "t1", RuntimeException("first"))
        val e2 = CrashRecorder.formatEntry(2L, "t2", RuntimeException("second"))
        val e3 = CrashRecorder.formatEntry(3L, "t3", RuntimeException("third"))
        val all = e1 + e2 + e3
        val limit = (e2 + e3).toByteArray(Charsets.UTF_8).size + 16
        val trimmed = CrashRecorder.trimToMax(all, limit)
        assertTrue(trimmed.toByteArray(Charsets.UTF_8).size <= limit)
        assertFalse(trimmed.contains("first"))
        assertTrue(trimmed.contains("second"))
        assertTrue(trimmed.contains("third"))
        // 한도가 넉넉하면 그대로 둔다
        assertEquals(all, CrashRecorder.trimToMax(all, CrashRecorder.MAX_BYTES))
    }

    // ── 버전·릴리스 자산 ──────────────────────────────────────────────

    @Test
    fun `v1_2_버전과_릴리스_자산_이름`() {
        assertEquals("1.2", BuildConfig.VERSION_NAME)
        assertEquals(3, BuildConfig.VERSION_CODE)
        assertEquals("BalniAutoPlan-Phone-v1.2.apk", ReleaseInfo.PHONE_ASSET_V1_2)
        assertEquals("BalniAutoPlan-Glasses-v1.2.apk", ReleaseInfo.GLASSES_ASSET_V1_2)
        assertTrue(ReleaseInfo.PHONE_ASSET_V1_2.startsWith(ReleaseInfo.PHONE_ASSET_PREFIX))
        assertTrue(ReleaseInfo.GLASSES_ASSET_V1_2.startsWith(ReleaseInfo.GLASSES_ASSET_PREFIX))
        val remote = ReleaseInfo(tagName = "apk-latest", versionCode = 3, versionName = "1.2")
        assertEquals("새 버전 v1.2 있음 · 지금 업데이트", com.balni.autoplan.shared.update.UpdatePolicy.bannerText(2, remote))
    }
}
