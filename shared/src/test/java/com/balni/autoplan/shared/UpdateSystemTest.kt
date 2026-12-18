package com.balni.autoplan.shared

import com.balni.autoplan.shared.update.ApkTransfer
import com.balni.autoplan.shared.update.ReleaseInfo
import com.balni.autoplan.shared.update.ReleaseManifest
import com.balni.autoplan.shared.update.UpdatePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateSystemTest {

    private val releaseJson = """
        {
          "tag_name": "apk-latest",
          "name": "Balni 오토플랜 v1.0 (테스트 빌드)",
          "body": "Balni 오토플랜 v1.0\n\nVERSION_CODE=1\nVERSION_NAME=1.0\n",
          "published_at": "2026-12-18T03:00:00Z",
          "assets": [
            {"name": "BalniAutoPlan-Phone-v1.0.apk", "size": 6500000, "updated_at": "2026-12-18T03:00:00Z", "browser_download_url": "https://github.com/ssil247-boop/balni-autoplan/releases/download/apk-latest/BalniAutoPlan-Phone-v1.0.apk"},
            {"name": "BalniAutoPlan-Glasses-v1.0.apk", "size": 6300000, "updated_at": "2026-12-18T03:00:00Z", "browser_download_url": "https://github.com/ssil247-boop/balni-autoplan/releases/download/apk-latest/BalniAutoPlan-Glasses-v1.0.apk"},
            {"name": "sha256.txt", "size": 180, "updated_at": "2026-12-18T03:00:00Z", "browser_download_url": "https://github.com/ssil247-boop/balni-autoplan/releases/download/apk-latest/sha256.txt"}
          ]
        }
    """.trimIndent()

    @Test
    fun `v1_0 릴리스 JSON 에서 버전과 자산을 찾는다`() {
        val info = ReleaseManifest.parseReleaseJson(releaseJson)
        assertNotNull(info)
        assertEquals("apk-latest", info!!.tagName)
        assertEquals(1, info.versionCode)
        assertEquals("1.0", info.versionName)
        assertEquals("v1.0", info.displayVersion())
        assertNotNull(info.phoneApk)
        assertEquals(ReleaseInfo.PHONE_ASSET_V1_0, info.phoneApk!!.name)
        assertNotNull(info.glassesApk)
        assertEquals(ReleaseInfo.GLASSES_ASSET_V1_0, info.glassesApk!!.name)
        assertNotNull(info.sha256Asset)
        assertEquals(6_500_000L, info.phoneApk!!.size)
    }

    @Test
    fun `다음 버전 이름이 바뀌어도 접두사로 찾는다`() {
        val json = """
            {"tag_name":"apk-latest","body":"VERSION_CODE=2\nVERSION_NAME=1.1\n","assets":[
              {"name":"BalniAutoPlan-Phone-v1.1.apk","size":10,"browser_download_url":"https://x/p.apk"},
              {"name":"BalniAutoPlan-Glasses-v1.1.apk","size":20,"browser_download_url":"https://x/g.apk"},
              {"name":"sha256.txt","size":30,"browser_download_url":"https://x/s.txt"}
            ]}
        """.trimIndent()
        val info = ReleaseManifest.parseReleaseJson(json)!!
        assertEquals(2, info.versionCode)
        assertEquals("1.1", info.versionName)
        assertEquals("BalniAutoPlan-Phone-v1.1.apk", info.phoneApk?.name)
        assertEquals("BalniAutoPlan-Glasses-v1.1.apk", info.glassesApk?.name)
    }

    @Test
    fun `릴리스에 여러 버전 자산이 함께 있어도 본문 버전과 이름이 맞는 자산을 고른다`() {
        val json = """
            {"tag_name":"apk-latest","body":"VERSION_CODE=2\nVERSION_NAME=1.1\n","assets":[
              {"name":"BalniAutoPlan-Phone-v1.0.apk","size":10,"browser_download_url":"https://x/p10.apk"},
              {"name":"BalniAutoPlan-Glasses-v1.0.apk","size":20,"browser_download_url":"https://x/g10.apk"},
              {"name":"BalniAutoPlan-Phone-v1.1.apk","size":11,"browser_download_url":"https://x/p11.apk"},
              {"name":"BalniAutoPlan-Glasses-v1.1.apk","size":21,"browser_download_url":"https://x/g11.apk"},
              {"name":"sha256.txt","size":30,"browser_download_url":"https://x/s.txt"}
            ]}
        """.trimIndent()
        val info = ReleaseManifest.parseReleaseJson(json)!!
        assertEquals(2, info.versionCode)
        assertEquals("1.1", info.versionName)
        assertEquals("BalniAutoPlan-Phone-v1.1.apk", info.phoneApk?.name)
        assertEquals("BalniAutoPlan-Glasses-v1.1.apk", info.glassesApk?.name)
    }

    @Test
    fun `깨진 JSON 이나 GitHub 오류 응답은 null`() {
        assertNull(ReleaseManifest.parseReleaseJson("{\"message\":\"Not Found\"}"))
        assertNull(ReleaseManifest.parseReleaseJson("not json"))
        assertEquals(0, ReleaseManifest.versionCodeOf("버전 없음"))
        assertEquals("", ReleaseManifest.versionNameOf("버전 없음"))
    }

    @Test
    fun `sha256sum 형식 파싱과 대조`() {
        val hashA = "a".repeat(64)
        val hashB = "b".repeat(64)
        val text = """
            # comment
            $hashA  BalniAutoPlan-Phone-v1.0.apk
            $hashB *BalniAutoPlan-Glasses-v1.0.apk

            bad line
        """.trimIndent()
        val map = ReleaseManifest.parseSha256(text)
        assertEquals(hashA, map["BalniAutoPlan-Phone-v1.0.apk"])
        assertEquals(hashB, map["BalniAutoPlan-Glasses-v1.0.apk"])
        assertEquals(hashA, ReleaseManifest.sha256For(text, "BalniAutoPlan-Phone-v1.0.apk"))
        assertTrue(ReleaseManifest.sha256Matches(hashA, hashA.uppercase()))
        assertFalse(ReleaseManifest.sha256Matches(hashA, hashB))
        assertFalse(ReleaseManifest.sha256Matches(null, hashA))
        assertFalse(ReleaseManifest.sha256Matches("short", "short"))
    }

    @Test
    fun `업데이트 판단 - 새 버전 있음과 최신`() {
        val remote = ReleaseInfo(tagName = "apk-latest", versionCode = 2, versionName = "1.1")
        assertTrue(UpdatePolicy.isNewer(2, 1))
        assertFalse(UpdatePolicy.isNewer(1, 1))
        assertFalse(UpdatePolicy.isNewer(0, 1))
        assertFalse(UpdatePolicy.isNewer(null, 1))

        val current = ReleaseInfo(tagName = "apk-latest", versionCode = 1, versionName = "1.0")
        assertEquals("최신 버전 사용 중 (v1.0)", UpdatePolicy.phoneStatusText(1, "1.0", current))
        assertEquals("새 버전 있음 (v1.1) → 지금 업데이트", UpdatePolicy.phoneStatusText(1, "1.0", remote))
        assertEquals("", UpdatePolicy.bannerText(1, current))
        assertEquals("새 버전 v1.1 있음 · 지금 업데이트", UpdatePolicy.bannerText(1, remote))
        assertEquals("업데이트 정보를 확인하지 못했습니다", UpdatePolicy.phoneStatusText(1, "1.0", null))
    }

    @Test
    fun `안경 자동 펌업 판단`() {
        assertTrue(
            UpdatePolicy.shouldPushGlasses(
                glassesVersionCode = 1, remoteVersionCode = 2,
                autoPushEnabled = true, glassesConnected = true, alreadyPushedVersionCode = 0
            )
        )
        // 안경 버전이 이미 최신
        assertFalse(
            UpdatePolicy.shouldPushGlasses(2, 2, true, true, 0)
        )
        // 같은 버전을 이미 보냈으면 반복하지 않는다
        assertFalse(
            UpdatePolicy.shouldPushGlasses(1, 2, true, true, alreadyPushedVersionCode = 2)
        )
        // 자동 펌업 꺼짐·연결 없음
        assertFalse(UpdatePolicy.shouldPushGlasses(1, 2, false, true, 0))
        assertFalse(UpdatePolicy.shouldPushGlasses(1, 2, true, false, 0))
        // 버전을 모르는 예전 안경은 낮은 것으로 본다
        assertTrue(UpdatePolicy.shouldPushGlasses(null, 2, true, true, 0))
        assertEquals("안경 버전 미확인", UpdatePolicy.glassesVersionText(-1))
        assertEquals("안경 v1.0", UpdatePolicy.glassesVersionText(1, "1.0"))
    }

    @Test
    fun `전송 진행 문구와 APK 조각`() {
        assertEquals("안경 전송 중 50%...", UpdatePolicy.transferProgressText(1, 2))
        assertTrue(UpdatePolicy.transferDoneText("v1.0").contains("전송 완료"))
        assertTrue(UpdatePolicy.transferFailedText("끊김").contains("끊김"))
        assertEquals("새 버전 내려받는 중 50%...", UpdatePolicy.downloadProgressText(50, 100))

        val bytes = ByteArray(3072 * 3 + 10) { it.toByte() }
        assertEquals(4, ApkTransfer.totalChunks(bytes))
        assertEquals(3072, ApkTransfer.chunkAt(bytes, 0).size)
        assertEquals(10, ApkTransfer.chunkAt(bytes, 3).size)
        assertEquals(64, ApkTransfer.sha256Hex(bytes).length)
    }
}
