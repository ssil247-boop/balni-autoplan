package com.balni.autoplan.shared.update

/**
 * 「업데이트 확인 · 자동 펌업」 판단 규칙.
 * 안경 앱 버전은 안경이 접속할 때 `version_info` 로 알려 준다.
 */
object UpdatePolicy {

    const val UNKNOWN_VERSION_CODE = -1

    /**
     * v1.3 — 사용자 지시("자동펌업은 모든앱에 항상설정"): 자동 펌업은 모든 Balni 앱과 같이 **항상 켜짐**.
     * 저장값·토글과 관계없이 켜진 상태로 동작하며, 설정 펌업 화면에 이 상태를 명확히 보여 준다.
     */
    const val AUTO_PUSH_ALWAYS_ON: Boolean = true

    /** `연결 시 안경 자동 펌업` — v1.3 부터 항상 켜짐 */
    fun glassesAutoPushEnabled(): Boolean = AUTO_PUSH_ALWAYS_ON

    /** 설정 펌업 화면의 자동 펌업 상태 줄 */
    fun autoPushStatusText(): String =
        "● 자동 펌업: 항상 켜짐 (모든 Balni 앱 공통) — 연결된 안경에는 받아 둔 최신 앱을 자동 전송하고, 새 펌업 다운로드는 비밀번호를 입력하면 시작합니다."

    /** 자동 펌업 경로에 아직 내려받지 않은 새 안경 앱이 있을 때의 안내 (비밀번호 원문 없음) */
    fun glassesNeedsPasswordText(versionName: String): String {
        val v = if (versionName.isBlank()) "" else " v${versionName}"
        return "새 안경 앱${v} 있음 — 🔄 펌업 (업데이트) → `안경 자동 펌업`에서 비밀번호를 입력하면 내려받아 보냅니다"
    }

    /** 비밀번호 게이트를 거쳐야만 새 펌업 APK 를 내려받는다는 안내 (UpdateManager 자동 경로 차단 문구) */
    const val PASSWORD_REQUIRED_MESSAGE: String =
        "새 펌업 다운로드는 비밀번호를 입력해야 시작합니다"

    fun isNewer(remoteVersionCode: Int?, localVersionCode: Int): Boolean =
        remoteVersionCode != null && remoteVersionCode > 0 && remoteVersionCode > localVersionCode

    fun phoneStatusText(
        localVersionCode: Int,
        localVersionName: String,
        remote: ReleaseInfo?
    ): String = when {
        remote == null || remote.versionCode <= 0 -> "업데이트 정보를 확인하지 못했습니다"
        isNewer(remote.versionCode, localVersionCode) -> "새 버전 있음 (${remote.displayVersion()}) → 지금 업데이트"
        else -> "최신 버전 사용 중 (v$localVersionName)"
    }

    fun bannerText(localVersionCode: Int, remote: ReleaseInfo?): String =
        if (remote != null && isNewer(remote.versionCode, localVersionCode)) {
            "새 버전 ${remote.displayVersion()} 있음 · 지금 업데이트"
        } else {
            ""
        }

    fun glassesVersionText(versionCode: Int?, versionName: String = ""): String = when {
        versionCode == null || versionCode <= 0 -> "안경 버전 미확인"
        versionName.isNotBlank() -> "안경 v$versionName"
        else -> "안경 v$versionCode"
    }

    fun shouldPushGlasses(
        glassesVersionCode: Int?,
        remoteVersionCode: Int?,
        autoPushEnabled: Boolean,
        glassesConnected: Boolean,
        alreadyPushedVersionCode: Int = 0
    ): Boolean {
        if (!autoPushEnabled || !glassesConnected) return false
        val remote = remoteVersionCode ?: return false
        if (remote <= 0) return false
        if (alreadyPushedVersionCode >= remote) return false
        val glasses = glassesVersionCode ?: UNKNOWN_VERSION_CODE
        return glasses < remote
    }

    fun transferProgressText(sentChunks: Int, totalChunks: Int): String =
        "안경 전송 중 ${ApkTransfer.progressPercent(sentChunks, totalChunks)}%..."

    fun transferDoneText(versionName: String = ""): String {
        val v = if (versionName.isBlank()) "" else " ($versionName)"
        return "안경 앱 전송 완료$v — 안경 화면에서 설치를 확인하세요"
    }

    fun transferFailedText(reason: String): String =
        "안경 전송 실패${if (reason.isBlank()) "" else ": $reason"}"

    fun downloadProgressText(sentBytes: Long, totalBytes: Long): String {
        val pct = if (totalBytes <= 0L) 0 else ((sentBytes * 100) / totalBytes).toInt().coerceIn(0, 100)
        return "새 버전 내려받는 중 $pct%..."
    }
}
