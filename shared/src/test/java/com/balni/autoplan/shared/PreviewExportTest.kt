package com.balni.autoplan.shared

import com.balni.autoplan.shared.hud.HudFrame
import com.balni.autoplan.shared.hud.HudLayoutEngine
import com.balni.autoplan.shared.model.RegisteredSchedule
import com.balni.autoplan.shared.protocol.KeywordAlertMessage
import com.balni.autoplan.shared.protocol.ScheduleMessage
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 미리보기용 HUD 프레임 내보내기.
 * 실제 [HudLayoutEngine] 이 계산한 좌표를 JSON 으로 떨어뜨려, 안경 480×640 미리보기 이미지가
 * 기기에서 그려질 배치와 똑같이 나오게 한다. (테스트라기보다 빌드 후 검증 도구)
 */
class PreviewExportTest {

    private val outDir = File("/workspace/downloads/balni-autoplan")
    private val zone = ZoneId.of("Asia/Seoul")

    private fun millis(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()

    private val newSchedule = RegisteredSchedule(
        id = "preview-new",
        eventId = 1234,
        calendarId = 7,
        calendarName = "ssil247@gmail.com · 내 캘린더",
        title = "치과 예약",
        startMillis = millis(2026, 12, 19, 15, 0),
        endMillis = millis(2026, 12, 19, 16, 0),
        location = "강남역 3번 출구",
        matchedKeyword = "예약",
        sourcePackage = "com.kakao.talk",
        sourceLabel = "카카오톡",
        rawHash = "0123456789abcdef0123456789abcdef",
        rawPreview = "내일 오후 3시 강남역 3번 출구에서 치과 예약 있어요",
        registeredAtMillis = millis(2026, 12, 18, 11, 20),
        undone = false
    )

    private val todayEvents = listOf(
        RegisteredSchedule(
            id = "preview-a",
            eventId = 1231,
            calendarId = 7,
            calendarName = "ssil247@gmail.com · 내 캘린더",
            title = "팀 회의",
            startMillis = millis(2026, 12, 22, 9, 0),
            endMillis = millis(2026, 12, 22, 10, 0),
            location = "본사 3층",
            matchedKeyword = "회의",
            sourcePackage = "share-sheet",
            sourceLabel = "공유 시트",
            rawHash = "aaaa",
            registeredAtMillis = millis(2026, 12, 18, 11, 12),
            undone = false
        ),
        RegisteredSchedule(
            id = "preview-b",
            eventId = 1232,
            calendarId = 7,
            calendarName = "ssil247@gmail.com · 내 캘린더",
            title = "병원 정기검진",
            startMillis = millis(2026, 12, 25, 10, 30),
            endMillis = millis(2026, 12, 25, 11, 30),
            location = "서울성모병원",
            matchedKeyword = "병원",
            sourcePackage = "com.google.android.apps.messaging",
            sourceLabel = "구글 메시지",
            rawHash = "bbbb",
            registeredAtMillis = millis(2026, 12, 18, 11, 14),
            undone = false
        ),
        newSchedule
    ).sortedBy { it.startMillis }

    private val message = ScheduleMessage(newSchedule, todayEvents, millis(2026, 12, 18, 11, 20))

    private val keywordAlert = KeywordAlertMessage(
        id = "preview-kw",
        matchedKeyword = "생일",
        title = "우리 가족방",
        sourcePackage = "com.kakao.talk",
        sourceLabel = "카카오톡",
        text = "다음 주쯤 어머니 생신 생일인데 같이 챙기자 · 시간 되는 사람 알려 줘",
        receivedAtMillis = millis(2026, 12, 18, 11, 22)
    )

    @Test
    fun `HUD 프레임을 미리보기용 JSON 으로 내보낸다`() {
        outDir.mkdirs()
        write("hud_480_summary.json", HudLayoutJson.build(message, detail = false, width = 480, height = 640))
        write("hud_480_detail.json", HudLayoutJson.build(message, detail = true, width = 480, height = 640))
        write("hud_480_waiting.json", HudLayoutJson.build(null, detail = false, width = 480, height = 640))
        write("hud_480_keyword_alert.json", HudLayoutJson.buildAlert(keywordAlert, width = 480, height = 640))
    }

    private fun write(name: String, json: String) {
        File(outDir, name).writeText(json, Charsets.UTF_8)
    }

    /** HudFrame → 미리보기 렌더러가 읽는 JSON */
    object HudLayoutJson {
        fun build(message: ScheduleMessage?, detail: Boolean, width: Int, height: Int): String {
            val frame = HudLayoutEngine.build(
                message = message,
                btConnected = message != null,
                detail = detail,
                width = width,
                height = height
            )
            return frameJson(frame)
        }

        fun buildAlert(alert: KeywordAlertMessage, width: Int, height: Int): String {
            val frame = HudLayoutEngine.build(
                message = null,
                btConnected = true,
                detail = false,
                width = width,
                height = height,
                keywordAlert = alert
            )
            return frameJson(frame)
        }

        private fun frameJson(frame: HudFrame): String {
            val width = frame.width
            val height = frame.height
            val sb = StringBuilder()
            sb.append("{")
            sb.append("\"width\":").append(width).append(",")
            sb.append("\"height\":").append(height).append(",")
            sb.append("\"texts\":[")
            frame.texts.forEachIndexed { i, t ->
                if (i > 0) sb.append(",")
                sb.append("{")
                sb.append("\"text\":\"").append(esc(t.text)).append("\",")
                sb.append("\"x\":").append(t.x).append(",")
                sb.append("\"baseline\":").append(t.baseline).append(",")
                sb.append("\"size\":").append(t.sizePx).append(",")
                sb.append("\"align\":\"").append(t.align.name).append("\",")
                sb.append("\"bold\":").append(t.bold).append(",")
                sb.append("\"shade\":\"").append(t.shade.name).append("\"")
                sb.append("}")
            }
            sb.append("],\"rules\":[")
            frame.rules.forEachIndexed { i, r ->
                if (i > 0) sb.append(",")
                sb.append("{\"x1\":").append(r.x1).append(",\"y1\":").append(r.y1)
                    .append(",\"x2\":").append(r.x2).append(",\"y2\":").append(r.y2)
                    .append(",\"shade\":\"").append(r.shade.name).append("\"}")
            }
            sb.append("],\"boxes\":[")
            frame.boxes.forEachIndexed { i, b ->
                if (i > 0) sb.append(",")
                sb.append("{\"x\":").append(b.x).append(",\"y\":").append(b.y)
                    .append(",\"w\":").append(b.w).append(",\"h\":").append(b.h)
                    .append(",\"shade\":\"").append(b.shade.name).append("\"}")
            }
            sb.append("]}")
            return sb.toString()
        }

        private fun esc(s: String): String = s
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
    }
}
