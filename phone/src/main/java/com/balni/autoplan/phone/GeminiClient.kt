package com.balni.autoplan.phone

import android.util.Log
import com.balni.autoplan.shared.model.ParsedSchedule
import com.balni.autoplan.shared.parser.GeminiScheduleSupport
import com.balni.autoplan.shared.workflow.GeminiEnricher
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime

/**
 * 선택형 Gemini 무료 API 보강 — 사용자가 본인의 무료 API 키를 입력했을 때만 동작한다.
 *
 * · 키는 `x-goog-api-key` 헤더로 보내고 주소창·로그에 남기지 않는다.
 * · 2026-12 기준 무료 티어 Flash 계열 모델을 순서대로 시도한다.
 * · 실패(네트워크·한도·형식 오류)하면 null 을 돌려주어 온디바이스 파서 결과로 폴백한다.
 */
class GeminiClient(private val apiKeyProvider: () -> String) : GeminiEnricher {

    companion object {
        private const val TAG = "AutoPlanGemini"
        private const val TIMEOUT_MS = 15_000
        private const val MAX_RESPONSE = 200_000
    }

    override fun enrich(text: String, now: LocalDateTime): ParsedSchedule? {
        val key = apiKeyProvider().trim()
        if (key.isEmpty()) return null
        val body = GeminiScheduleSupport.buildRequestBody(text, now).toByteArray(Charsets.UTF_8)
        for (model in GeminiScheduleSupport.MODELS) {
            val response = post(key, GeminiScheduleSupport.endpoint(model), body)
            if (response != null) {
                // 모델이 응답했으면 그 결과로 끝낸다 (일정 없음이면 null)
                return GeminiScheduleSupport.parseResponse(response, now)
            }
        }
        Log.w(TAG, "Gemini 보강 실패 — 온디바이스 결과로 폴백")
        return null
    }

    private fun post(key: String, url: String, body: ByteArray): String? {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("x-goog-api-key", key)
            }
            connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            if (code != 200) {
                Log.w(TAG, "Gemini HTTP $code (${url.substringAfterLast('/')})")
                return null
            }
            connection.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (out.size() < MAX_RESPONSE) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, minOf(read, MAX_RESPONSE - out.size()))
                }
                return out.toString("UTF-8")
            }
        } catch (e: IOException) {
            Log.w(TAG, "Gemini 요청 실패: ${e.message}")
            return null
        } catch (e: Exception) {
            Log.w(TAG, "Gemini 요청 오류: ${e.message}")
            return null
        } finally {
            try { connection?.disconnect() } catch (_: Exception) {}
        }
    }
}
