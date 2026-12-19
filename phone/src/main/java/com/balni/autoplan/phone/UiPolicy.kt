package com.balni.autoplan.phone

import com.balni.autoplan.shared.filter.AppSourceFilter

/**
 * v1.2 — 심플 메인 + ⚙ 드롭다운 공식(부동산 급매 v1.17 · 내비 v4.4 와 동일)의 화면 문구 정책.
 *
 *  · 메인 우측 상단 ⚙ → 둥근 흰색 드롭다운 팝업 4줄:
 *      📋 감시 목록 (앱·메일) · ⚙️ 권한 · 세부 설정 · 🔄 펌업 (업데이트) · ☕ 후원하기
 *  · 메인에는 감시 시작/종료 + 현재 감시 요약 1줄(`앱 6개 · 메일 포함`) + 감지된 일정/후보만 둔다.
 */
object UiPolicy {

    const val PANEL_WATCH = "watch"
    const val PANEL_DETAIL = "detail"
    const val PANEL_UPDATE = "update"
    const val PANEL_SUPPORT = "support"

    data class MenuRow(val panel: String, val emoji: String, val label: String) {
        /** 팝업 한 줄에 보이는 글자 — `📋 감시 목록 (앱·메일)` */
        val text: String get() = "$emoji $label"
    }

    /** ⚙ 드롭다운 팝업 4줄 (위에서 아래 순서) */
    val MENU: List<MenuRow> = listOf(
        MenuRow(PANEL_WATCH, "📋", "감시 목록 (앱·메일)"),
        MenuRow(PANEL_DETAIL, "⚙️", "권한 · 세부 설정"),
        MenuRow(PANEL_UPDATE, "🔄", "펌업 (업데이트)"),
        MenuRow(PANEL_SUPPORT, "☕", "후원하기")
    )

    fun menuRow(panel: String): MenuRow? = MENU.firstOrNull { it.panel == panel }

    fun panelTitle(panel: String): String = menuRow(panel)?.label ?: "설정"

    fun panelEmoji(panel: String): String = menuRow(panel)?.emoji ?: ""

    /** 팝업 줄 id → 패널 key (popup_settings_menu.xml 의 id 순서와 같다) */
    val MENU_ORDER: List<String> = listOf(PANEL_WATCH, PANEL_DETAIL, PANEL_UPDATE, PANEL_SUPPORT)

    /**
     * 현재 감시 요약 1줄 — 메인 감시 카드의 회색 칩에 들어가는 글.
     *  · 기본값: `앱 6개 · 메일 포함`
     *  · 메일을 끄면: `앱 4개 · 메일 꺼짐`
     *  · 전체 앱: `전체 앱 · 메일 포함`
     */
    fun watchSummary(selection: AppSourceFilter.Selection): String {
        if (selection.allApps) return "전체 앱 · 메일 포함"
        val count = selection.enabledSources().size
        if (count == 0) return "선택 없음"
        val mail = if (selection.mailWatching()) "메일 포함" else "메일 꺼짐"
        return "앱 ${count}개 · $mail"
    }

    /** 메인 칩 아래 작은 글씨 — 감시 중인 소스 이름을 그대로 보여 준다 */
    fun watchSummaryDetail(selection: AppSourceFilter.Selection): String =
        "감시 대상: ${selection.summary()}"

    /** 헤더 아래 한 줄 상태 — `● 감시 중 · 앱 6개 · 메일 포함` / `● 감시 꺼짐` */
    fun headerStatus(monitorOn: Boolean, selection: AppSourceFilter.Selection): String =
        if (monitorOn) "● 감시 중 · ${watchSummary(selection)}" else "● 감시 꺼짐"
}
