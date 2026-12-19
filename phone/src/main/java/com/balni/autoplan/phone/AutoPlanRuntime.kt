package com.balni.autoplan.phone

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.balni.autoplan.shared.filter.KeywordFilter
import com.balni.autoplan.shared.model.AutoPlanTime
import com.balni.autoplan.shared.model.CalendarSelection
import com.balni.autoplan.shared.model.DeviceCalendar
import com.balni.autoplan.shared.model.MessageEnvelope
import com.balni.autoplan.shared.model.MessageSources
import com.balni.autoplan.shared.protocol.AutoPlanCodec
import com.balni.autoplan.shared.protocol.AutoPlanStateCodec
import com.balni.autoplan.shared.protocol.AutoPlanStatus
import com.balni.autoplan.shared.protocol.ApkStartInfo
import com.balni.autoplan.shared.protocol.Protocol
import com.balni.autoplan.shared.text.ScheduleTexts
import com.balni.autoplan.shared.update.ApkTransfer
import com.balni.autoplan.shared.update.UpdatePolicy
import com.balni.autoplan.shared.workflow.AutoPlanWorkflow
import com.balni.autoplan.shared.workflow.GlassesChannel
import com.balni.autoplan.shared.workflow.ProcessResult
import com.balni.autoplan.shared.workflow.WorkflowConfig
import java.time.LocalDateTime
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/**
 * 폰 앱의 중심 런타임 — 설정(Prefs)과 워크플로, 블루투스 SPP 서버, 업데이트를 한곳에서 잇는다.
 * 알림 리스너·공유 시트·수동 입력·메인 화면이 모두 이 객체를 통한다.
 */
object AutoPlanRuntime {

    private const val TAG = "AutoPlanRuntime"
    private const val AUTO_PUSH_DELAY_MS = 1_800L

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    private var appContext: Context? = null

    lateinit var prefs: Prefs
        private set
    private lateinit var calendarStore: AndroidCalendarStore
    lateinit var glassesLink: GlassesLink
        private set
    lateinit var updater: UpdateManager
        private set
    lateinit var workflow: AutoPlanWorkflow
        private set

    @Volatile
    var apkPushRunning: Boolean = false
        private set

    /** 자동 펌업 판단이 도는 동안 중복 판단을 막는 깃발 (판단이 끝나면 내려간다) */
    @Volatile
    private var autoPushInFlight = false

    val context: Context get() = appContext ?: error("AutoPlanRuntime.init 이 먼저 불려야 한다")

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        val app = context.applicationContext
        appContext = app
        prefs = Prefs(app)
        calendarStore = AndroidCalendarStore(app)
        glassesLink = GlassesLink(
            context = app,
            onClientChanged = { onLinkClientsChanged() },
            onMessage = { line -> onGlassesMessage(line) }
        )
        updater = UpdateManager(app, prefs)
        val history = AutoPlanStateCodec.decodeHistory(prefs.historyJson).toMutableList()
        val pending = AutoPlanStateCodec.decodePending(prefs.pendingJson).toMutableList()
        workflow = AutoPlanWorkflow(
            config = buildConfig(),
            history = history,
            pending = pending,
            calendar = calendarStore,
            glasses = GlassesChannel { line ->
                if (AutoPlanCodec.typeOf(line) == Protocol.MessageType.SCHEDULE) {
                    glassesLink.broadcastSchedule(line)
                } else {
                    glassesLink.broadcast(line)
                }
            },
            gemini = GeminiClient { prefs.geminiApiKey }
        )
    }

    // ── 설정 ─────────────────────────────────────────────────────────

    fun buildConfig(): WorkflowConfig = WorkflowConfig(
        includeKeywords = KeywordFilter.parseKeywords(prefs.includeKeywords),
        excludeKeywords = KeywordFilter.parseKeywords(prefs.excludeKeywords),
        autoRegister = prefs.autoRegister,
        calendarId = prefs.calendarId,
        calendarName = prefs.calendarName,
        keywordAlertOn = prefs.keywordAlertOn
    )

    fun reloadConfig() {
        if (::workflow.isInitialized) workflow.updateConfig(buildConfig())
    }

    private fun currentMillis(): Long = System.currentTimeMillis()

    private fun now(): LocalDateTime = LocalDateTime.now(AutoPlanTime.ZONE)

    private fun persistState() {
        prefs.historyJson = AutoPlanStateCodec.encodeHistory(workflow.history)
        prefs.pendingJson = AutoPlanStateCodec.encodePending(workflow.pending)
    }

    // ── 수신 처리 ────────────────────────────────────────────────────

    /** 알림 리스너·공유 시트·직접 입력이 모두 부르는 입구 (작업 스레드에서 실행). */
    fun handleIncoming(envelope: MessageEnvelope) {
        executor.execute {
            try {
                reloadConfig()
                ensureDefaultCalendarOnWorker()
                val result = workflow.onMessage(envelope, now())
                persistState()
                notifyUser(result)
                val notice = describe(result)
                prefs.lastStatus = notice
                Log.i(TAG, "수신(${envelope.packageName}) → $notice")
                notifyChanged()
            } catch (e: Throwable) {
                // v1.2 백그라운드 예외 방어 — 작업 스레드 예외로 앱이 죽지 않게 기록하고 상태만 남긴다
                Log.w(TAG, "수신 처리 오류: ${e.message}", e)
                CrashRecorder.append(context, Thread.currentThread().name, e)
                try {
                    prefs.lastStatus = "처리 오류 · ${e.message ?: e.javaClass.simpleName}"
                    notifyChanged()
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun sendManual(text: String) {
        if (text.isBlank()) return
        handleIncoming(MessageEnvelope(MessageSources.MANUAL, "", text.trim(), currentMillis()))
    }

    fun sendShared(text: String) {
        if (text.isBlank()) return
        handleIncoming(MessageEnvelope(MessageSources.SHARE, "", text.trim(), currentMillis()))
    }

    fun confirmPending(id: String) {
        executor.execute {
            try {
                reloadConfig()
                ensureDefaultCalendarOnWorker()
                val result = workflow.confirmPending(id, now())
                persistState()
                notifyUser(result)
                prefs.lastStatus = describe(result)
                notifyChanged()
            } catch (e: Throwable) {
                Log.w(TAG, "확인 대기 등록 오류: ${e.message}", e)
                CrashRecorder.append(context, Thread.currentThread().name, e)
            }
        }
    }

    fun dismissPending(id: String) {
        val removed = workflow.dismissPending(id)
        persistState()
        prefs.lastStatus = if (removed) "확인 대기 일정을 무시했습니다" else "확인 대기 일정이 없습니다"
        notifyChanged()
    }

    fun undo(id: String) {
        executor.execute {
            try {
                reloadConfig()
                val ok = workflow.undo(id)
                persistState()
                val target = workflow.history.firstOrNull { it.id == id }
                prefs.lastStatus = when {
                    ok && target != null -> "실행취소 · 「${target.title}」 캘린더에서 지웠습니다"
                    else -> "실행취소하지 못했습니다 — 캘린더 권한·일정 상태를 확인해 주세요"
                }
                notifyChanged()
            } catch (e: Throwable) {
                Log.w(TAG, "실행취소 오류: ${e.message}", e)
                CrashRecorder.append(context, Thread.currentThread().name, e)
            }
        }
    }

    private fun describe(result: ProcessResult): String = when (result) {
        is ProcessResult.Ignored -> "무시됨 · ${result.reason}"
        is ProcessResult.ParseFailed -> "일정을 찾지 못했습니다 · ${result.reason}"
        is ProcessResult.DuplicateDetected ->
            "중복 · 이미 ${if (result.fromCalendar) "캘린더에" else "등록한"} 「${result.existingTitle}」"
        is ProcessResult.PendingConfirmation ->
            "확인 대기 · 「${result.candidate.parsed.title}」 — 아래 [등록]을 눌러 주세요"
        is ProcessResult.KeywordAlert ->
            "키워드 알림 · ${result.alert.matchedKeyword} (${result.alert.sourceLabel.ifBlank { "알림" }})"
        is ProcessResult.RegisteredNow ->
            "등록 완료 · 「${result.schedule.title}」 ${ScheduleTexts.formatDateTimeRange(result.schedule.startMillis, result.schedule.endMillis)}" +
                if (result.glassesSent > 0) " · 안경 전송" else ""
        is ProcessResult.RegisterFailed -> "등록 실패 · ${result.reason}"
    }

    /** 폰 시스템 알림 — 키워드 알림과 일정 등록을 알려 준다 (권한 없으면 조용히 건너뜀). */
    private fun notifyUser(result: ProcessResult) {
        when (result) {
            is ProcessResult.KeywordAlert -> AutoPlanNotifier.notifyKeywordAlert(context, result.alert)
            is ProcessResult.RegisteredNow -> AutoPlanNotifier.notifyRegistered(context, result.schedule)
            else -> Unit
        }
    }

    // ── 대상 캘린더 ───────────────────────────────────────────────────

    fun listWritableCalendars(): List<DeviceCalendar> = calendarStore.listWritableCalendars()

    fun hasCalendarPermission(): Boolean = calendarStore.hasReadPermission() && calendarStore.hasWritePermission()

    fun selectCalendar(calendar: DeviceCalendar?) {
        prefs.calendarId = calendar?.id ?: -1L
        prefs.calendarName = calendar?.label() ?: ""
        reloadConfig()
        notifyChanged()
    }

    /** 캘린더 권한이 있고 저장된 선택이 없으면 ssil247@gmail.com → 첫 쓰기 가능 캘린더를 고른다. */
    private fun ensureDefaultCalendarOnWorker() {
        if (!calendarStore.hasReadPermission()) return
        val calendars = calendarStore.listWritableCalendars()
        if (calendars.isEmpty()) return
        val saved = prefs.calendarId.takeIf { it > 0 }
        val picked = CalendarSelection.pickDefault(calendars, saved) ?: return
        if (picked.id != prefs.calendarId || picked.label() != prefs.calendarName) {
            prefs.calendarId = picked.id
            prefs.calendarName = picked.label()
            reloadConfig()
        }
    }

    fun ensureDefaultCalendarAsync() {
        executor.execute {
            ensureDefaultCalendarOnWorker()
            notifyChanged()
        }
    }

    // ── 안경 SPP 연결 ────────────────────────────────────────────────

    fun isLinkOn(): Boolean = prefs.glassesLinkOn
    fun linkClientCount(): Int = if (::glassesLink.isInitialized) glassesLink.clientCount else 0

    fun startLink(context: Context) {
        init(context)
        prefs.glassesLinkOn = true
        GlassesLinkService.start(context.applicationContext)
        notifyChanged()
    }

    fun stopLink(context: Context) {
        init(context)
        prefs.glassesLinkOn = false
        try { glassesLink.broadcast(AutoPlanCodec.encodeClear()) } catch (_: Exception) {}
        glassesLink.stop()
        GlassesLinkService.stop(context.applicationContext)
        notifyChanged()
    }

    /** GlassesLinkService 가 전경 서비스로 뜰 때 부른다. */
    fun onLinkServiceStarted(context: Context) {
        init(context)
        if (!prefs.glassesLinkOn) {
            GlassesLinkService.stop(context.applicationContext)
            return
        }
        if (!glassesLink.isRunning) glassesLink.start()
        GlassesLinkService.refresh()
    }

    fun onLinkServiceStopped() {
        if (::glassesLink.isInitialized) glassesLink.stop()
    }

    private fun onLinkClientsChanged() {
        GlassesLinkService.refresh()
        notifyChanged()
        if (linkClientCount() > 0) {
            mainHandler.postDelayed({ maybeAutoPushGlasses("안경 연결") }, AUTO_PUSH_DELAY_MS)
        }
    }

    private fun onGlassesMessage(line: String) {
        when (AutoPlanCodec.typeOf(line)) {
            Protocol.MessageType.HELLO -> {
                glassesLink.broadcast(
                    AutoPlanCodec.encodeStatus(
                        AutoPlanStatus(text = prefs.lastStatus, count = workflow.registeredToday(currentMillis()).size)
                    )
                )
                mainHandler.postDelayed({ maybeAutoPushGlasses("hello") }, AUTO_PUSH_DELAY_MS)
            }
            Protocol.MessageType.NEXT -> {
                glassesLink.replayJson?.let { glassesLink.broadcast(it) }
            }
            Protocol.MessageType.VERSION_INFO -> {
                val version = AutoPlanCodec.decodeVersionInfo(line) ?: return
                prefs.glassesVersionCode = version.versionCode
                prefs.glassesVersionName = version.versionName
                Log.i(TAG, "안경 앱 버전: ${version.versionCode} (${version.versionName})")
                maybeAutoPushGlasses("안경 버전 보고")
                notifyChanged()
            }
            Protocol.MessageType.APK_RESULT -> {
                val result = AutoPlanCodec.decodeApkResult(line) ?: return
                prefs.lastStatus = if (result.ok) {
                    val v = prefs.lastPushedGlassesVersionCode
                    "안경 앱 도착 — 안경 화면에서 설치를 확인하세요" + if (v > 0) " (v$v)" else ""
                } else {
                    "안경 앱 확인 실패: ${result.message.ifBlank { "다시 시도해 주세요" }}"
                }
                notifyChanged()
            }
            else -> Unit
        }
    }

    // ── 안경 앱 무선 펌업 ─────────────────────────────────────────────

    /**
     * 안경이 연결되면(연결 직후 · hello · version_info) `연결 시 안경 자동 펌업`(기본 ON)에 따라
     * 최신 릴리스의 안경 APK 를 스스로 무선 전송한다.
     *  · v1.0 에 있던 60초 스로틀은 연결 직후 한 번 놓치면 version_info 가 와도 건너뛰는 일이 있어
     *    v1.1 부터는 스로틀 없이 `apkPushRunning`·`autoPushInFlight`·`alreadyPushedVersionCode` 로만 막는다.
     */
    fun maybeAutoPushGlasses(reason: String) {
        if (apkPushRunning || autoPushInFlight) return
        if (!prefs.autoPushGlasses) return
        if (glassesLink.clientCount <= 0) return
        autoPushInFlight = true
        executor.execute {
            try {
                val release = updater.fetchReleaseBlocking() ?: return@execute
                val should = UpdatePolicy.shouldPushGlasses(
                    glassesVersionCode = prefs.glassesVersionCode,
                    remoteVersionCode = release.versionCode,
                    autoPushEnabled = prefs.autoPushGlasses,
                    glassesConnected = glassesLink.clientCount > 0,
                    alreadyPushedVersionCode = prefs.lastPushedGlassesVersionCode
                )
                Log.i(
                    TAG,
                    "자동 펌업 판단($reason): 안경=${prefs.glassesVersionCode} 원격=${release.versionCode} " +
                        "이미보냄=${prefs.lastPushedGlassesVersionCode} → $should"
                )
                if (should) {
                    mainHandler.post {
                        if (apkPushRunning) return@post
                        val assetName = release.glassesApk?.name
                        val cached = assetName != null && updater.cachedApk(assetName, release.versionCode) != null
                        if (cached) {
                            // v1.3 — 자동 펌업은 이미 내려받아 둔 APK 만 전송한다. 새 다운로드는 비밀번호 게이트(수동)만.
                            startGlassesUpdate(manual = false)
                        } else {
                            prefs.lastStatus = UpdatePolicy.glassesNeedsPasswordText(release.versionName)
                            notifyChanged()
                        }
                    }
                }
            } finally {
                autoPushInFlight = false
            }
        }
    }

    /** 수동 `안경 자동 펌업` 버튼 — 최신 릴리스의 안경 APK 를 준비해 보낸다. */
    fun pushGlassesNow() {
        if (glassesLink.clientCount <= 0) {
            prefs.lastStatus = "안경이 연결되지 않았습니다 — 먼저 `안경 연결`을 켜세요"
            notifyChanged()
            return
        }
        startGlassesUpdate(manual = true)
    }

    private fun startGlassesUpdate(manual: Boolean) {
        if (apkPushRunning) {
            prefs.lastStatus = "이미 안경 앱을 보내는 중입니다"
            notifyChanged()
            return
        }
        if (glassesLink.clientCount <= 0) {
            prefs.lastStatus = "안경이 연결되지 않았습니다 — 먼저 `안경 연결`을 켜세요"
            notifyChanged()
            return
        }
        apkPushRunning = true
        prefs.lastStatus = if (manual) "안경 앱 준비 중…" else "새 안경 앱 자동 펌업 준비 중…"
        notifyChanged()

        executor.execute {
            var ok = false
            var message = ""
            try {
                val release = updater.fetchReleaseBlocking(force = true)
                val code = release?.versionCode ?: 0
                val asset = release?.glassesApk
                if (release == null || code <= 0) {
                    message = "릴리스 정보를 확인하지 못했습니다"
                } else if (asset == null) {
                    message = "릴리스에 안경 APK 가 없습니다"
                } else {
                    val download = updater.downloadBlocking(asset, code, onProgress = { sent, total ->
                        prefs.lastStatus = UpdatePolicy.downloadProgressText(sent, total)
                        notifyChanged()
                    }, allowNetworkDownload = manual)
                    if (!download.ok || download.file == null) {
                        message = download.message
                    } else {
                        message = streamApkToGlasses(download.file, code, release.versionName)
                        ok = message.isBlank()
                        if (ok) {
                            prefs.lastPushedGlassesVersionCode = code
                            message = UpdatePolicy.transferDoneText("v${release.versionName}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "안경 펌업 실패", e)
                message = e.message ?: "알 수 없는 오류"
            } finally {
                val finalMessage = if (ok) message else UpdatePolicy.transferFailedText(message)
                prefs.lastStatus = finalMessage
                apkPushRunning = false
                notifyChanged()
            }
        }
    }

    private fun streamApkToGlasses(file: java.io.File, versionCode: Int, versionName: String): String {
        val bytes = file.readBytes()
        if (bytes.isEmpty()) return "APK 파일이 비어 있습니다"
        val total = ApkTransfer.totalChunks(bytes.size.toLong())
        val sha = ApkTransfer.sha256Hex(bytes)
        val start = AutoPlanCodec.encodeApkStart(
            ApkStartInfo(
                totalSize = bytes.size.toLong(),
                totalChunks = total,
                sha256 = sha,
                versionCode = versionCode,
                versionName = versionName,
                target = ApkStartInfo.TARGET_GLASSES
            )
        )
        if (glassesLink.broadcast(start) <= 0) return "안경이 연결되어 있지 않습니다"
        prefs.lastStatus = UpdatePolicy.transferProgressText(0, total)
        notifyChanged()
        var index = 0
        while (index < total) {
            val chunk = ApkTransfer.encodeChunk(bytes, index)
            if (glassesLink.broadcast(AutoPlanCodec.encodeApkChunk(index, chunk)) <= 0) {
                return "안경 연결이 끊겼습니다 ($index/$total)"
            }
            index++
            if (index % 20 == 0 || index == total) {
                prefs.lastStatus = UpdatePolicy.transferProgressText(index, total)
                notifyChanged()
            }
        }
        glassesLink.broadcast(AutoPlanCodec.encodeApkEnd())
        return ""
    }

    // ── UI 갱신 알림 ──────────────────────────────────────────────────

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun notifyChanged() {
        mainHandler.post {
            for (l in listeners.toList()) {
                try { l() } catch (e: Exception) { Log.w(TAG, "listener 오류: ${e.message}") }
            }
        }
    }
}
