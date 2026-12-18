package com.balni.autoplan.phone

import android.Manifest
import android.app.AlertDialog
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
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.balni.autoplan.shared.filter.AppSourceFilter
import com.balni.autoplan.shared.model.CalendarSelection
import com.balni.autoplan.shared.model.DeviceCalendar
import com.balni.autoplan.shared.model.PendingCandidate
import com.balni.autoplan.shared.model.RegisteredSchedule
import com.balni.autoplan.shared.text.ScheduleTexts
import com.balni.autoplan.shared.update.ReleaseInfo
import com.balni.autoplan.shared.update.UpdatePolicy
import java.util.Locale

/**
 * Balni 오토플랜 폰 앱 화면.
 *  ① 안경 연결·권한 상태 ② 키워드 필터 ③ 대상 캘린더 ④ 자동/확인 후 등록
 *  ⑤ 직접 입력·공유 테스트 ⑥ 선택형 Gemini 키 ⑦ 등록 내역(실행취소·캘린더 열기) ⑧ 업데이트
 */
class MainActivity : AppCompatActivity() {

    companion object {
        private const val RC_CALENDAR = 300
        private const val RC_BT = 301
        private const val RC_NOTIF = 302
    }

    private lateinit var root: LinearLayout

    // 상태
    private lateinit var tvLinkStatus: TextView
    private lateinit var btnLink: Button

    // 자동 감시 (v1.1)
    private lateinit var tvMonitorStatus: TextView
    private lateinit var btnMonitor: Button

    // 업데이트 배너 (v1.1)
    private lateinit var bannerUpdate: LinearLayout
    private lateinit var tvBannerUpdate: TextView
    private var bannerRemote: ReleaseInfo? = null
    private lateinit var tvCalAccess: TextView
    private lateinit var btnCalPerm: Button
    private lateinit var tvNotifAccess: TextView
    private lateinit var btnNotifAccess: Button
    private lateinit var tvStatusLine: TextView

    // 키워드 알림
    private lateinit var switchKeywordAlert: Switch
    private lateinit var tvKeywordNote: TextView
    private lateinit var etInclude: EditText
    private lateinit var etExclude: EditText
    private lateinit var btnSaveKeyword: Button
    private lateinit var tvKeywordSaved: TextView

    // 감시할 앱
    private lateinit var cbKakao: CheckBox
    private lateinit var cbSms: CheckBox
    private lateinit var cbNaverCal: CheckBox
    private lateinit var cbNaver: CheckBox
    private lateinit var cbAllApps: CheckBox
    private lateinit var tvAppsNote: TextView
    private var appsSuppress = false
    private lateinit var btnSaveApps: Button
    private lateinit var tvAppsSaved: TextView

    // 캘린더
    private lateinit var spinnerCalendar: Spinner
    private lateinit var tvCalendarNote: TextView
    private lateinit var btnRefreshCalendar: Button
    private val spinnerOptions = ArrayList<DeviceCalendar>()
    private var spinnerSuppress = false
    private lateinit var btnSaveCalendar: Button
    private lateinit var tvCalendarSaved: TextView
    private var pendingCalendar: DeviceCalendar? = null
    private var calendarDirty = false

    // 등록 방식
    private lateinit var switchAuto: Switch
    private lateinit var tvModeNote: TextView
    private lateinit var pendingContainer: LinearLayout

    // 직접 입력 · Gemini
    private lateinit var etManual: EditText
    private lateinit var etGemini: EditText
    private lateinit var btnSaveGemini: Button
    private lateinit var tvGeminiSaved: TextView

    // 후원 (v1.1)
    private lateinit var btnDonate: Button
    private lateinit var btnDonateLink: Button
    private lateinit var tvDonateLink: TextView

    /** populateInitialValues 동안 TextWatcher 가 "변경 사항"을 띄우지 않게 한다 */
    private var suppressDirty = false

    // 등록 내역
    private lateinit var historyContainer: LinearLayout

    // 업데이트
    private lateinit var tvUpdateStatus: TextView
    private lateinit var btnCheckUpdate: Button
    private lateinit var btnPushGlasses: Button
    private lateinit var checkAutoPush: CheckBox
    private lateinit var tvVersion: TextView
    private var lastRemote: ReleaseInfo? = null

    private val runtimeListener: () -> Unit = {
        if (!isFinishing && !isDestroyed) {
            refreshUi()
            refreshCalendars()
        }
    }

    // ── 생명주기 ──────────────────────────────────────────────────────

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AutoPlanRuntime.init(this)
        setContentView(buildRoot())
        populateInitialValues()
        wireEvents()
        handleShareIntent(intent)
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
        refreshCalendars()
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

    // ── 화면 만들기 ──────────────────────────────────────────────────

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

    /** 카드별 `[설정 저장]` 결과 문구 — "✓ 설정이 저장되었습니다" (v1.1) */
    private fun saveStatusTextView(): TextView =
        textView("", 12.5f, R.color.primary, bold = true).apply {
            addTopMargin(this, 8, 0)
        }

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
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                if (primary || danger) {
                    setColor(col(if (danger) R.color.stop else R.color.primary))
                } else {
                    setColor(Color.WHITE)
                    setStroke(dp(1), col(R.color.primary))
                }
            }
            setTextColor(if (primary || danger) Color.WHITE else col(R.color.primary))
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

    private fun row(vararg views: View, weight: Boolean = true): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        for (v in views) {
            if (weight && v.layoutParams == null) {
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

    /** 상태줄 + 작은 버튼 한 줄 — 왼쪽 글이 남는 폭을 차지하고 버튼은 내용만큼 */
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

    /** 라벨 + 오른쪽 스위치 한 줄 */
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

    private fun buildRoot(): View {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(col(R.color.bg))
            isFillViewport = true
        }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(28))
        }
        scroll.addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // 헤더
        root.addView(textView("Balni 오토플랜", 30f, R.color.text, bold = true))
        root.addView(textView("카톡·문자 일정을 찾아 캘린더에 자동 등록 · 로키드 안경 HUD 알림", 13f, R.color.dim).apply {
            addTopMargin(this, 2, 14)
        })

        // 🔔 새 버전 알림 배너 — 앱 실행 시 apk-latest 확인 → 새 버전이면 원클릭 업데이트 (v1.1)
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
                runPhoneUpdate(remote)
            }
        }
        tvBannerUpdate = textView("", 14f, R.color.text, bold = true).apply { setTextColor(Color.WHITE) }
        bannerUpdate.addView(tvBannerUpdate, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bannerUpdate.addView(textView("›", 18f, R.color.text, bold = true).apply { setTextColor(Color.WHITE) })
        addTopMargin(bannerUpdate, 0, 12)
        root.addView(bannerUpdate)

        // ① 상태 카드 — 자동 감시(맨 위) + 안경 연결 · 권한
        val statusCard = newCard()
        statusCard.addView(sectionTitle("자동 감시"))
        tvMonitorStatus = textView(MonitorPolicy.isRunningText(true), 14.5f, R.color.primary, bold = true)
        statusCard.addView(tvMonitorStatus)
        btnMonitor = newButton(MonitorPolicy.buttonText(true), primary = false, danger = true)
        statusCard.addView(row(btnMonitor))
        statusCard.addView(sectionTitle("안경 연결 · 권한").apply { addTopMargin(this, 16, 6) })
        tvLinkStatus = textView("● 안경 미연결", 14.5f, R.color.text, bold = true)
        statusCard.addView(tvLinkStatus)

        btnLink = newButton("안경 연결", primary = true)
        statusCard.addView(row(btnLink))
        tvCalAccess = textView("캘린더 권한: 확인 중", 13f, R.color.dim)
        btnCalPerm = newButton("캘린더 권한", primary = false, small = true)
        statusCard.addView(permissionRow(tvCalAccess, btnCalPerm))

        tvNotifAccess = textView("알림 접근: 확인 중", 13f, R.color.dim)
        btnNotifAccess = newButton("알림 접근 설정", primary = false, small = true)
        statusCard.addView(permissionRow(tvNotifAccess, btnNotifAccess))

        tvStatusLine = textView("아직 처리한 메시지가 없습니다", 12.5f, R.color.dim).apply {
            addTopMargin(this, 10, 0)
        }
        statusCard.addView(tvStatusLine)
        statusCard.addView(note("안경은 블루투스 이름 ${GlassesLink.GLASSES_BT_NAME} 로 페어링되어 있습니다. 안경의 Balni 오토플랜 앱을 켜면 자동으로 붙습니다."))
        root.addView(statusCard)

        // ② 키워드 알림 (ON/OFF + 포함·제외 키워드)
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
        filterCard.addView(note("포함 키워드가 맞는 알림이 오면 폰·안경으로 알려 줍니다. 날짜·시간이 있으면 캘린더에도 등록합니다. · 하이픈(-)은 키워드 구분자입니다."))
        btnSaveKeyword = newButton("설정 저장", primary = true)
        filterCard.addView(row(btnSaveKeyword))
        tvKeywordSaved = saveStatusTextView()
        filterCard.addView(tvKeywordSaved)
        root.addView(filterCard)

        // ②-2 감시할 앱 선택
        val appsCard = newCard()
        appsCard.addView(sectionTitle("감시할 앱"))
        cbKakao = appCheckBox("카카오톡")
        cbSms = appCheckBox("문자 (삼성 메시지 · 구글 메시지)")
        cbNaverCal = appCheckBox("네이버 캘린더")
        cbNaver = appCheckBox("네이버")
        cbAllApps = appCheckBox("전체 앱 (모든 앱 알림)")
        for (cb in listOf(cbKakao, cbSms, cbNaverCal, cbNaver, cbAllApps)) appsCard.addView(cb)
        tvAppsNote = note("")
        appsCard.addView(tvAppsNote)
        appsCard.addView(note("체크한 앱의 알림만 읽습니다. `전체 앱`을 켜면 모든 앱 알림에서 키워드·일정을 찾습니다. 기본값: 카카오톡 · 문자 · 네이버 캘린더 · 네이버."))
        btnSaveApps = newButton("설정 저장", primary = true)
        appsCard.addView(row(btnSaveApps))
        tvAppsSaved = saveStatusTextView()
        appsCard.addView(tvAppsSaved)
        root.addView(appsCard)

        // ③ 대상 캘린더 (네이버 캘린더 앱 포함 기기에 동기화된 쓰기 가능 캘린더)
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
        root.addView(calendarCard)

        // ④ 등록 방식 · 확인 대기
        val modeCard = newCard()
        modeCard.addView(sectionTitle("등록 방식"))
        val swLabel = textView("자동 등록", 15f, R.color.text, bold = true)
        switchAuto = Switch(this)
        modeCard.addView(switchRow(swLabel, switchAuto))
        tvModeNote = note("")
        modeCard.addView(tvModeNote)
        pendingContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        modeCard.addView(pendingContainer)
        root.addView(modeCard)

        // ⑤ 직접 입력 · 공유 시트
        val manualCard = newCard()
        manualCard.addView(sectionTitle("직접 입력 · 공유 시트 테스트"))
        etManual = newEditText("예: 내일 오후 3시 강남역에서 치과 예약 있어요")
        manualCard.addView(etManual)
        val btnManual = newButton("테스트 메시지 처리", primary = true)
        manualCard.addView(row(btnManual))
        manualCard.addView(note("다른 앱에서 글을 공유 → Balni 오토플랜으로 보내도 같은 방식으로 처리됩니다."))
        root.addView(manualCard)
        btnManual.setOnClickListener {
            val text = etManual.text.toString().trim()
            if (text.isEmpty()) {
                Toast.makeText(this, "테스트할 메시지를 입력해 주세요", Toast.LENGTH_SHORT).show()
            } else {
                AutoPlanRuntime.sendManual(text)
                Toast.makeText(this, "메시지를 처리합니다…", Toast.LENGTH_SHORT).show()
            }
        }

        // ⑥ 선택형 Gemini 키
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
        root.addView(geminiCard)

        // ⑦ 등록 내역
        val historyCard = newCard()
        historyCard.addView(sectionTitle("등록 내역"))
        historyContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        historyCard.addView(historyContainer)
        root.addView(historyCard)

        // ⑧ 업데이트 · 정보
        val updateCard = newCard()
        updateCard.addView(sectionTitle("앱 정보 · 업데이트"))
        tvUpdateStatus = textView("최신 버전 사용 중 (v${BuildConfig.VERSION_NAME})", 14f, R.color.text)
        updateCard.addView(tvUpdateStatus)
        btnCheckUpdate = newButton("업데이트 확인 · 자동 펌업", primary = true)
        updateCard.addView(row(btnCheckUpdate))
        btnPushGlasses = newButton("안경 자동 펌업", primary = false)
        updateCard.addView(row(btnPushGlasses))
        checkAutoPush = CheckBox(this).apply {
            text = "연결 시 안경 자동 펌업"
            textSize = 14f
            setTextColor(col(R.color.text))
        }
        updateCard.addView(checkAutoPush, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })
        tvVersion = textView("v${BuildConfig.VERSION_NAME} (versionCode ${BuildConfig.VERSION_CODE}) · 개인 개발·테스트용 빌드", 12f, R.color.dim).apply {
            addTopMargin(this, 12, 0)
        }
        updateCard.addView(tvVersion)
        updateCard.addView(note("릴리스의 sha256.txt 와 내려받은 APK 해시가 같을 때만 설치합니다. 수집한 메시지는 이 휴대폰에서 처리하며, Gemini 키를 넣은 경우 모호한 문장만 Google Gemini로 전송합니다."))
        root.addView(updateCard)

        // ⑨ 후원 — ☕ 커피 한 잔 후원하기 (카카오페이 연동, v1.1)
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
        root.addView(donateCard)

        return scroll
    }

    // ── 초기값·이벤트 연결 ────────────────────────────────────────────

    private fun populateInitialValues() {
        val prefs = AutoPlanRuntime.prefs
        suppressDirty = true
        etInclude.setText(prefs.includeKeywords)
        etExclude.setText(prefs.excludeKeywords)
        etGemini.setText(prefs.geminiApiKey)
        suppressDirty = false
        switchKeywordAlert.isChecked = prefs.keywordAlertOn
        switchAuto.isChecked = prefs.autoRegister
        checkAutoPush.isChecked = prefs.autoPushGlasses
        tvModeNote.text = modeNoteText(prefs.autoRegister)
        tvKeywordNote.text = keywordNoteText(prefs.keywordAlertOn)
        pendingCalendar = null
        calendarDirty = false
        refreshDonateLinkText()

        // 감시할 앱 선택 초기값
        val selection = AppSourceFilter.parse(prefs.watchedApps)
        appsSuppress = true
        cbKakao.isChecked = selection.kakao
        cbSms.isChecked = selection.sms
        cbNaverCal.isChecked = selection.naverCalendar
        cbNaver.isChecked = selection.naver
        cbAllApps.isChecked = selection.allApps
        appsSuppress = false
        updateAppsUi(selection)
    }

    private fun keywordNoteText(on: Boolean): String =
        if (on) {
            "켜짐 — 포함 키워드에 맞는 알림이 오면 폰·안경으로 알려 줍니다. 날짜·시간이 있으면 캘린더에 등록하고, 없어도 키워드 알림만 보여 줍니다."
        } else {
            "꺼짐 — 포함 키워드는 쓰지 않고 날짜+시간이 있는 메시지만 일정으로 처리합니다."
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
        allApps = cbAllApps.isChecked
    )

    /** `전체 앱`을 켜면 개별 체크박스는 꺼진 상태로 두고, 감시 요약을 보여 준다. */
    private fun updateAppsUi(selection: AppSourceFilter.Selection) {
        val all = selection.allApps
        cbKakao.isEnabled = !all
        cbSms.isEnabled = !all
        cbNaverCal.isEnabled = !all
        cbNaver.isEnabled = !all
        tvAppsNote.text = "감시 중: ${selection.summary()}"
        tvAppsNote.setTextColor(col(R.color.primary_dark))
    }

    private fun onAppsChanged() {
        if (appsSuppress) return
        val selection = currentSelection()
        // v1.1: 체크박스 변경은 [설정 저장]을 눌러야 저장된다
        updateAppsUi(selection)
        if (!suppressDirty) markDirty(tvAppsSaved)
    }

    private fun modeNoteText(auto: Boolean): String =
        if (auto) {
            "켜짐 — 일정을 찾으면 선택한 캘린더에 바로 등록합니다."
        } else {
            "꺼짐 — 「확인 후 등록」: 아래 확인 대기 카드에서 [등록]을 눌러야 캘린더에 들어갑니다."
        }

    private fun wireEvents() {
        val prefs = AutoPlanRuntime.prefs

        etInclude.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                // v1.1: 입력란은 [설정 저장]을 누를 때만 저장한다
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
        cbAllApps.setOnCheckedChangeListener(appsListener)

        switchAuto.setOnCheckedChangeListener { _, checked ->
            prefs.autoRegister = checked
            AutoPlanRuntime.reloadConfig()
            tvModeNote.text = modeNoteText(checked)
        }
        checkAutoPush.setOnCheckedChangeListener { _, checked ->
            prefs.autoPushGlasses = checked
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
                // v1.1: 고른 캘린더는 [설정 저장]을 눌러야 적용된다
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
                Toast.makeText(this, "먼저 `안경 연결`을 켜세요", Toast.LENGTH_SHORT).show()
            } else {
                AutoPlanRuntime.pushGlassesNow()
                Toast.makeText(this, "안경 앱을 보냅니다 — 진행률은 상태줄에 표시됩니다", Toast.LENGTH_LONG).show()
            }
        }

        // v1.1 — 자동 감시 · 설정 저장 · 후원
        btnMonitor.setOnClickListener { toggleMonitor() }
        btnSaveKeyword.setOnClickListener { saveKeywordCard() }
        btnSaveApps.setOnClickListener { saveAppsCard() }
        btnSaveCalendar.setOnClickListener { saveCalendarCard() }
        btnSaveGemini.setOnClickListener { saveGeminiCard() }
        btnDonate.setOnClickListener { showDonateDialog() }
        btnDonateLink.setOnClickListener { showDonateLinkDialog() }
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action != Intent.ACTION_SEND) return
        val type = intent.type ?: ""
        if (!type.startsWith("text/")) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (text.isEmpty()) return
        etManual.setText(text)
        AutoPlanRuntime.sendShared(text)
        Toast.makeText(this, "공유한 글을 처리합니다…", Toast.LENGTH_SHORT).show()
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

    // ── 화면 갱신 ─────────────────────────────────────────────────────

    private fun refreshUi() {
        val prefs = AutoPlanRuntime.prefs

        // 자동 감시 상태 (v1.1)
        val monitorOn = prefs.autoMonitorEnabled
        tvMonitorStatus.text = MonitorPolicy.isRunningText(monitorOn)
        tvMonitorStatus.setTextColor(col(if (monitorOn) R.color.primary else R.color.stop))
        btnMonitor.text = MonitorPolicy.buttonText(monitorOn)
        applyButtonStyle(btnMonitor, primary = !monitorOn, danger = monitorOn)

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
        tvNotifAccess.text = if (notifOk) "알림 접근: 켜짐" else "알림 접근: 꺼짐 — 카톡·문자 자동 수집에 필요"
        tvNotifAccess.setTextColor(col(if (notifOk) R.color.primary else R.color.stop))

        tvStatusLine.text = prefs.lastStatus.ifBlank { "아직 처리한 메시지가 없습니다" }

        switchAuto.isChecked = prefs.autoRegister
        tvModeNote.text = modeNoteText(prefs.autoRegister)
        checkAutoPush.isChecked = prefs.autoPushGlasses
        switchKeywordAlert.isChecked = prefs.keywordAlertOn
        tvKeywordNote.text = keywordNoteText(prefs.keywordAlertOn)
        updateAppsUi(currentSelection())

        rebuildPending(prefs.autoRegister)
        rebuildHistory()

        // 업데이트 상태 문구
        if (lastRemote == null) {
            tvUpdateStatus.text = "최신 버전 사용 중 (v${BuildConfig.VERSION_NAME})"
        } else {
            tvUpdateStatus.text = UpdatePolicy.phoneStatusText(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME, lastRemote)
        }
        updateUpdateBanner(lastRemote)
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
        // 저장 전 선택(pendingCalendar)이 있으면 그 항목을 유지한다 (v1.1)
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

    private fun rebuildPending(autoRegister: Boolean) {
        pendingContainer.removeAllViews()
        val pending = AutoPlanRuntime.workflow.pending
        if (pending.isEmpty()) return
        pendingContainer.addView(textView("확인 대기 (${pending.size})", 14f, if (autoRegister) R.color.dim else R.color.primary, bold = true).apply {
            addTopMargin(this, 12, 0)
        })
        for (candidate in pending) {
            pendingContainer.addView(pendingCard(candidate))
        }
    }

    private fun pendingCard(c: PendingCandidate): View {
        val card = innerCard()
        val title = textView(c.parsed.title.ifBlank { "일정" }, 15.5f, R.color.text, bold = true)
        card.addView(title)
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

    private fun rebuildHistory() {
        historyContainer.removeAllViews()
        val history = AutoPlanRuntime.workflow.history
        if (history.isEmpty()) {
            historyContainer.addView(note("아직 등록한 일정이 없습니다."))
            return
        }
        historyContainer.addView(textView("총 ${history.size}건 · 최근 ${minOf(history.size, 50)}건 표시", 12f, R.color.dim).apply {
            addTopMargin(this, 2, 2)
        })
        for (item in history.take(50)) {
            historyContainer.addView(historyCardView(item))
        }
    }

    private fun historyCardView(item: RegisteredSchedule): View {
        val card = innerCard()
        val title = textView(item.title.ifBlank { "일정" }, 15.5f, if (item.undone) R.color.dim else R.color.text, bold = true)
        card.addView(title)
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
            val btnUndo = newButton("실행취소", primary = false, danger = false, small = true)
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

    // ── 업데이트 ──────────────────────────────────────────────────────

    // ── 자동 감시 · 설정 저장 · 후원 (v1.1) ────────────────────────────

    /** 카드의 입력값이 바뀌었을 때 저장 전 상태를 알린다 */
    private fun markDirty(tv: TextView) {
        if (!::tvKeywordSaved.isInitialized) return
        tv.text = SettingsPolicy.DIRTY_MESSAGE
        tv.setTextColor(col(R.color.dim))
    }

    private fun showSaved(tv: TextView) {
        tv.text = SettingsPolicy.savedText()
        tv.setTextColor(col(R.color.primary))
        Toast.makeText(this, SettingsPolicy.SAVED_MESSAGE, Toast.LENGTH_SHORT).show()
    }

    /** 상단 [자동 감시 시작] / [자동 감시 중지] — 알림 리스너가 이 값을 본다 */
    private fun toggleMonitor() {
        val prefs = AutoPlanRuntime.prefs
        val next = !prefs.autoMonitorEnabled
        prefs.autoMonitorEnabled = next
        refreshUi()
        Toast.makeText(this, MonitorPolicy.toggleToast(next), Toast.LENGTH_SHORT).show()
    }

    private fun saveKeywordCard() {
        val prefs = AutoPlanRuntime.prefs
        prefs.includeKeywords = SettingsPolicy.normalizeInclude(etInclude.text.toString())
        prefs.excludeKeywords = SettingsPolicy.normalizeExclude(etExclude.text.toString())
        AutoPlanRuntime.reloadConfig()
        showSaved(tvKeywordSaved)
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

    /** `☕ 커피 한 잔 후원하기` → 1,000원 / 2,000원 선택 다이얼로그 → 링크 열기 */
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
            // 카카오페이 앱이 qr.kakaopay.com 링크를 받으면 앱으로, 아니면 브라우저로 열린다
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

    private fun checkForUpdate(showDialog: Boolean, force: Boolean = true) {
        if (showDialog) tvUpdateStatus.text = "업데이트 확인 중…"
        AutoPlanRuntime.updater.checkAsync(force = force) { result ->
            if (isFinishing || isDestroyed) return@checkAsync
            val remote = result.remote
            lastRemote = remote
            tvUpdateStatus.text = UpdatePolicy.phoneStatusText(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME, remote)
            updateUpdateBanner(remote)
            if (showDialog) showUpdateDialog(result)
        }
    }

    /** 상단 원클릭 업데이트 배너 — 새 버전이 있을 때만 보인다 (v1.1) */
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
                if (phoneNewer) runPhoneUpdate(remote)
            }
            .setNeutralButton("안경 펌업") { _, _ ->
                if (!AutoPlanRuntime.isLinkOn()) {
                    Toast.makeText(this, "먼저 `안경 연결`을 켜세요", Toast.LENGTH_SHORT).show()
                } else {
                    AutoPlanRuntime.pushGlassesNow()
                }
            }
            .setNegativeButton("닫기", null)
            .show()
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
