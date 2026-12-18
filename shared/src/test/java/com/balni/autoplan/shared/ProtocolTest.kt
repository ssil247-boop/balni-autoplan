package com.balni.autoplan.shared

import com.balni.autoplan.shared.model.ParseSource
import com.balni.autoplan.shared.model.RegisteredSchedule
import com.balni.autoplan.shared.protocol.ApkChunkInfo
import com.balni.autoplan.shared.protocol.ApkResult
import com.balni.autoplan.shared.protocol.ApkStartInfo
import com.balni.autoplan.shared.protocol.AutoPlanCodec
import com.balni.autoplan.shared.protocol.AutoPlanStatus
import com.balni.autoplan.shared.protocol.GlassesVersion
import com.balni.autoplan.shared.protocol.Protocol
import com.balni.autoplan.shared.protocol.ScheduleMessage
import com.balni.autoplan.shared.update.ApkTransfer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class ProtocolTest {

    private fun sample(id: String = "s1", title: String = "치과 예약", keyword: String = "예약") = RegisteredSchedule(
        id = id,
        eventId = 101,
        calendarId = 7,
        calendarName = "ssil247@gmail.com · 내 캘린더",
        title = title,
        startMillis = 1797564000000L,
        endMillis = 1797567600000L,
        location = "강남역 3번 출구",
        matchedKeyword = keyword,
        sourcePackage = "com.kakao.talk",
        sourceLabel = "카카오톡",
        rawHash = "0123456789abcdef0123456789abcdef",
        rawPreview = "내일 오후 3시 강남역에서 \"치과 예약\" 있어요\n줄바꿈 포함",
        registeredAtMillis = 1797559800000L,
        parseSource = ParseSource.ON_DEVICE
    )

    @Test
    fun `schedule 메시지 왕복 - 새 일정과 오늘 목록`() {
        val message = ScheduleMessage(
            newSchedule = sample("new"),
            todayEvents = listOf(sample("a", "팀 회의", "회의"), sample("new"), sample("b", "병원", "")),
            sentAtMillis = 1797559800000L
        )
        val json = AutoPlanCodec.encodeSchedule(message)
        assertFalse("BT 한 줄이어야 한다", json.contains('\n'))
        assertEquals(Protocol.MessageType.SCHEDULE, AutoPlanCodec.typeOf(json))

        val decoded = AutoPlanCodec.decodeSchedule(json)
        assertNotNull(decoded)
        assertEquals("new", decoded!!.newSchedule.id)
        assertEquals("치과 예약", decoded.newSchedule.title)
        assertEquals(1797564000000L, decoded.newSchedule.startMillis)
        assertEquals(1797567600000L, decoded.newSchedule.endMillis)
        assertEquals("강남역 3번 출구", decoded.newSchedule.location)
        assertEquals("예약", decoded.newSchedule.matchedKeyword)
        assertEquals("ssil247@gmail.com · 내 캘린더", decoded.newSchedule.calendarName)
        assertEquals("내일 오후 3시 강남역에서 \"치과 예약\" 있어요\n줄바꿈 포함", decoded.newSchedule.rawPreview)
        assertEquals(3, decoded.todayEvents.size)
        assertEquals(listOf("a", "new", "b"), decoded.todayEvents.map { it.id })
        assertEquals(1797559800000L, decoded.sentAtMillis)
        assertEquals(ParseSource.ON_DEVICE, decoded.newSchedule.parseSource)
    }

    @Test
    fun `status clear hello ack next 왕복`() {
        val status = AutoPlanCodec.encodeStatus(AutoPlanStatus("등록 대기", 2, "최근 등록 1건"))
        assertEquals(Protocol.MessageType.STATUS, AutoPlanCodec.typeOf(status))
        val decoded = AutoPlanCodec.decodeStatus(status)
        assertEquals("등록 대기", decoded!!.text)
        assertEquals(2, decoded.count)
        assertEquals("최근 등록 1건", decoded.message)

        assertEquals(Protocol.MessageType.CLEAR, AutoPlanCodec.typeOf(AutoPlanCodec.encodeClear()))
        assertEquals(Protocol.MessageType.HELLO, AutoPlanCodec.typeOf(AutoPlanCodec.encodeHello()))
        assertEquals(Protocol.MessageType.NEXT, AutoPlanCodec.typeOf(AutoPlanCodec.encodeNext()))
        assertTrue(AutoPlanCodec.encodeAck("s1").contains("\"id\":\"s1\""))
    }

    @Test
    fun `version_info 와 apk 펌업 메시지 왕복`() {
        val v = AutoPlanCodec.encodeVersionInfo(GlassesVersion(1, "1.0"))
        assertEquals(Protocol.MessageType.VERSION_INFO, AutoPlanCodec.typeOf(v))
        val dv = AutoPlanCodec.decodeVersionInfo(v)
        assertEquals(1, dv!!.versionCode)
        assertEquals("1.0", dv.versionName)

        val start = AutoPlanCodec.encodeApkStart(
            ApkStartInfo(12345, 5, "ab".repeat(32), 2, "1.1", ApkStartInfo.TARGET_GLASSES)
        )
        assertEquals(Protocol.MessageType.APK_START, AutoPlanCodec.typeOf(start))
        val ds = AutoPlanCodec.decodeApkStart(start)
        assertEquals(12345L, ds!!.totalSize)
        assertEquals(5, ds.totalChunks)
        assertEquals("ab".repeat(32), ds.sha256)
        assertEquals(2, ds.versionCode)
        assertEquals("glasses", ds.target)

        val chunk = AutoPlanCodec.encodeApkChunk(3, "QUJD")
        assertEquals(Protocol.MessageType.APK_CHUNK, AutoPlanCodec.typeOf(chunk))
        val dc = AutoPlanCodec.decodeApkChunk(chunk)
        assertEquals(3, dc!!.index)
        assertEquals("QUJD", dc.data)

        assertEquals(Protocol.MessageType.APK_END, AutoPlanCodec.typeOf(AutoPlanCodec.encodeApkEnd()))

        val result = AutoPlanCodec.encodeApkResult(ApkResult(true, "안경 앱 준비 완료"))
        assertEquals(Protocol.MessageType.APK_RESULT, AutoPlanCodec.typeOf(result))
        val dr = AutoPlanCodec.decodeApkResult(result)
        assertTrue(dr!!.ok)
        assertEquals("안경 앱 준비 완료", dr.message)

        assertNull(AutoPlanCodec.decodeSchedule(statusOrEmpty()))
        assertNull(AutoPlanCodec.decodeApkStart("{}"))
    }

    private fun statusOrEmpty(): String = AutoPlanCodec.encodeStatus(AutoPlanStatus("x"))

    @Test
    fun `APK 조각내기와 재조립`() {
        val bytes = ByteArray(10_000) { (it * 31 + 7).toByte() }
        val total = ApkTransfer.totalChunks(bytes)
        assertEquals(4, total)
        val chunks = (0 until total).map { i ->
            ApkTransfer.decodeChunk(ApkTransfer.encodeChunk(bytes, i))!!
        }
        assertArrayEquals(bytes, ApkTransfer.assemble(chunks, bytes.size.toLong()))
        assertEquals(ApkTransfer.sha256Hex(bytes), ApkTransfer.sha256Hex(ApkTransfer.assemble(chunks, bytes.size.toLong())))
        assertEquals(100, ApkTransfer.progressPercent(total, total))
        assertEquals(0, ApkTransfer.progressPercent(0, total))
        assertNull(ApkTransfer.decodeChunk("!!not-base64!!"))
    }

    @Test
    fun `무작위 한글 제목도 JSON 왕복이 깨지지 않는다`() {
        val rnd = Random(7)
        val alphabet = "가나다라마바사아자차카타파하 치과 예약 회의 \"따옴표\" \\역슬래시"
        repeat(20) { round ->
            val title = (1..20).map { alphabet[rnd.nextInt(alphabet.length)] }.joinToString("")
            val schedule = sample("id-$round", title)
            val msg = ScheduleMessage(schedule, listOf(schedule), 1797559800000L)
            val decoded = AutoPlanCodec.decodeSchedule(AutoPlanCodec.encodeSchedule(msg))!!
            assertEquals(title, decoded.newSchedule.title)
            assertEquals(title, decoded.todayEvents[0].title)
        }
    }
}
