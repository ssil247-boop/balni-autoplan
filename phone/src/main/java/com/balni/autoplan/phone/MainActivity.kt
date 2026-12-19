package com.balni.autoplan.phone

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.balni.autoplan.shared.filter.AppSourceFilter
import com.balni.autoplan.shared.model.PendingCandidate
import com.balni.autoplan.shared.model.RegisteredSchedule
import com.balni.autoplan.shared.text.ScheduleTexts
import com.balni.autoplan.shared.update.ReleaseInfo
import com.balni.autoplan.shared.update.UpdatePolicy
import java.util.Locale

/**
 * Balni 오토플랜 v1.3 — **심플 메인 + ⚙ 둥근 드롭다운 팝업** (부동산 급매 v1.17 · 내비 v4.4 와 같은 공식).
 *
 *   ① 헤더: `Balni 오토플랜` + 한 줄 상태(`● 감시 중 · 앱 6개 · 메일 포함`) + 우측 상단 ⚙ 버튼
 *   ② 감시 카드: 현재 상태 ·  `[자동 감시 중지/시작]` 버튼 · 감시 요약 1줄(`앱 6개 · 메일 포함`) · 마지막 처리 상태
 *   ③ 감지된 일정: 확인 대기 후보(`[등록]`/`[무시]`) + 등록 내역(`[실행취소]`/`[캘린더 열기]`)만 깔끔하게
 *
 * ⚙ 를 누르면 그 바로 아래에 둥근 흰색 드롭다운 팝업 4줄이 뜬다 — 각 줄을 누르면 [SettingsActivity] 패널이 열린다.
 * (v1.3 — SettingsActivity 를 AndroidManifest.xml 에 등록하고, 만약 못 열어도 앱이 죽지 않게 예외를 잡는다.)
 *   · 📋 감시 목록 (앱·메일)   → PANEL_WATCH   (카톡·문자·네이버 캘린더·네이버·네이버 메일·지메일·전체 앱)
 *   · ⚙️ 권한 · 세부 설정      → PANEL_DETAIL  (권한·안경 연결·키워드·대상 캘린더·등록 방식·직접 입력·Gemini·크래시 기록)
 *   · 🔄 펌업 (업데이트)       → PANEL_UPDATE  (자동 펌업 항상 켜짐 · 비밀번호 게이트)
 *   · ☕ 후원하기              → PANEL_SUPPORT
 */
class MainActivity : AppCompatActivity() {

    companion object {
        private const val KEY_LAST_CRASH_NOTICE = "last_crash_notice"
    }

    private lateinit var scroll: ScrollView
    private lateinit var btnSettings: ImageButton
    private lateinit var tvHeaderStatus: TextView

    private lateinit var bannerUpdate: LinearLayout
    private lateinit var tvBannerUpdate: TextView
    private var bannerRemote: ReleaseInfo? = null

    private lateinit var tvMonitorStatus: TextView
    private lateinit var btnMonitor: Button
    private lateinit var tvWatchSummary: TextView
    private lateinit var tvWatchDetail: TextView
    private lateinit var tvStatusLine: TextView

    private lateinit var tvDetectedCount: TextView
    private lateinit var scheduleContainer: LinearLayout

    private var settingsPopup: PopupWindow? = null

    private val runtimeListener: () -> Unit = {
        if (!isFinishing && !isDestroyed) refreshUi()
    }

    // ── 생명주기 ──────────────────────────────────────────────────────

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AutoPlanRuntime.init(this)
        setContentView(buildRoot())
        applyEdgeToEdge()
        wireEvents()
        handleShareIntent(intent)
        showCrashNoticeIfAny()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent != null) handleShareIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        AutoPlanRuntime.addListener(runtimeListener)
        refreshUi()
        AutoPlanRuntime.ensureDefaultCalendarAsync()
        // 켜 둔 안경 연결이 프로세스 재시작으로 꺼졌으면 다시 살린다
        if (AutoPlanRuntime.prefs.glassesLinkOn && !AutoPlanRuntime.glassesLink.isRunning) {
            GlassesLinkService.start(this)
        }
        // 앱을 열 때마다 apk-latest 확인 (10분 캐시) — 새 버전이 있으면 맨 위 배너로 원클릭 업데이트
        checkForUpdate(showDialog = false, force = false)
    }

    override fun onPause() {
        AutoPlanRuntime.removeListener(runtimeListener)
        super.onPause()
    }

    // ── 공통 도우미 ──────────────────────────────────────────────────

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun col(id: Int): Int = ContextCompat.getColor(this, id)

    private fun textView(text: String, sp: Float, colorId: Int = R.color.text, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = sp
            setTextColor(col(colorId))
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setLineSpacing(0f, 1.15f)
        }

    private fun sectionTitle(text: String): TextView =
        textView(text, 17f, R.color.text, bold = true)

    private fun note(text: String): TextView =
        textView(text, 12f, R.color.dim).apply { addTopMargin(this, 6, 0) }

    private fun newButton(label: String, primary: Boolean = false, danger: Boolean = false, small: Boolean = false): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            stateListAnimator = null
            minHeight = 0
            minimumHeight = 0
            textSize = if (small) 12f else 14f
            setPadding(dp(10), dp(if (small) 6 else 10), dp(10), dp(if (small) 6 else 10))
            applyButtonStyle(this, primary, danger)
        }

    private fun applyButtonStyle(b: Button, primary: Boolean, danger: Boolean = false) {
        b.background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            if (primary || danger) {
                setColor(col(if (danger) R.color.stop else R.color.primary))
            } else {
                setColor(Color.WHITE)
                setStroke(dp(1), col(R.color.primary))
            }
        }
        b.setTextColor(if (primary || danger) Color.WHITE else col(R.color.primary))
    }

    private fun newCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(col(R.color.surface))
            setStroke(dp(1), col(R.color.divider))
        }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = dp(12)
        layoutParams = lp
    }

    private fun addTopMargin(v: View, topDp: Int, bottomDp: Int = 0) {
        val lp = v.layoutParams as? LinearLayout.LayoutParams
            ?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(topDp)
        lp.bottomMargin = dp(bottomDp)
        v.layoutParams = lp
    }

    private fun row(vararg views: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        for (v in views) {
            if (v.layoutParams == null) {
                addView(v, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            } else {
                addView(v)
            }
        }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(8) }
    }

    private fun innerCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(col(R.color.input_bg))
            setStroke(dp(1), col(R.color.divider))
        }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(8)
        layoutParams = lp
    }

    // ── 화면 뼈대 ────────────────────────────────────────────────────

    private fun buildRoot(): View {
        scroll = ScrollView(this).apply {
            setBackgroundColor(col(R.color.bg))
            isFillViewport = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(28))
        }
        scroll.addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // ① 헤더: Balni 오토플랜 + 한 줄 상태 + 우측 상단 ⚙ 설정 아이콘
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val headerLeft = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        headerLeft.addView(textView("Balni 오토플랜", 24f, R.color.text, bold = true))
        tvHeaderStatus = textView("", 12.5f, R.color.primary, bold = true).apply { addTopMargin(this, 1, 0) }
        headerLeft.addView(tvHeaderStatus)
        header.addView(headerLeft, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        btnSettings = ImageButton(this).apply {
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_icon_button)
            contentDescription = getString(R.string.desc_open_settings)
            setPadding(dp(11), dp(11), dp(11), dp(11))
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            setImageResource(R.drawable.ic_settings)
        }
        header.addView(btnSettings, LinearLayout.LayoutParams(dp(46), dp(46)))
        content.addView(header)

        // 🔔 새 버전 알림 배너 — 앱 실행 시 apk-latest 확인 → 새 버전이면 원클릭 업데이트
        bannerUpdate = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(col(R.color.primary))
            }
            visibility = View.GONE
            setOnClickListener {
                val remote = bannerRemote ?: return@setOnClickListener
                promptPhoneUpdate(remote)
            }
        }
        tvBannerUpdate = textView("", 14f, R.color.text, bold = true).apply { setTextColor(Color.WHITE) }
        bannerUpdate.addView(tvBannerUpdate, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bannerUpdate.addView(textView("›", 18f, R.color.text, bold = true).apply { setTextColor(Color.WHITE) })
        addTopMargin(bannerUpdate, 10, 4)
        content.addView(bannerUpdate)

        // ② 감시 카드 — 상태 · [자동 감시 중지/시작] · 감시 요약 1줄 · 마지막 처리 상태
        val monitorCard = newCard()
        monitorCard.addView(sectionTitle("자동 감시"))
        tvMonitorStatus = textView("", 14.5f, R.color.primary, bold = true)
        monitorCard.addView(tvMonitorStatus)
        btnMonitor = newButton("", primary = false, danger = true)
        monitorCard.addView(row(btnMonitor))

        tvWatchSummary = textView("", 13.5f, R.color.primary_dark, bold = true).apply {
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(col(R.color.input_bg))
                setStroke(dp(1), col(R.color.divider))
            }
        }
        addTopMargin(tvWatchSummary, 10, 0)
        monitorCard.addView(tvWatchSummary)

        tvWatchDetail = note("")
        monitorCard.addView(tvWatchDetail)

        tvStatusLine = textView("아직 처리한 메시지가 없습니다", 12.5f, R.color.dim).apply { addTopMargin(this, 10, 0) }
        monitorCard.addView(tvStatusLine)
        monitorCard.addView(note("메일 알림(네이버 메일 · 지메일)은 제목·본문에서 날짜·시간·장소와 예약·마감 키워드를 찾고, 광고·프로모션·요약·인증 알림은 건너뜁니다. 감시 목록·권한·설정은 오른쪽 위 톱니바퀴(설정) 버튼에 있습니다."))
        content.addView(monitorCard)

        // ③ 감지된 일정 — 확인 대기 후보 + 등록 내역만 깔끔하게
        val scheduleCard = newCard()
        scheduleCard.addView(sectionTitle("감지된 일정"))
        tvDetectedCount = textView("", 12f, R.color.dim)
        scheduleCard.addView(tvDetectedCount)
        scheduleContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scheduleCard.addView(scheduleContainer)
        content.addView(scheduleCard)

        return scroll
    }

    /**
     * v1.2 — edge-to-edge 인셋. Android 15/16(`targetSdk 36`)은 화면을 시스템 바 뒤까지 그리게 강제하므로
     * 상태바·컷아웃·내비게이션 바·키보드 인셋만큼 스크롤 뷰 패딩을 줘서 헤더(`Balni 오토플랜` · `⚙️`)가 가리지 않게 한다.
     */
    private fun applyEdgeToEdge() {
        try {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.TRANSPARENT
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = true
                isAppearanceLightNavigationBars = true
            }
            ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, windowInsets ->
                val bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
                )
                val ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime())
                val p = EdgeInsetPolicy.padding(
                    statusBarsTop = EdgeInsetPolicy.topWithFallback(bars.top, dp(24)),
                    navigationBarsBottom = bars.bottom,
                    left = bars.left,
                    right = bars.right,
                    imeBottom = ime.bottom
                )
                v.setPadding(p.left, p.top, p.right, p.bottom)
                windowInsets
            }
            ViewCompat.requestApplyInsets(scroll)
        } catch (_: Exception) {
        }
    }

    // ── 이벤트 ───────────────────────────────────────────────────────

    private fun wireEvents() {
        btnSettings.setOnClickListener { showSettingsPopup() }
        btnMonitor.setOnClickListener { toggleMonitor() }
    }

    /**
     * v1.2 — ⚙ 버튼을 누르면 별도 화면이 아니라 그 버튼 바로 아래에 **둥근 흰색 드롭다운 팝업**을 띄운다.
     * 4줄: 📋 감시 목록 (앱·메일) · ⚙️ 권한 · 세부 설정 · 🔄 펌업 (업데이트) · ☕ 후원하기
     */
    private fun showSettingsPopup() {
        settingsPopup?.dismiss()
        val contentView = LayoutInflater.from(this).inflate(R.layout.popup_settings_menu, null)
        val density = resources.displayMetrics.density
        val popupWidth = (240 * density).toInt()
        val popup = PopupWindow(
            contentView,
            popupWidth,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        )
        popup.isOutsideTouchable = true
        popup.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        popup.elevation = 12f * density
        val ids = listOf(R.id.menuWatch, R.id.menuDetail, R.id.menuUpdate, R.id.menuSupport)
        ids.forEachIndexed { index, id ->
            val panel = UiPolicy.MENU_ORDER.getOrNull(index) ?: return@forEachIndexed
            contentView.findViewById<View>(id).setOnClickListener {
                popup.dismiss()
                openSettingsPanel(panel)
            }
        }
        popup.setOnDismissListener { settingsPopup = null }
        settingsPopup = popup
        // ⚙ 버튼 오른쪽 끝에 맞춰 그 바로 아래(6dp)에 띄운다
        val xOffset = btnSettings.width - popupWidth
        popup.showAsDropDown(btnSettings, xOffset, (6 * density).toInt())
    }

    /** ⚙ 드롭다운에서 고른 설정 패널을 연다 */
    private fun openSettingsPanel(panel: String) {
        try {
            startActivity(SettingsActivity.intent(this, panel))
        } catch (e: ActivityNotFoundException) {
            // v1.3 — 매니페스트 등록 누락 같은 사고가 생겨도 앱 전체가 죽지 않게 잡아 기록한다
            CrashRecorder.append(this, Thread.currentThread().name, e)
            Toast.makeText(this, "설정 화면을 열지 못했습니다 (${e.javaClass.simpleName})", Toast.LENGTH_LONG).show()
        }
    }

    // ── 자동 감시 ON/OFF ─────────────────────────────────────────────

    private fun toggleMonitor() {
        val prefs = AutoPlanRuntime.prefs
        val next = !prefs.autoMonitorEnabled
        prefs.autoMonitorEnabled = next
        refreshUi()
        Toast.makeText(this, MonitorPolicy.toggleToast(next), Toast.LENGTH_SHORT).show()
    }

    // ── 화면 갱신 ────────────────────────────────────────────────────

    private fun refreshUi() {
        val prefs = AutoPlanRuntime.prefs
        val selection = AppSourceFilter.parse(prefs.watchedApps)

        tvHeaderStatus.text = UiPolicy.headerStatus(prefs.autoMonitorEnabled, selection)

        val monitorOn = prefs.autoMonitorEnabled
        tvMonitorStatus.text = MonitorPolicy.isRunningText(monitorOn)
        tvMonitorStatus.setTextColor(col(if (monitorOn) R.color.primary else R.color.stop))
        btnMonitor.text = MonitorPolicy.buttonText(monitorOn)
        applyButtonStyle(btnMonitor, primary = !monitorOn, danger = monitorOn)

        tvWatchSummary.text = "감시: ${UiPolicy.watchSummary(selection)}"
        tvWatchDetail.text = UiPolicy.watchSummaryDetail(selection)
        tvStatusLine.text = prefs.lastStatus.ifBlank { "아직 처리한 메시지가 없습니다" }

        rebuildDetected(selection)
        updateUpdateBanner(bannerRemote)
    }

    private fun rebuildDetected(selection: AppSourceFilter.Selection) {
        scheduleContainer.removeAllViews()
        val workflow = AutoPlanRuntime.workflow
        val pending = workflow.pending
        val history = workflow.history
        tvDetectedCount.text = "확인 대기 ${pending.size}건 · 등록 내역 ${history.count { !it.undone }}건 · 감시 ${UiPolicy.watchSummary(selection)}"

        if (pending.isNotEmpty()) {
            scheduleContainer.addView(
                textView("확인 대기 (${pending.size})", 14f, R.color.primary, bold = true).apply { addTopMargin(this, 10, 0) }
            )
            for (c in pending) scheduleContainer.addView(pendingCard(c))
        }
        val activeHistory = history.take(20)
        if (activeHistory.isNotEmpty()) {
            scheduleContainer.addView(
                textView("등록 내역 (최근 ${activeHistory.size}건)", 14f, R.color.text, bold = true).apply { addTopMargin(this, 12, 0) }
            )
            for (item in activeHistory) scheduleContainer.addView(historyCardView(item))
        }
        if (pending.isEmpty() && activeHistory.isEmpty()) {
            scheduleContainer.addView(
                note("아직 감지된 일정이 없습니다. 카톡·문자·메일 알림이 오면 여기에 후보가 표시됩니다.").apply { addTopMargin(this, 8, 0) }
            )
            scheduleContainer.addView(note("직접 입력 테스트·키워드·대상 캘린더 설정은 오른쪽 위 설정 버튼 → 권한 · 세부 설정에 있습니다."))
        }
    }

    private fun pendingCard(c: PendingCandidate): View {
        val card = innerCard()
        card.addView(textView(c.parsed.title.ifBlank { "일정" }, 15.5f, R.color.text, bold = true))
        card.addView(textView(ScheduleTexts.formatDateTimeRange(c.parsed.startMillis(), c.parsed.endMillis()), 12.5f, R.color.primary_dark))
        card.addView(textView(ScheduleTexts.keywordLine(c.matchedKeyword), 12f, R.color.dim).apply { addTopMargin(this, 4, 0) })
        if (c.parsed.location.isNotBlank()) {
            card.addView(textView(ScheduleTexts.locationLine(c.parsed.location), 12f, R.color.dim))
        }
        card.addView(textView("출처: ${c.sourceLabel}", 12f, R.color.dim))
        val btnRegister = newButton("등록", primary = true, small = true)
        val btnDismiss = newButton("무시", primary = false, small = true)
        btnRegister.setOnClickListener {
            AutoPlanRuntime.confirmPending(c.id)
            Toast.makeText(this, "「${c.parsed.title}」 등록합니다", Toast.LENGTH_SHORT).show()
        }
        btnDismiss.setOnClickListener { AutoPlanRuntime.dismissPending(c.id) }
        card.addView(row(btnRegister, btnDismiss))
        return card
    }

    private fun historyCardView(item: RegisteredSchedule): View {
        val card = innerCard()
        card.addView(textView(item.title.ifBlank { "일정" }, 15.5f, if (item.undone) R.color.dim else R.color.text, bold = true))
        card.addView(textView(ScheduleTexts.formatDateTimeRange(item.startMillis, item.endMillis), 12.5f, R.color.primary_dark))
        if (item.location.isNotBlank()) {
            card.addView(textView(ScheduleTexts.locationLine(item.location), 12f, R.color.dim))
        }
        val keyword = if (item.matchedKeyword.isBlank()) "매칭 키워드: (전체)" else "매칭 키워드: ${item.matchedKeyword}"
        card.addView(textView(keyword, 12f, R.color.dim))
        val meta = buildString {
            append("출처: ${item.sourceLabel.ifBlank { "알림" }}")
            if (item.calendarName.isNotBlank()) append(" · 캘린더: ${item.calendarName}")
        }
        card.addView(textView(meta, 12f, R.color.dim))

        if (item.undone) {
            card.addView(textView("실행취소됨 — 캘린더에서 지운 일정", 12.5f, R.color.stop, bold = true).apply { addTopMargin(this, 6, 0) })
        } else {
            val btnUndo = newButton("실행취소", primary = false, small = true)
            val btnOpen = newButton("캘린더 열기", primary = true, small = true)
            btnUndo.setOnClickListener {
                AutoPlanRuntime.undo(item.id)
                Toast.makeText(this, "「${item.title}」 실행취소 — 캘린더에서 지웁니다", Toast.LENGTH_SHORT).show()
            }
            btnOpen.setOnClickListener {
                val result = CalendarAppOpener.open(this)
                Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show()
            }
            card.addView(row(btnUndo, btnOpen))
        }
        return card
    }

    // ── 공유 시트 · 크래시 안내 ───────────────────────────────────────

    private fun handleShareIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action != Intent.ACTION_SEND) return
        val type = intent.type ?: ""
        if (!type.startsWith("text/")) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (text.isEmpty()) return
        AutoPlanRuntime.sendShared(text)
        Toast.makeText(this, "공유한 글을 처리합니다…", Toast.LENGTH_SHORT).show()
    }

    /** v1.2 — 지난 실행에서 예상치 못한 크래시가 있었다면 원인 요약을 한 번만 보여 준다 (CrashRecorder) */
    private fun showCrashNoticeIfAny() {
        try {
            val log = CrashRecorder.read(this)
            if (log.isBlank()) return
            val summary = CrashRecorder.summaryOf(log)
            val signature = "${log.length}:${log.takeLast(64)}"
            val sp = getSharedPreferences("balni_autoplan_prefs", MODE_PRIVATE)
            if (sp.getString(KEY_LAST_CRASH_NOTICE, "") == signature) return
            sp.edit().putString(KEY_LAST_CRASH_NOTICE, signature).apply()
            AlertDialog.Builder(this)
                .setTitle("지난 실행에서 앱이 비정상 종료되었습니다")
                .setMessage("$summary\n\n설정 → 권한 · 세부 설정 → 자가 크래시 기록에서 자세히 볼 수 있습니다.")
                .setPositiveButton("확인", null)
                .show()
        } catch (_: Exception) {
        }
    }

    // ── 업데이트 ──────────────────────────────────────────────────────

    private fun checkForUpdate(showDialog: Boolean, force: Boolean = true) {
        AutoPlanRuntime.updater.checkAsync(force = force) { result ->
            if (isFinishing || isDestroyed) return@checkAsync
            val remote = result.remote
            bannerRemote = remote
            updateUpdateBanner(remote)
            if (showDialog) showUpdateDialog(result)
        }
    }

    /** 상단 원클릭 업데이트 배너 — 새 버전이 있을 때만 보인다 */
    private fun updateUpdateBanner(remote: ReleaseInfo?) {
        if (!::bannerUpdate.isInitialized) return
        bannerRemote = remote
        val text = UpdatePolicy.bannerText(BuildConfig.VERSION_CODE, remote)
        if (text.isBlank()) {
            bannerUpdate.visibility = View.GONE
        } else {
            tvBannerUpdate.text = "⬆ $text"
            bannerUpdate.visibility = View.VISIBLE
        }
    }

    private fun showUpdateDialog(result: UpdateManager.Check) {
        val remote = result.remote
        if (remote == null) {
            AlertDialog.Builder(this)
                .setTitle("업데이트 확인")
                .setMessage(result.message)
                .setPositiveButton("확인", null)
                .show()
            return
        }
        val phoneNewer = UpdatePolicy.isNewer(remote.versionCode, BuildConfig.VERSION_CODE)
        val glassesVersion = AutoPlanRuntime.prefs.glassesVersionCode
        val glassesBehind = remote.versionCode > 0 && glassesVersion < remote.versionCode
        val message = buildString {
            append("현재 폰 v${BuildConfig.VERSION_NAME} (versionCode ${BuildConfig.VERSION_CODE})\n")
            append("릴리스 ${remote.displayVersion()} (versionCode ${remote.versionCode})\n")
            append(UpdatePolicy.glassesVersionText(glassesVersion, AutoPlanRuntime.prefs.glassesVersionName))
            if (glassesBehind) append(" → 새 안경 앱 있음")
            append("\n\n")
            append(if (phoneNewer) "새 폰 앱이 있습니다 — '폰 업데이트'를 누르면 내려받아 설치합니다." else "폰 앱은 최신입니다.")
            remote.phoneApk?.let { append("\n폰 APK ${mbText(it.size)}") }
            remote.glassesApk?.let { append(" · 안경 APK ${mbText(it.size)}") }
            remote.publishedAt.take(10).takeIf { it.isNotBlank() }?.let { append("\n게시 $it") }
        }
        AlertDialog.Builder(this)
            .setTitle("업데이트 확인")
            .setMessage(message)
            .setPositiveButton(if (phoneNewer) "폰 업데이트" else "폰 최신") { _, _ ->
                if (phoneNewer) promptPhoneUpdate(remote)
            }
            .setNeutralButton("안경 펌업") { _, _ ->
                if (!AutoPlanRuntime.isLinkOn()) {
                    Toast.makeText(this, "먼저 `안경 연결`을 켜세요", Toast.LENGTH_SHORT).show()
                } else {
                    promptGlassesPush()
                }
            }
            .setNegativeButton("닫기", null)
            .show()
    }

    // ── v1.3: 펌업 다운로드 비밀번호 게이트 ──────────────────────────

    /** 폰 업데이트 다운로드 전 — 비밀번호를 맞게 입력해야 [runPhoneUpdate] 를 시작한다 */
    private fun promptPhoneUpdate(remote: ReleaseInfo) {
        UpdatePasswordGate.prompt(this) { runPhoneUpdate(remote) }
    }

    /** 안경 펌업(새 안경 APK 내려받아 전송) 전 — 비밀번호를 맞게 입력해야 시작한다 */
    private fun promptGlassesPush() {
        UpdatePasswordGate.prompt(this) { AutoPlanRuntime.pushGlassesNow() }
    }

    private fun mbText(bytes: Long): String =
        if (bytes <= 0L) "" else String.format(Locale.KOREA, "%.1fMB", bytes / 1024.0 / 1024.0)

    /** 폰 앱 자체 업데이트 — 내려받아 SHA-256 확인 후 설치 화면을 연다 */
    private fun runPhoneUpdate(remote: ReleaseInfo) {
        val asset = remote.phoneApk
        if (asset == null) {
            Toast.makeText(this, "릴리스에 폰 APK 가 없습니다", Toast.LENGTH_LONG).show()
            return
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("폰 앱 업데이트")
            .setMessage("새 버전 내려받는 중… 0%")
            .setCancelable(false)
            .setNegativeButton("취소", null)
            .create()
        dialog.show()
        AutoPlanRuntime.updater.downloadAsync(asset, remote.versionCode, onProgress = { sent, total ->
            runOnUiThread { dialog.setMessage(UpdatePolicy.downloadProgressText(sent, total)) }
        }) { download ->
            dialog.dismiss()
            if (!download.ok || download.file == null) {
                Toast.makeText(this, download.message, Toast.LENGTH_LONG).show()
                return@downloadAsync
            }
            val error = AutoPlanRuntime.updater.install(download.file)
            if (error == null) {
                Toast.makeText(this, "설치 화면에서 '설치'를 눌러 주세요", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, error, Toast.LENGTH_LONG).show()
                if (!AutoPlanRuntime.updater.canInstallPackages()) AutoPlanRuntime.updater.openInstallPermissionSettings()
            }
        }
    }
}
