package com.balni.autoplan.phone

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.balni.autoplan.shared.filter.AppSourceFilter
import com.balni.autoplan.shared.model.CalendarSelection
import com.balni.autoplan.shared.model.DeviceCalendar
import com.balni.autoplan.shared.update.ReleaseInfo
import com.balni.autoplan.shared.update.UpdatePolicy
import java.util.Locale

/**
 * v1.3 — 메인 우측 상단 ⚙ 드롭다운 팝업(popup_settings_menu.xml)에서 고른 설정 화면 하나만 여는 창.
 * (부동산 급매 v1.17 · 내비 v4.4 와 같은 공식)
 *
 *   · PANEL_WATCH   : 📋 감시 목록 (앱·메일) — 카카오톡 · 문자 · 네이버 캘린더 · 네이버 · 네이버 메일 · 지메일 · 전체 앱
 *                     (v1.3 — 기존 저장 항목은 보존하고 메일만 추가, 6개 모두 표시)
 *   · PANEL_DETAIL  : ⚙️ 권한 · 세부 설정 — 캘린더/알림 권한 · 안경 연결 · 키워드 알림 · 대상 캘린더 · 등록 방식 ·
 *                     직접 입력/공유 테스트 · Gemini 무료 키 · 자가 크래시 기록
 *   · PANEL_UPDATE  : 🔄 펌업 (업데이트) — 현재 버전 · 최신 확인 · 폰 업데이트 · 안경 자동 펌업 ·
 *                     v1.3 자동 펌업 항상 켜짐 상태 표시 · 다운로드 전 비밀번호 게이트(UpdatePasswordGate)
 *   · PANEL_SUPPORT : ☕ 후원하기 — 카카오페이 후원 + 후원 링크 변경
 *
 * ※ v1.2 에서는 이 Activity 가 AndroidManifest.xml 에 등록되지 않아 열자마자 ActivityNotFoundException 으로
 *   앱이 종료됐다. v1.3 에서 매니페스트에 등록해 고쳤다.
 */
class SettingsActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PANEL = "panel"
        const val PANEL_WATCH = UiPolicy.PANEL_WATCH
        const val PANEL_DETAIL = UiPolicy.PANEL_DETAIL
        const val PANEL_UPDATE = UiPolicy.PANEL_UPDATE
        const val PANEL_SUPPORT = UiPolicy.PANEL_SUPPORT

        private const val RC_CALENDAR = 310
        private const val RC_BT = 311
        private const val RC_NOTIF = 312

        fun intent(context: Context, panel: String): Intent =
            Intent(context, SettingsActivity::class.java).putExtra(EXTRA_PANEL, panel)
    }

    private lateinit var scroll: ScrollView
    private lateinit var tvTitle: TextView
    private lateinit var panelWatch: LinearLayout
    private lateinit var panelDetail: LinearLayout
    private lateinit var panelUpdate: LinearLayout
    private lateinit var panelSupport: LinearLayout

    private var panel: String = PANEL_WATCH

    // 안경 연결 · 권한
    private lateinit var tvLinkStatus: TextView
    private lateinit var btnLink: Button
    private lateinit var tvCalAccess: TextView
    private lateinit var btnCalPerm: Button
    private lateinit var tvNotifAccess: TextView
    private lateinit var btnNotifAccess: Button

    // 키워드 알림
    private lateinit var switchKeywordAlert: Switch
    private lateinit var tvKeywordNote: TextView
    private lateinit var etInclude: EditText
    private lateinit var etExclude: EditText
    private lateinit var btnSaveKeyword: Button
    private lateinit var tvKeywordSaved: TextView

    // 감시할 앱 (v1.2: 네이버 메일 · 지메일 추가)
    private lateinit var cbKakao: CheckBox
    private lateinit var cbSms: CheckBox
    private lateinit var cbNaverCal: CheckBox
    private lateinit var cbNaver: CheckBox
    private lateinit var cbNaverMail: CheckBox
    private lateinit var cbGmail: CheckBox
    private lateinit var cbAllApps: CheckBox
    private lateinit var tvAppsNote: TextView
    private var appsSuppress = false
    private lateinit var btnSaveApps: Button
    private lateinit var tvAppsSaved: TextView

    // 대상 캘린더
    private lateinit var spinnerCalendar: Spinner
    private lateinit var tvCalendarNote: TextView
    private lateinit var btnRefreshCalendar: Button
    private val spinnerOptions = ArrayList<DeviceCalendar>()
    private var spinnerSuppress = false
    private lateinit var btnSaveCalendar: Button
    private lateinit var tvCalendarSaved: TextView
    private var pendingCalendar: DeviceCalendar? = null
    private var calendarDirty = false

    // 등록 방식 · 직접 입력 · Gemini
    private lateinit var switchAuto: Switch
    private lateinit var tvModeNote: TextView
    private lateinit var etManual: EditText
    private lateinit var etGemini: EditText
    private lateinit var btnSaveGemini: Button
    private lateinit var tvGeminiSaved: TextView

    // 자가 크래시 기록
    private lateinit var tvCrashSummary: TextView

    // 후원
    private lateinit var btnDonate: Button
    private lateinit var btnDonateLink: Button
    private lateinit var tvDonateLink: TextView

    // 업데이트
    private lateinit var tvUpdateStatus: TextView
    private lateinit var btnCheckUpdate: Button
    private lateinit var btnPushGlasses: Button
    private lateinit var tvAutoPushStatus: TextView
    private lateinit var tvVersion: TextView
    private var lastRemote: ReleaseInfo? = null

    /** populateInitialValues 동안 TextWatcher 가 "변경 사항"을 띄우지 않게 한다 */
    private var suppressDirty = false

    private val runtimeListener: () -> Unit = {
        if (!isFinishing && !isDestroyed) refreshUi()
    }

    // ── 생명주기 ──────────────────────────────────────────────────────

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AutoPlanRuntime.init(this)
        panel = intent.getStringExtra(EXTRA_PANEL) ?: PANEL_WATCH
        setContentView(buildRoot())
        applyEdgeToEdge()
        populateInitialValues()
        wireEvents()
        showPanel(panel)
    }

    override fun onResume() {
        super.onResume()
        AutoPlanRuntime.addListener(runtimeListener)
        refreshUi()
        refreshCalendars()
        updateCrashSummary()
        if (panel == PANEL_UPDATE) checkForUpdate(showDialog = false, force = false)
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
        textView(text, 17f, R.color.text, bold = true).apply {
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(6)
            layoutParams = lp
        }

    private fun label(text: String): TextView =
        textView(text, 13f, R.color.dim).apply {
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp(10)
            lp.bottomMargin = dp(2)
            layoutParams = lp
        }

    private fun note(text: String): TextView =
        textView(text, 12f, R.color.dim).apply {
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp(6)
            layoutParams = lp
        }

    private fun saveStatusTextView(): TextView =
        textView("", 12.5f, R.color.primary, bold = true).apply { addTopMargin(this, 8, 0) }

    private fun newEditText(hint: String, multiLine: Boolean = true): EditText =
        EditText(this).apply {
            this.hint = hint
            textSize = 14f
            setTextColor(col(R.color.text))
            setHintTextColor(col(R.color.dim))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(col(R.color.input_bg))
                setStroke(dp(1), col(R.color.divider))
            }
            setPadding(dp(12), dp(10), dp(12), dp(10))
            if (multiLine) {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                minLines = 2
                gravity = Gravity.TOP or Gravity.START
            } else {
                inputType = InputType.TYPE_CLASS_TEXT
                maxLines = 1
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp(4)
            layoutParams = lp
        }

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
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(8)
        layoutParams = lp
    }

    private fun addTopMargin(v: View, topDp: Int, bottomDp: Int = 0) {
        val lp = v.layoutParams as? LinearLayout.LayoutParams
            ?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(topDp)
        lp.bottomMargin = dp(bottomDp)
        v.layoutParams = lp
    }

    private fun permissionRow(labelView: TextView, button: Button): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(labelView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(button, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(8) })
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) }
    }

    private fun switchRow(labelView: TextView, switch: Switch): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(labelView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(switch, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4) }
    }

    // ── 화면 뼈대 ────────────────────────────────────────────────────

    private fun buildRoot(): View {
        scroll = ScrollView(this).apply {
            setBackgroundColor(col(R.color.bg))
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(28))
        }
        scroll.addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // 헤더: 뒤로가기 + 화면 제목
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(12))
        }
        val btnBack = ImageButton(this).apply {
            background = ContextCompat.getDrawable(this@SettingsActivity, R.drawable.bg_icon_button)
            contentDescription = getString(R.string.desc_back)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageResource(R.drawable.ic_arrow_back)
            setOnClickListener { finish() }
        }
        header.addView(btnBack, LinearLayout.LayoutParams(dp(42), dp(42)))
        tvTitle = textView("", 21f, R.color.text, bold = true).apply {
            setPadding(dp(10), 0, 0, 0)
        }
        header.addView(tvTitle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(header)

        panelWatch = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panelDetail = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panelUpdate = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panelSupport = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(panelWatch)
        root.addView(panelDetail)
        root.addView(panelUpdate)
        root.addView(panelSupport)

        buildWatchPanel()
        buildDetailPanel()
        buildUpdatePanel()
        buildSupportPanel()
        return scroll
    }

    private fun showPanel(which: String) {
        panel = which
        val row = UiPolicy.menuRow(which)
        tvTitle.text = if (row != null) "${row.emoji} ${row.label}" else "설정"
        panelWatch.visibility = if (which == PANEL_WATCH) View.VISIBLE else View.GONE
        panelDetail.visibility = if (which == PANEL_DETAIL) View.VISIBLE else View.GONE
        panelUpdate.visibility = if (which == PANEL_UPDATE) View.VISIBLE else View.GONE
        panelSupport.visibility = if (which == PANEL_SUPPORT) View.VISIBLE else View.GONE
        try { scroll.scrollTo(0, 0) } catch (_: Exception) {}
    }

    // ── 📋 감시 목록 (앱·메일) ────────────────────────────────────────

    private fun buildWatchPanel() {
        val card = newCard()
        card.addView(sectionTitle("감시 목록 (앱 · 메일)"))
        // v1.3 — 라벨은 UiPolicy.WATCH_ITEMS(계약 테스트 대상)에서 가져온다
        cbKakao = appCheckBox(UiPolicy.watchItem(AppSourceFilter.Source.KAKAO).label)
        cbSms = appCheckBox(UiPolicy.watchItem(AppSourceFilter.Source.SMS).label)
        cbNaverCal = appCheckBox(UiPolicy.watchItem(AppSourceFilter.Source.NAVER_CALENDAR).label)
        cbNaver = appCheckBox(UiPolicy.watchItem(AppSourceFilter.Source.NAVER).label)
        cbNaverMail = appCheckBox(UiPolicy.watchItem(AppSourceFilter.Source.NAVER_MAIL).label)
        cbGmail = appCheckBox(UiPolicy.watchItem(AppSourceFilter.Source.GMAIL).label)
        cbAllApps = appCheckBox("전체 앱 (모든 앱 알림)")
        for (cb in listOf(cbKakao, cbSms, cbNaverCal, cbNaver, cbNaverMail, cbGmail, cbAllApps)) card.addView(cb)
        tvAppsNote = note("")
        card.addView(tvAppsNote)
        card.addView(note("체크한 앱의 알림만 읽습니다. `전체 앱`을 켜면 모든 앱 알림에서 키워드·일정을 찾습니다. 기본값: 카카오톡 · 문자 · 네이버 캘린더 · 네이버 · 네이버 메일 · 지메일."))
        card.addView(note("v1.3 — v1.1·v1.2에서 저장해 둔 감시 항목(카카오톡·문자·네이버 캘린더·네이버 등)과 직접 바꾼 선택은 그대로 보존되고, 새 메일 두 개(네이버 메일 · 지메일)만 목록 뒤에 추가되었습니다."))
        card.addView(note("메일 알림은 제목·본문에서 날짜·시간·장소와 예약/마감 키워드를 찾습니다. 광고·프로모션(쿠폰·할인·특가·수신거부 …)·요약·인증·보안 알림은 건너뛰고, 같은 메일 알림이 10분 안에 다시 오면 한 번만 처리합니다."))
        btnSaveApps = newButton("설정 저장", primary = true)
        card.addView(row(btnSaveApps))
        tvAppsSaved = saveStatusTextView()
        card.addView(tvAppsSaved)
        panelWatch.addView(card)
    }

    private fun appCheckBox(label: String): CheckBox = CheckBox(this).apply {
        text = label
        textSize = 14f
        setTextColor(col(R.color.text))
    }

    private fun currentSelection(): AppSourceFilter.Selection = AppSourceFilter.Selection(
        kakao = cbKakao.isChecked,
        sms = cbSms.isChecked,
        naverCalendar = cbNaverCal.isChecked,
        naver = cbNaver.isChecked,
        naverMail = cbNaverMail.isChecked,
        gmail = cbGmail.isChecked,
        allApps = cbAllApps.isChecked
    )

    /** `전체 앱`을 켜면 개별 체크박스는 꺼진 상태로 두고, 감시 요약을 보여 준다. */
    private fun updateAppsUi(selection: AppSourceFilter.Selection) {
        val all = selection.allApps
        cbKakao.isEnabled = !all
        cbSms.isEnabled = !all
        cbNaverCal.isEnabled = !all
        cbNaver.isEnabled = !all
        cbNaverMail.isEnabled = !all
        cbGmail.isEnabled = !all
        tvAppsNote.text = "감시 중: ${selection.summary()} · ${UiPolicy.watchSummary(selection)}"
        tvAppsNote.setTextColor(col(R.color.primary_dark))
    }

    private fun onAppsChanged() {
        if (appsSuppress) return
        updateAppsUi(currentSelection())
        if (!suppressDirty) markDirty(tvAppsSaved)
    }

    private fun saveAppsCard() {
        val prefs = AutoPlanRuntime.prefs
        val selection = currentSelection()
        val stored = SettingsPolicy.watchedAppsToStore(selection)
        if (stored == null) {
            Toast.makeText(this, "감시할 앱을 하나 이상 선택해 주세요", Toast.LENGTH_SHORT).show()
            return
        }
        prefs.watchedApps = stored
        updateAppsUi(selection)
        showSaved(tvAppsSaved)
    }

    // ── ⚙️ 권한 · 세부 설정 ──────────────────────────────────────────

    private fun buildDetailPanel() {
        // 권한
        val permCard = newCard()
        permCard.addView(sectionTitle("권한"))
        tvCalAccess = textView("캘린더 권한: 확인 중", 13f, R.color.dim)
        btnCalPerm = newButton("캘린더 권한", primary = false, small = true)
        permCard.addView(permissionRow(tvCalAccess, btnCalPerm))
        tvNotifAccess = textView("알림 접근: 확인 중", 13f, R.color.dim)
        btnNotifAccess = newButton("알림 접근 설정", primary = false, small = true)
        permCard.addView(permissionRow(tvNotifAccess, btnNotifAccess))
        permCard.addView(note("알림 접근을 켜야 카톡·문자·메일 알림을 읽습니다. 캘린더 권한을 허용하면 기기에 동기화된 쓰기 가능 캘린더에 일정을 등록합니다."))
        panelDetail.addView(permCard)

        // 안경 연결
        val linkCard = newCard()
        linkCard.addView(sectionTitle("안경 연결"))
        tvLinkStatus = textView("● 안경 미연결", 14.5f, R.color.text, bold = true)
        linkCard.addView(tvLinkStatus)
        btnLink = newButton("안경 연결", primary = true)
        linkCard.addView(row(btnLink))
        linkCard.addView(note("안경은 블루투스 이름 ${GlassesLink.GLASSES_BT_NAME} 로 페어링되어 있습니다. 안경의 Balni 오토플랜 앱을 켜면 자동으로 붙습니다."))
        panelDetail.addView(linkCard)

        // 키워드 알림
        val filterCard = newCard()
        filterCard.addView(sectionTitle("키워드 알림"))
        val kwLabel = textView("키워드 알림", 15f, R.color.text, bold = true)
        switchKeywordAlert = Switch(this)
        filterCard.addView(switchRow(kwLabel, switchKeywordAlert))
        tvKeywordNote = note("")
        filterCard.addView(tvKeywordNote)
        filterCard.addView(label("포함 키워드 (쉼표 · 하이픈 · 줄바꿈으로 여러 개)"))
        etInclude = newEditText("예: 생일, 약속, 모임, 예약")
        filterCard.addView(etInclude)
        filterCard.addView(label("제외 키워드"))
        etExclude = newEditText("예: 광고, 홍보")
        filterCard.addView(etExclude)
        filterCard.addView(note("포함 키워드가 맞는 알림이 오면 폰·안경으로 알려 줍니다. 날짜·시간이 있으면 캘린더에도 등록합니다. · 하이픈(-)은 키워드 구분자입니다. 메일은 예약·마감·접수·신청·확정·발권 같은 예약/마감 키워드도 함께 봅니다."))
        btnSaveKeyword = newButton("설정 저장", primary = true)
        filterCard.addView(row(btnSaveKeyword))
        tvKeywordSaved = saveStatusTextView()
        filterCard.addView(tvKeywordSaved)
        panelDetail.addView(filterCard)

        // 대상 캘린더
        val calendarCard = newCard()
        calendarCard.addView(sectionTitle("대상 캘린더"))
        spinnerCalendar = Spinner(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(col(R.color.input_bg))
                setStroke(dp(1), col(R.color.divider))
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48))
            lp.topMargin = dp(4)
            layoutParams = lp
        }
        calendarCard.addView(spinnerCalendar)
        tvCalendarNote = note("기기에 동기화된 쓰기 가능한 캘린더(ACCESS_LEVEL 500 이상)만 표시합니다 — 구글 캘린더, 삼성/로컬 캘린더 등.")
        calendarCard.addView(tvCalendarNote)
        btnRefreshCalendar = newButton("캘린더 목록 새로고침", primary = false)
        calendarCard.addView(row(btnRefreshCalendar))
        btnSaveCalendar = newButton("설정 저장", primary = true)
        calendarCard.addView(row(btnSaveCalendar))
        tvCalendarSaved = saveStatusTextView()
        calendarCard.addView(tvCalendarSaved)
        panelDetail.addView(calendarCard)

        // 등록 방식
        val modeCard = newCard()
        modeCard.addView(sectionTitle("등록 방식"))
        val swLabel = textView("자동 등록", 15f, R.color.text, bold = true)
        switchAuto = Switch(this)
        modeCard.addView(switchRow(swLabel, switchAuto))
        tvModeNote = note("")
        modeCard.addView(tvModeNote)
        panelDetail.addView(modeCard)

        // 직접 입력 · 공유 시트
        val manualCard = newCard()
        manualCard.addView(sectionTitle("직접 입력 · 공유 시트 테스트"))
        etManual = newEditText("예: 내일 오후 3시 강남역에서 치과 예약 있어요")
        manualCard.addView(etManual)
        val btnManual = newButton("테스트 메시지 처리", primary = true)
        manualCard.addView(row(btnManual))
        manualCard.addView(note("다른 앱에서 글을 공유 → Balni 오토플랜으로 보내도 같은 방식으로 처리됩니다."))
        panelDetail.addView(manualCard)
        btnManual.setOnClickListener {
            val text = etManual.text.toString().trim()
            if (text.isEmpty()) {
                Toast.makeText(this, "테스트할 메시지를 입력해 주세요", Toast.LENGTH_SHORT).show()
            } else {
                AutoPlanRuntime.sendManual(text)
                Toast.makeText(this, "메시지를 처리합니다…", Toast.LENGTH_SHORT).show()
            }
        }

        // 선택형 Gemini 키
        val geminiCard = newCard()
        geminiCard.addView(sectionTitle("Gemini 무료 API 키 (선택)"))
        etGemini = newEditText("비워 두면 온디바이스 파서만 사용", multiLine = false).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        geminiCard.addView(etGemini)
        geminiCard.addView(note("본인 무료 Gemini API 키를 넣으면 모호한 문장(날짜 추정 등)만 Google Gemini로 보강합니다. 실패하면 온디바이스 결과로 폴백합니다. 키는 이 휴대폰에만 저장되며 소스·APK·저장소에 들어가지 않습니다. (무료 한도 내)"))
        btnSaveGemini = newButton("설정 저장", primary = true)
        geminiCard.addView(row(btnSaveGemini))
        tvGeminiSaved = saveStatusTextView()
        geminiCard.addView(tvGeminiSaved)
        panelDetail.addView(geminiCard)

        // 자가 크래시 기록 (v1.2 — CrashRecorder)
        val crashCard = newCard()
        crashCard.addView(sectionTitle("자가 크래시 기록"))
        tvCrashSummary = textView(CrashRecorder.summary(this), 13f, R.color.dim)
        crashCard.addView(tvCrashSummary)
        val btnCrashView = newButton("기록 보기", primary = false, small = true)
        val btnCrashClear = newButton("기록 지우기", primary = false, small = true)
        crashCard.addView(row(btnCrashView, btnCrashClear))
        crashCard.addView(note("앱이 예외로 비정상 종료되면 원인을 이 휴대폰(앱 내부 저장소)에만 기록합니다. 서버로 보내지 않습니다."))
        panelDetail.addView(crashCard)
        btnCrashView.setOnClickListener { showCrashLogDialog() }
        btnCrashClear.setOnClickListener {
            CrashRecorder.clear(this)
            updateCrashSummary()
            Toast.makeText(this, "크래시 기록을 지웠습니다", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateCrashSummary() {
        if (!::tvCrashSummary.isInitialized) return
        tvCrashSummary.text = CrashRecorder.summary(this)
    }

    private fun showCrashLogDialog() {
        val log = CrashRecorder.read(this)
        val message = if (log.isBlank()) "기록된 오류가 없습니다." else log.takeLast(4000)
        AlertDialog.Builder(this)
            .setTitle("자가 크래시 기록")
            .setMessage(message)
            .setPositiveButton("확인", null)
            .show()
    }

    private fun keywordNoteText(on: Boolean): String =
        if (on) {
            "켜짐 — 포함 키워드에 맞는 알림이 오면 폰·안경으로 알려 줍니다. 날짜·시간이 있으면 캘린더에 등록하고, 없어도 키워드 알림만 보여 줍니다."
        } else {
            "꺼짐 — 포함 키워드는 쓰지 않고 날짜+시간이 있는 메시지만 일정으로 처리합니다."
        }

    private fun modeNoteText(auto: Boolean): String =
        if (auto) {
            "켜짐 — 일정을 찾으면 선택한 캘린더에 바로 등록합니다."
        } else {
            "꺼짐 — 「확인 후 등록」: 메인 화면의 확인 대기 카드에서 [등록]을 눌러야 캘린더에 들어갑니다."
        }

    // ── 🔄 펌업 (업데이트) ───────────────────────────────────────────

    private fun buildUpdatePanel() {
        val updateCard = newCard()
        updateCard.addView(sectionTitle("앱 정보 · 업데이트"))
        tvUpdateStatus = textView("최신 버전 사용 중 (v${BuildConfig.VERSION_NAME})", 14f, R.color.text)
        updateCard.addView(tvUpdateStatus)
        btnCheckUpdate = newButton("업데이트 확인 · 자동 펌업", primary = true)
        updateCard.addView(row(btnCheckUpdate))
        btnPushGlasses = newButton("안경 자동 펌업", primary = false)
        updateCard.addView(row(btnPushGlasses))
        // v1.3 — 자동 펌업은 항상 켜짐(사용자 지시: 모든 앱에 항상 설정)이라 토글 대신 상태를 명확히 보여 준다
        tvAutoPushStatus = textView(UpdatePolicy.autoPushStatusText(), 13f, R.color.primary_dark, bold = true).apply {
            addTopMargin(this, 10, 0)
        }
        updateCard.addView(tvAutoPushStatus)
        tvVersion = textView("v${BuildConfig.VERSION_NAME} (versionCode ${BuildConfig.VERSION_CODE}) · 개인 개발·테스트용 빌드", 12f, R.color.dim).apply {
            addTopMargin(this, 12, 0)
        }
        updateCard.addView(tvVersion)
        updateCard.addView(note("v1.3 — 폰·안경 펌업 다운로드를 시작할 때는 4자리 비밀번호를 입력해야 합니다(매번 공란 · 숫자 마스킹 · 자동채우기/저장 없음 · 솔트+SHA-256 해시로만 검증). 틀리면 내려받지 않고, 자동 펌업은 이미 받아 둔 APK 만 자동 전송합니다."))
        updateCard.addView(note("릴리스의 sha256.txt 와 내려받은 APK 해시가 같을 때만 설치합니다. 새 버전이 있으면 메인 화면 맨 위 배너로도 알려 줍니다."))
        panelUpdate.addView(updateCard)
    }

    // ── ☕ 후원하기 ──────────────────────────────────────────────────

    private fun buildSupportPanel() {
        val donateCard = newCard()
        donateCard.addView(sectionTitle(DonationPolicy.TITLE))
        donateCard.addView(note("무료로 만든 Balni 오토플랜이 도움이 되었다면 커피 한 잔으로 응원해 주세요. 버튼을 누르면 1,000원 / 2,000원 중 고를 수 있고, 고른 금액은 카카오페이 화면에서 확인합니다. 버튼을 길게 누르면 후원 링크를 바꿀 수 있습니다."))
        tvDonateLink = textView("", 12f, R.color.dim).apply { addTopMargin(this, 6, 0) }
        donateCard.addView(tvDonateLink)
        btnDonate = newButton(DonationPolicy.BUTTON_TEXT, primary = true)
        btnDonate.setOnLongClickListener {
            showDonateLinkDialog()
            true
        }
        donateCard.addView(row(btnDonate))
        btnDonateLink = newButton("후원 링크 변경", primary = false, small = true)
        donateCard.addView(row(btnDonateLink))
        donateCard.addView(note("수집한 알림·문자·메일 내용은 이 휴대폰 안에서만 처리합니다. (Gemini 무료 API 키를 넣은 경우 모호한 문장만 Google Gemini로 전송) 비공식 크롤링·스크래핑 없음 · 개인 개발·테스트용 빌드."))
        panelSupport.addView(donateCard)
    }

    // ── 초기값 · 이벤트 ──────────────────────────────────────────────

    private fun populateInitialValues() {
        val prefs = AutoPlanRuntime.prefs
        suppressDirty = true
        etInclude.setText(prefs.includeKeywords)
        etExclude.setText(prefs.excludeKeywords)
        etGemini.setText(prefs.geminiApiKey)
        suppressDirty = false
        switchKeywordAlert.isChecked = prefs.keywordAlertOn
        switchAuto.isChecked = prefs.autoRegister
        tvAutoPushStatus.text = UpdatePolicy.autoPushStatusText()
        tvModeNote.text = modeNoteText(prefs.autoRegister)
        tvKeywordNote.text = keywordNoteText(prefs.keywordAlertOn)
        pendingCalendar = null
        calendarDirty = false
        refreshDonateLinkText()

        val selection = AppSourceFilter.parse(prefs.watchedApps)
        appsSuppress = true
        cbKakao.isChecked = selection.kakao
        cbSms.isChecked = selection.sms
        cbNaverCal.isChecked = selection.naverCalendar
        cbNaver.isChecked = selection.naver
        cbNaverMail.isChecked = selection.naverMail
        cbGmail.isChecked = selection.gmail
        cbAllApps.isChecked = selection.allApps
        appsSuppress = false
        updateAppsUi(selection)
    }

    private fun wireEvents() {
        val prefs = AutoPlanRuntime.prefs

        etInclude.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (!suppressDirty) markDirty(tvKeywordSaved)
            }
        })
        etExclude.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (!suppressDirty) markDirty(tvKeywordSaved)
            }
        })
        etGemini.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (!suppressDirty) markDirty(tvGeminiSaved)
            }
        })

        switchKeywordAlert.setOnCheckedChangeListener { _, checked ->
            prefs.keywordAlertOn = checked
            AutoPlanRuntime.reloadConfig()
            tvKeywordNote.text = keywordNoteText(checked)
        }

        val appsListener = CompoundButton.OnCheckedChangeListener { _, _ -> onAppsChanged() }
        cbKakao.setOnCheckedChangeListener(appsListener)
        cbSms.setOnCheckedChangeListener(appsListener)
        cbNaverCal.setOnCheckedChangeListener(appsListener)
        cbNaver.setOnCheckedChangeListener(appsListener)
        cbNaverMail.setOnCheckedChangeListener(appsListener)
        cbGmail.setOnCheckedChangeListener(appsListener)
        cbAllApps.setOnCheckedChangeListener(appsListener)

        switchAuto.setOnCheckedChangeListener { _, checked ->
            prefs.autoRegister = checked
            AutoPlanRuntime.reloadConfig()
            tvModeNote.text = modeNoteText(checked)
        }

        spinnerCalendar.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (spinnerSuppress) return
                val calendar = spinnerOptions.getOrNull(position) ?: return
                // 프로그램이 채운 선택(저장된 대상과 같음)으로는 "변경 사항"을 띄우지 않는다
                if (calendarDirty) {
                    if (pendingCalendar?.id == calendar.id) return
                } else if (calendar.id == prefs.calendarId) {
                    return
                }
                // 고른 캘린더는 [설정 저장]을 눌러야 적용된다
                pendingCalendar = calendar
                calendarDirty = true
                if (!suppressDirty) markDirty(tvCalendarSaved)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        btnLink.setOnClickListener {
            if (AutoPlanRuntime.isLinkOn()) {
                AutoPlanRuntime.stopLink(this)
                Toast.makeText(this, "안경 연결을 끊었습니다", Toast.LENGTH_SHORT).show()
            } else {
                if (!ensureBluetoothPermission()) {
                    Toast.makeText(this, "블루투스 권한을 허용한 뒤 다시 눌러 주세요", Toast.LENGTH_LONG).show()
                } else {
                    AutoPlanRuntime.startLink(this)
                    Toast.makeText(this, "안경 연결 대기 시작 — 안경의 Balni 오토플랜 앱을 켜세요", Toast.LENGTH_LONG).show()
                }
            }
            refreshUi()
        }

        btnCalPerm.setOnClickListener { requestCalendarPermissions() }
        btnNotifAccess.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), RC_NOTIF)
            }
            try {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            } catch (e: Exception) {
                Toast.makeText(this, "알림 접근 설정을 열지 못했습니다: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }

        btnRefreshCalendar.setOnClickListener {
            if (!AutoPlanRuntime.hasCalendarPermission()) {
                requestCalendarPermissions()
            } else {
                AutoPlanRuntime.ensureDefaultCalendarAsync()
                refreshCalendars()
                refreshUi()
                Toast.makeText(this, "캘린더 목록을 새로 읽었습니다", Toast.LENGTH_SHORT).show()
            }
        }

        btnCheckUpdate.setOnClickListener { checkForUpdate(showDialog = true, force = true) }
        btnPushGlasses.setOnClickListener {
            if (!AutoPlanRuntime.isLinkOn()) {
                Toast.makeText(this, "먼저 ⚙️ 권한 · 세부 설정의 `안경 연결`을 켜세요", Toast.LENGTH_SHORT).show()
            } else {
                promptGlassesPush()
            }
        }

        btnSaveKeyword.setOnClickListener { saveKeywordCard() }
        btnSaveApps.setOnClickListener { saveAppsCard() }
        btnSaveCalendar.setOnClickListener { saveCalendarCard() }
        btnSaveGemini.setOnClickListener { saveGeminiCard() }
        btnDonate.setOnClickListener { showDonateDialog() }
        btnDonateLink.setOnClickListener { showDonateLinkDialog() }
    }

    // ── 권한 ─────────────────────────────────────────────────────────

    private fun isNotificationAccessGranted(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return enabled.split(':').any { it.contains(packageName) }
    }

    private fun requestCalendarPermissions() {
        val needed = ArrayList<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.READ_CALENDAR)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_CALENDAR) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.WRITE_CALENDAR)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) needed.add(Manifest.permission.POST_NOTIFICATIONS)
        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), RC_CALENDAR)
        } else {
            AutoPlanRuntime.ensureDefaultCalendarAsync()
            refreshCalendars()
            refreshUi()
        }
    }

    private fun ensureBluetoothPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val needed = ArrayList<String>()
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.BLUETOOTH_CONNECT)
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.BLUETOOTH_SCAN)
            if (needed.isNotEmpty()) {
                ActivityCompat.requestPermissions(this, needed.toTypedArray(), RC_BT)
                return false
            }
        }
        return true
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            RC_CALENDAR -> {
                AutoPlanRuntime.ensureDefaultCalendarAsync()
                refreshCalendars()
                refreshUi()
            }
            RC_BT -> {
                val connectGranted = permissions.indices.any {
                    permissions[it] == Manifest.permission.BLUETOOTH_CONNECT &&
                        grantResults.getOrNull(it) == PackageManager.PERMISSION_GRANTED
                }
                if (connectGranted && !AutoPlanRuntime.isLinkOn()) {
                    AutoPlanRuntime.startLink(this)
                }
                refreshUi()
            }
            RC_NOTIF -> refreshUi()
        }
    }

    // ── 화면 갱신 ────────────────────────────────────────────────────

    private fun refreshUi() {
        val prefs = AutoPlanRuntime.prefs

        // 안경 연결 상태
        val linkOn = AutoPlanRuntime.isLinkOn()
        val clients = AutoPlanRuntime.linkClientCount()
        tvLinkStatus.text = when {
            clients > 0 -> "● 안경 연결됨 (${clients}대) · ${GlassesLink.GLASSES_BT_NAME}"
            linkOn -> "● 안경 연결 대기 중 — 안경 앱을 켜면 연결됩니다"
            else -> "● 안경 미연결"
        }
        tvLinkStatus.setTextColor(col(if (clients > 0) R.color.primary else if (linkOn) R.color.primary_dark else R.color.dim))
        btnLink.text = if (linkOn) "연결 중지" else "안경 연결"
        applyButtonStyle(btnLink, primary = !linkOn, danger = linkOn)

        // 권한 상태
        val calOk = AutoPlanRuntime.hasCalendarPermission()
        tvCalAccess.text = if (calOk) "캘린더 권한: 허용됨" else "캘린더 권한: 필요"
        tvCalAccess.setTextColor(col(if (calOk) R.color.primary else R.color.stop))
        btnCalPerm.visibility = if (calOk) View.GONE else View.VISIBLE
        btnCalPerm.text = "캘린더 권한 허용"

        val notifOk = isNotificationAccessGranted()
        tvNotifAccess.text = if (notifOk) "알림 접근: 켜짐" else "알림 접근: 꺼짐 — 카톡·문자·메일 자동 수집에 필요"
        tvNotifAccess.setTextColor(col(if (notifOk) R.color.primary else R.color.stop))

        switchAuto.isChecked = prefs.autoRegister
        tvModeNote.text = modeNoteText(prefs.autoRegister)
        tvAutoPushStatus.text = UpdatePolicy.autoPushStatusText()
        switchKeywordAlert.isChecked = prefs.keywordAlertOn
        tvKeywordNote.text = keywordNoteText(prefs.keywordAlertOn)
        updateAppsUi(currentSelection())

        if (lastRemote == null) {
            tvUpdateStatus.text = "최신 버전 사용 중 (v${BuildConfig.VERSION_NAME})"
        } else {
            tvUpdateStatus.text = UpdatePolicy.phoneStatusText(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME, lastRemote)
        }
        refreshDonateLinkText()
    }

    private fun refreshCalendars() {
        if (!::spinnerCalendar.isInitialized) return
        val prefs = AutoPlanRuntime.prefs
        val hadPermission = AutoPlanRuntime.hasCalendarPermission()
        val list = if (hadPermission) AutoPlanRuntime.listWritableCalendars() else emptyList()
        spinnerOptions.clear()
        spinnerOptions.addAll(list)
        spinnerSuppress = true
        val adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_item, list.map { it.label() }
        ).apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        spinnerCalendar.adapter = adapter
        var idx = if (calendarDirty && pendingCalendar != null) {
            list.indexOfFirst { it.id == pendingCalendar?.id }
        } else {
            list.indexOfFirst { it.id == prefs.calendarId }
        }
        if (!calendarDirty && idx < 0 && list.isNotEmpty()) {
            val picked = CalendarSelection.pickDefault(list, prefs.calendarId.takeIf { it > 0 })
            if (picked != null) {
                idx = list.indexOfFirst { it.id == picked.id }
                if (idx >= 0) spinnerCalendar.setSelection(idx)
                AutoPlanRuntime.selectCalendar(picked)
            }
        } else if (idx >= 0) {
            spinnerCalendar.setSelection(idx)
        }
        spinnerSuppress = false
        tvCalendarNote.text = when {
            !hadPermission -> "캘린더 권한을 허용하면 기기에 동기화된 캘린더가 여기에 표시됩니다."
            list.isEmpty() -> "쓰기 가능한 캘린더가 없습니다 — 기기 캘린더 앱에서 계정 동기화를 확인해 주세요."
            else -> "쓰기 가능한 캘린더 ${list.size}개 (ACCESS_LEVEL 500 이상) — 지금 대상: ${prefs.calendarName.ifBlank { "미선택" }}"
        }
    }

    // ── 설정 저장 ────────────────────────────────────────────────────

    private fun markDirty(tv: TextView) {
        tv.text = SettingsPolicy.DIRTY_MESSAGE
        tv.setTextColor(col(R.color.dim))
    }

    private fun showSaved(tv: TextView) {
        tv.text = SettingsPolicy.savedText()
        tv.setTextColor(col(R.color.primary))
        Toast.makeText(this, SettingsPolicy.SAVED_MESSAGE, Toast.LENGTH_SHORT).show()
    }

    private fun saveKeywordCard() {
        val prefs = AutoPlanRuntime.prefs
        prefs.includeKeywords = SettingsPolicy.normalizeInclude(etInclude.text.toString())
        prefs.excludeKeywords = SettingsPolicy.normalizeExclude(etExclude.text.toString())
        AutoPlanRuntime.reloadConfig()
        showSaved(tvKeywordSaved)
    }

    private fun saveCalendarCard() {
        val calendar = pendingCalendar
            ?: spinnerOptions.getOrNull(spinnerCalendar.selectedItemPosition)
        if (calendar == null || !SettingsPolicy.canSaveCalendar(calendar.id)) {
            Toast.makeText(this, "대상 캘린더를 먼저 불러와 선택해 주세요", Toast.LENGTH_SHORT).show()
            return
        }
        AutoPlanRuntime.selectCalendar(calendar)
        pendingCalendar = calendar
        calendarDirty = false
        showSaved(tvCalendarSaved)
    }

    private fun saveGeminiCard() {
        AutoPlanRuntime.prefs.geminiApiKey = SettingsPolicy.normalizeGeminiKey(etGemini.text.toString())
        showSaved(tvGeminiSaved)
    }

    // ── 후원 (카카오페이) ────────────────────────────────────────────

    private fun showDonateDialog() {
        val prefs = AutoPlanRuntime.prefs
        val labels = DonationPolicy.choiceLabels().toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(DonationPolicy.TITLE)
            .setItems(labels) { _, which ->
                val amount = DonationPolicy.AMOUNTS.getOrNull(which) ?: return@setItems
                if (!DonationPolicy.isAllowedAmount(amount)) return@setItems
                prefs.lastDonateAmount = amount
                Toast.makeText(this, DonationPolicy.confirmMessage(amount), Toast.LENGTH_SHORT).show()
                openDonateLink(DonationPolicy.resolveLink(prefs.donateLink))
            }
            .setNegativeButton("닫기", null)
            .show()
    }

    private fun openDonateLink(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            Toast.makeText(this, "후원 링크를 열 수 없습니다: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun showDonateLinkDialog() {
        val prefs = AutoPlanRuntime.prefs
        val input = newEditText("https://... (카카오페이·토스 송금 링크)", multiLine = false).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(prefs.donateLink)
            setSelection(text.length)
        }
        AlertDialog.Builder(this)
            .setTitle("후원 링크 변경")
            .setMessage("기본값은 Balni 내비·부동산 앱과 같은 카카오페이 송금 링크입니다. 다른 카카오페이·토스 송금 링크로 바꿀 수 있으며, 입력한 링크는 이 휴대폰에만 저장됩니다.")
            .setView(input)
            .setPositiveButton("저장") { _, _ ->
                val normalized = DonationPolicy.normalizeLink(input.text.toString())
                if (normalized == null) {
                    Toast.makeText(this, "http:// 또는 https://로 시작하는 주소를 입력해 주세요", Toast.LENGTH_SHORT).show()
                } else {
                    prefs.donateLink = normalized
                    refreshDonateLinkText()
                    Toast.makeText(this, "후원 링크를 저장했습니다", Toast.LENGTH_SHORT).show()
                }
            }
            .setNeutralButton("기본값으로") { _, _ ->
                prefs.donateLink = DonationPolicy.DEFAULT_LINK
                refreshDonateLinkText()
                Toast.makeText(this, "기본 카카오페이 링크로 되돌렸습니다", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun refreshDonateLinkText() {
        if (!::tvDonateLink.isInitialized) return
        tvDonateLink.text = DonationPolicy.linkSummary(AutoPlanRuntime.prefs.donateLink)
    }

    // ── 업데이트 ──────────────────────────────────────────────────────

    private fun checkForUpdate(showDialog: Boolean, force: Boolean = true) {
        if (showDialog) tvUpdateStatus.text = "업데이트 확인 중…"
        AutoPlanRuntime.updater.checkAsync(force = force) { result ->
            if (isFinishing || isDestroyed) return@checkAsync
            val remote = result.remote
            lastRemote = remote
            tvUpdateStatus.text = UpdatePolicy.phoneStatusText(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME, remote)
            if (showDialog) showUpdateDialog(result)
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
                    Toast.makeText(this, "먼저 ⚙️ 권한 · 세부 설정의 `안경 연결`을 켜세요", Toast.LENGTH_SHORT).show()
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
        UpdatePasswordGate.prompt(this) {
            AutoPlanRuntime.pushGlassesNow()
            Toast.makeText(this, "안경 앱을 보냅니다 — 진행률은 메인 상태줄에 표시됩니다", Toast.LENGTH_LONG).show()
        }
    }

    private fun mbText(bytes: Long): String =
        if (bytes <= 0L) "" else String.format(Locale.KOREA, "%.1fMB", bytes / 1024.0 / 1024.0)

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

    // ── edge-to-edge ─────────────────────────────────────────────────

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
}
