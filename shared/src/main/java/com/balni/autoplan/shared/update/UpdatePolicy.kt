package com.balni.autoplan.shared.update

/**
 * 「업데이트 확인 · 자동 펌업」 판단 규칙.
 * 안경 앱 버전은 안경이 접속할 때 `version_info` 로 알려 준다.
 */
object UpdatePolicy {

    const val UNKNOWN_VERSION_CODE = -1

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
