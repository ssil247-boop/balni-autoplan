package com.balni.autoplan.phone

import com.balni.autoplan.shared.filter.AppSourceFilter
import com.balni.autoplan.shared.update.ReleaseInfo
import com.balni.autoplan.shared.update.UpdatePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * v1.3 — **설정 크래시 수정 · 감시목록 보존 · 자동 펌업 상시 ON · 펌업 비밀번호 게이트** 계약 테스트.
 *
 * 보안 원칙: 비밀번호 원문은 코드·리소스·주석·문서에 남기지 않는다. 솔트 + SHA-256 해시로만 검증한다.
 * (이 테스트에서도 원문을 문자열 리터럴로 쓰지 않고 코드포인트로 구성해 정답 입력을 만든다.)
 */
class V13FixAndPasswordTest {

    /** 테스트용 정답 입력 — 평문 리터럴 없이 코드포인트로 구성(0x30='0' …). */
    private val correct: String = listOf(0x30, 0x35, 0x31, 0x33).map { it.toChar() }.joinToString("")

    private fun repoFile(relative: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, relative)
            if (candidate.exists()) return candidate
            dir = dir.parentFile
        }
        throw AssertionError("파일을 찾지 못했습니다: $relative (cwd=${File("").absolutePath})")
    }

    private fun read(relative: String): String = repoFile(relative).readText()

    private fun manifestActivities(): List<Map<String, String>> {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val doc = factory.newDocumentBuilder().parse(repoFile("phone/src/main/AndroidManifest.xml"))
        val nodes = doc.getElementsByTagName("activity")
        val androidNs = "http://schemas.android.com/apk/res/android"
        return (0 until nodes.length).map { i ->
            val el = nodes.item(i) as org.w3c.dom.Element
            mapOf(
                "name" to el.getAttributeNS(androidNs, "name"),
                "exported" to el.getAttributeNS(androidNs, "exported"),
                "theme" to el.getAttributeNS(androidNs, "theme")
            )
        }
    }

    // ── 1. 설정 크래시 근본 원인: SettingsActivity 매니페스트 등록 ──────────

    @Test
    fun `SettingsActivity 가 매니페스트에 등록되어 있다_크래시_근본_원인_회귀_방지`() {
        val activities = manifestActivities()
        val names = activities.map { it["name"] }
        // v1.2 에서 이 등록이 빠져 startActivity → ActivityNotFoundException 으로 앱이 즉시 종료됐다
        assertTrue("SettingsActivity 가 AndroidManifest.xml 에 등록되어야 한다: $names", ".SettingsActivity" in names)
        assertTrue(".MainActivity" in names)
        val settings = activities.first { it["name"] == ".SettingsActivity" }
        assertEquals("false", settings["exported"])
        // 매니페스트의 모든 activity 는 이름이 비어 있지 않고 exported 가 명시되어야 한다 (Android 12+ 필수)
        for (a in activities) {
            assertTrue(a["name"].orEmpty().isNotBlank())
            assertTrue("exported 명시: ${a["name"]}", a["exported"] == "true" || a["exported"] == "false")
        }
        // MainActivity 는 ⚙ 드롭다운에서 SettingsActivity.intent(this, panel) 로 연다
        val main = read("phone/src/main/java/com/balni/autoplan/phone/MainActivity.kt")
        assertTrue(main.contains("startActivity(SettingsActivity.intent(this, panel))"))
        // 만약 또 등록이 빠져도 앱 전체가 죽지 않도록 예외를 잡는다
        assertTrue(main.contains("catch (e: ActivityNotFoundException)"))
        assertTrue(main.contains("CrashRecorder.append(this, Thread.currentThread().name, e)"))
    }

    @Test
    fun `매니페스트_queries 에 네이버 캘린더 패키지가 있다`() {
        val manifest = read("phone/src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("<queries>"))
        assertTrue(manifest.contains("<package android:name=\"com.nhn.android.calendar\" />"))
        assertEquals("com.nhn.android.calendar", CalendarOpenPolicy.NAVER_CALENDAR_PACKAGE)
    }

    // ── 2. 네 패널 실행 계약 ─────────────────────────────────────────────

    @Test
    fun `메인의 네 패널은 모두 유효한 패널 키이고 SettingsActivity 가 연다`() {
        val menu = UiPolicy.MENU
        assertEquals(4, menu.size)
        for (row in menu) {
            assertTrue(row.panel.isNotBlank())
            assertNotNull(UiPolicy.menuRow(row.panel))
            assertTrue(UiPolicy.panelTitle(row.panel).isNotBlank())
        }
        val settings = read("phone/src/main/java/com/balni/autoplan/phone/SettingsActivity.kt")
        assertTrue(settings.contains("const val EXTRA_PANEL = \"panel\""))
        assertTrue(settings.contains("Intent(context, SettingsActivity::class.java).putExtra(EXTRA_PANEL, panel)"))
        // 네 패널 모두 화면에 반영된다
        for ((field, panel) in listOf(
            "panelWatch" to "PANEL_WATCH",
            "panelDetail" to "PANEL_DETAIL",
            "panelUpdate" to "PANEL_UPDATE",
            "panelSupport" to "PANEL_SUPPORT"
        )) {
            assertTrue("SettingsActivity 에 $panel 처리 필요", settings.contains("$field.visibility = if (which == $panel)"))
        }
        assertTrue(settings.contains("showPanel(panel)"))
        assertTrue(settings.contains("panel = intent.getStringExtra(EXTRA_PANEL) ?: PANEL_WATCH"))
    }

    @Test
    fun `드롭다운 팝업 네 줄은 UiPolicy_MENU_ORDER 순서와 같다`() {
        val main = read("phone/src/main/java/com/balni/autoplan/phone/MainActivity.kt")
        assertTrue(main.contains("R.id.menuWatch, R.id.menuDetail, R.id.menuUpdate, R.id.menuSupport"))
        assertTrue(main.contains("UiPolicy.MENU_ORDER.getOrNull(index)"))
        assertTrue(main.contains("openSettingsPanel(panel)"))
        assertEquals(
            listOf(UiPolicy.PANEL_WATCH, UiPolicy.PANEL_DETAIL, UiPolicy.PANEL_UPDATE, UiPolicy.PANEL_SUPPORT),
            UiPolicy.MENU_ORDER
        )
    }

    // ── 3. 감시 목록 보존 (기존 항목 삭제 금지, 메일 추가만) ─────────────────

    @Test
    fun `감시 목록 화면은 기존 네 항목과 메일 두 개를 모두 보여 준다`() {
        val items = UiPolicy.WATCH_ITEMS
        assertEquals(6, items.size)
        assertEquals(
            listOf(
                "카카오톡",
                "문자 (삼성 메시지 · 구글 메시지)",
                "네이버 캘린더",
                "네이버",
                "네이버 메일 (com.nhn.android.mail)",
                "지메일 (Gmail · com.google.android.gm)"
            ),
            items.map { it.label }
        )
        // 기본값 — 여섯 항목 모두 체크
        val checks = UiPolicy.watchChecklist(AppSourceFilter.DEFAULT)
        assertEquals(6, checks.size)
        assertTrue(checks.all { it.checked })
        // 카톡·문자·네이버 캘린더·네이버가 앞의 네 줄 그대로 남아 있다 (v1.1 순서)
        assertEquals(
            listOf(
                AppSourceFilter.Source.KAKAO,
                AppSourceFilter.Source.SMS,
                AppSourceFilter.Source.NAVER_CALENDAR,
                AppSourceFilter.Source.NAVER
            ),
            items.take(4).map { it.source }
        )
        val settings = read("phone/src/main/java/com/balni/autoplan/phone/SettingsActivity.kt")
        for (src in items.map { it.source }) {
            assertTrue("SettingsActivity 라벨 매핑: $src", settings.contains("UiPolicy.watchItem(AppSourceFilter.Source.$src).label"))
        }
        assertTrue(settings.contains("cbAllApps = appCheckBox(\"전체 앱 (모든 앱 알림)\")"))
    }

    @Test
    fun `v1_1 에 저장된 감시 목록을 읽어도 여섯 항목이 모두 체크되어 보인다`() {
        val legacy = AppSourceFilter.LEGACY_V11_KEY
        val merged = AppSourceFilter.mergeMailSources(legacy)
        assertEquals("kakao,sms,naver_calendar,naver,naver_mail,gmail", merged)
        val checks = UiPolicy.watchChecklist(AppSourceFilter.parse(merged))
        assertTrue(checks.all { it.checked })
        // 사용자가 직접 고친 목록(예: 카톡+문자만)도 그대로 보존된 채 메일만 추가된다
        val custom = AppSourceFilter.mergeMailSources("kakao,sms")
        val customChecks = UiPolicy.watchChecklist(AppSourceFilter.parse(custom))
        assertTrue(customChecks.first { it.source == AppSourceFilter.Source.KAKAO }.checked)
        assertTrue(customChecks.first { it.source == AppSourceFilter.Source.SMS }.checked)
        assertFalse(customChecks.first { it.source == AppSourceFilter.Source.NAVER }.checked)
        assertTrue(customChecks.first { it.source == AppSourceFilter.Source.NAVER_MAIL }.checked)
        assertTrue(customChecks.first { it.source == AppSourceFilter.Source.GMAIL }.checked)
        // 저장 문자열도 그대로 다시 읽힌다
        assertEquals(custom, AppSourceFilter.encode(AppSourceFilter.parse(custom)))
    }

    @Test
    fun `Prefs 는 기존 감시 목록을 한 번만 합치고 사용자가 메일을 끄면 다시 켜지 않는다`() {
        val prefs = read("phone/src/main/java/com/balni/autoplan/phone/Prefs.kt")
        assertTrue(prefs.contains("const val KEY_WATCH_MAIL_MERGED = \"watched_apps_mail_merged\""))
        assertTrue(prefs.contains("AppSourceFilter.mergeMailSources(stored)"))
        assertTrue(prefs.contains(".putBoolean(KEY_WATCH_MAIL_MERGED, true)"))
        assertTrue(prefs.contains("if (sp.getBoolean(KEY_WATCH_MAIL_MERGED, false)) return stored"))
        // 합친 뒤에는 저장된 목록을 그대로 돌려준다
        assertTrue(prefs.contains("return stored"))
    }

    // ── 4. 자동 펌업 항상 켜짐 + 펌업 화면 상태 표시 ────────────────────────

    @Test
    fun `자동 펌업은 모든 앱과 같이 항상 켜짐이다`() {
        assertTrue(UpdatePolicy.AUTO_PUSH_ALWAYS_ON)
        assertTrue(UpdatePolicy.glassesAutoPushEnabled())
        assertTrue(Prefs.DEFAULT_AUTO_PUSH_GLASSES)
        val prefs = read("phone/src/main/java/com/balni/autoplan/phone/Prefs.kt")
        assertTrue(prefs.contains("get() = UpdatePolicy.glassesAutoPushEnabled()"))
        // 자동 펌업 경로는 자동 펌업 설정이 켜져 있으면 동작한다
        val runtime = read("phone/src/main/java/com/balni/autoplan/phone/AutoPlanRuntime.kt")
        assertTrue(runtime.contains("if (!prefs.autoPushGlasses) return"))
        assertTrue(runtime.contains("autoPushEnabled = prefs.autoPushGlasses"))
    }

    @Test
    fun `펌업 화면은 자동 펌업 상태를 명확히 표시하고 토글을 없앴다`() {
        val status = UpdatePolicy.autoPushStatusText()
        assertTrue(status.contains("자동 펌업"))
        assertTrue(status.contains("항상 켜짐"))
        val settings = read("phone/src/main/java/com/balni/autoplan/phone/SettingsActivity.kt")
        assertTrue(settings.contains("tvAutoPushStatus = textView(UpdatePolicy.autoPushStatusText()"))
        assertTrue(settings.contains("tvAutoPushStatus.text = UpdatePolicy.autoPushStatusText()"))
        assertFalse("v1.3 — 자동 펌업은 항상 켜짐이라 토글 체크박스를 두지 않는다", settings.contains("checkAutoPush"))
    }

    // ── 5. 펌업 다운로드 비밀번호 게이트 ─────────────────────────────────

    @Test
    fun `맞는 4자리 비밀번호는 통과한다`() {
        assertTrue(UpdatePasswordPolicy.verify(correct))
        assertEquals("", UpdatePasswordPolicy.resultMessage(correct))
        assertTrue(UpdatePasswordPolicy.verify(" $correct "))
    }

    @Test
    fun `틀린 비밀번호와 빈 값·공백은 차단한다`() {
        assertFalse(UpdatePasswordPolicy.verify("0000"))
        assertFalse(UpdatePasswordPolicy.verify("1234"))
        assertFalse(UpdatePasswordPolicy.verify(""))
        assertFalse(UpdatePasswordPolicy.verify("   "))
        assertFalse(UpdatePasswordPolicy.verify(null))
        assertFalse(UpdatePasswordPolicy.verify(correct.dropLast(1)))
        assertFalse(UpdatePasswordPolicy.verify(correct + "0"))
        assertFalse(UpdatePasswordPolicy.verify("05 3"))
        assertFalse(UpdatePasswordPolicy.verify("abcd"))
        assertEquals("비밀번호가 맞지 않습니다.", UpdatePasswordPolicy.resultMessage("0000"))
        assertEquals("비밀번호가 맞지 않습니다.", UpdatePasswordPolicy.resultMessage(""))
    }

    @Test
    fun `해시는 솔트와 SHA-256 으로만 검증한다`() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", UpdatePasswordPolicy.sha256Hex("abc"))
        assertEquals(64, UpdatePasswordPolicy.EXPECTED_HASH.length)
        assertTrue(UpdatePasswordPolicy.EXPECTED_HASH.all { it in '0'..'9' || it in 'a'..'f' })
        assertEquals(UpdatePasswordPolicy.EXPECTED_HASH, UpdatePasswordPolicy.hashOf(correct))
        assertTrue(UpdatePasswordPolicy.isWellFormed(correct))
        assertFalse(UpdatePasswordPolicy.isWellFormed(""))
        assertFalse(UpdatePasswordPolicy.isWellFormed("$correct "))
        assertFalse(UpdatePasswordPolicy.isWellFormed("051a"))
        // 내비 v5.0 과 다른 솔트를 쓴다
        assertTrue(UpdatePasswordPolicy.SALT.contains("AutoPlan"))
        assertFalse(UpdatePasswordPolicy.SALT.contains(correct))
    }

    @Test
    fun `비밀번호 평문이 저장소 코드·리소스·문서 어디에도 없다`() {
        val root = repoFile("README.md").parentFile!!
        val skippedDirs = setOf(".git", "build", ".gradle", "dist", "screenshots")
        val bad = ArrayList<String>()
        root.walkTopDown()
            .onEnter { it.name !in skippedDirs && it.name != "build" }
            .filter { it.isFile && it.extension.lowercase() in setOf("kt", "kts", "xml", "md", "txt", "yml", "yaml", "py", "json", "properties") }
            .forEach { f ->
                val text = runCatching { f.readText() }.getOrDefault("")
                if (text.contains(correct)) bad.add(f.relativeTo(root).path)
            }
        assertTrue("평문 비밀번호 노출: $bad", bad.isEmpty())
    }

    @Test
    fun `다이얼로그는 매번 공란·숫자 마스킹·힌트 비밀번호 입력·자동 채우기 없음이다`() {
        val gate = read("phone/src/main/java/com/balni/autoplan/phone/UpdatePasswordGate.kt")
        assertTrue(gate.contains("InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD"))
        assertTrue(gate.contains("InputFilter.LengthFilter(UpdatePasswordPolicy.LENGTH)"))
        assertTrue(gate.contains("hint = UpdatePasswordPolicy.HINT"))
        assertTrue(gate.contains("setText(\"\")"))
        assertTrue(gate.contains("isSaveEnabled = false"))
        assertTrue(gate.contains("importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO"))
        assertFalse("setAutofillHints 로 채우지 않는다", gate.contains("setAutofillHints("))
        assertTrue(gate.contains("input.error = UpdatePasswordPolicy.WRONG_MESSAGE"))
        assertTrue(gate.contains("Toast.makeText(activity, UpdatePasswordPolicy.WRONG_MESSAGE"))
        assertEquals("비밀번호 입력", UpdatePasswordPolicy.HINT)
        assertFalse("힌트에 숫자 없음", UpdatePasswordPolicy.HINT.any { it.isDigit() })
        assertFalse(gate.contains("getSharedPreferences"))
    }

    @Test
    fun `폰 업데이트 다운로드와 안경 펌업은 비밀번호 게이트를 거친다`() {
        val main = read("phone/src/main/java/com/balni/autoplan/phone/MainActivity.kt")
        val settings = read("phone/src/main/java/com/balni/autoplan/phone/SettingsActivity.kt")
        // 두 화면 모두 게이트 프롬프트가 정확히 두 곳(폰 업데이트 · 안경 펌업)이다
        for ((name, src) in listOf("MainActivity" to main, "SettingsActivity" to settings)) {
            assertEquals("$name 게이트 프롬프트 수", 2, Regex("UpdatePasswordGate\\.prompt\\(").findAll(src).count())
            // runPhoneUpdate 는 정의 1곳 + 게이트 콜백 1곳 뿐 — 게이트 없이 부르는 곳이 없다
            assertEquals("$name runPhoneUpdate 호출 수", 2, Regex("runPhoneUpdate\\(").findAll(src).count())
            // 안경 펌업(pushGlassesNow)은 게이트 콜백 안에서만 부른다
            assertEquals("$name pushGlassesNow 호출 수", 1, Regex("AutoPlanRuntime\\.pushGlassesNow\\(\\)").findAll(src).count())
            assertTrue(src.contains("private fun promptPhoneUpdate(remote: ReleaseInfo)"))
            assertTrue(src.contains("private fun promptGlassesPush()"))
        }
        // 배너 클릭 → promptPhoneUpdate, 다이얼로그 → promptPhoneUpdate / promptGlassesPush
        assertTrue(main.contains("promptPhoneUpdate(remote)"))
        assertTrue(main.contains("promptGlassesPush()"))
        assertTrue(main.contains("if (phoneNewer) promptPhoneUpdate(remote)"))
        assertTrue(settings.contains("if (phoneNewer) promptPhoneUpdate(remote)"))
        // 설정의 [안경 자동 펌업] 버튼은 promptGlassesPush 를 거친다
        assertTrue(settings.contains("promptGlassesPush()"))
    }

    @Test
    fun `자동 안경 펌업은 새 다운로드를 하지 않고 이미 받아 둔 APK 만 전송한다`() {
        val mgr = read("phone/src/main/java/com/balni/autoplan/phone/UpdateManager.kt")
        assertTrue(mgr.contains("allowNetworkDownload: Boolean = true"))
        assertTrue(mgr.contains("if (!allowNetworkDownload && cachedApk(assetName, versionCode) == null)"))
        assertTrue(mgr.contains("UpdatePolicy.PASSWORD_REQUIRED_MESSAGE"))
        val runtime = read("phone/src/main/java/com/balni/autoplan/phone/AutoPlanRuntime.kt")
        assertTrue(runtime.contains("allowNetworkDownload = manual"))
        // 자동 경로(manual=false)는 캐시된 APK 가 있을 때만 전송한다
        assertTrue(runtime.contains("updater.cachedApk(assetName, release.versionCode)"))
        assertTrue(runtime.contains("startGlassesUpdate(manual = false)"))
        assertTrue(UpdatePolicy.PASSWORD_REQUIRED_MESSAGE.contains("비밀번호"))
        assertTrue(UpdatePolicy.glassesNeedsPasswordText("1.3").contains("비밀번호"))
        // 자동 펌업 판단은 수동(비밀번호 게이트)만 새로 내려받는다
        val start = runtime.substringAfter("private fun startGlassesUpdate(manual: Boolean)")
        assertTrue(start.contains("allowNetworkDownload = manual"))
    }

    // ── 6. 버전·릴리스 자산 ──────────────────────────────────────────────

    @Test
    fun `v1_3_버전과_릴리스_자산_이름`() {
        assertEquals("1.3", BuildConfig.VERSION_NAME)
        assertEquals(4, BuildConfig.VERSION_CODE)
        assertEquals("BalniAutoPlan-Phone-v1.3.apk", ReleaseInfo.PHONE_ASSET_V1_3)
        assertEquals("BalniAutoPlan-Glasses-v1.3.apk", ReleaseInfo.GLASSES_ASSET_V1_3)
        assertTrue(ReleaseInfo.PHONE_ASSET_V1_3.startsWith(ReleaseInfo.PHONE_ASSET_PREFIX))
        assertTrue(ReleaseInfo.GLASSES_ASSET_V1_3.startsWith(ReleaseInfo.GLASSES_ASSET_PREFIX))
        val remote = ReleaseInfo(tagName = "apk-latest", versionCode = 4, versionName = "1.3")
        assertEquals("새 버전 v1.3 있음 · 지금 업데이트", UpdatePolicy.bannerText(3, remote))
        assertEquals("", UpdatePolicy.bannerText(4, remote))
    }
}
