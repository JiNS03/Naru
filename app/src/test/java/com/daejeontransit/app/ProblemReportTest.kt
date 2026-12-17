package com.daejeontransit.app

import com.daejeontransit.app.data.ProblemReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** 문제 보내기: 개인 정보 가리기와 보낼 글 모양 */
class ProblemReportTest {
    private val info = ProblemReport.AppInfo("1.0.9", 19, 37, "samsung SM-S918N")

    @Test fun `좌표·주소 뒤 값·전화번호·메일·토큰은 가린다`() {
        val raw = "위치 36.350412,127.384519 요청 https://proxy.example.dev/arrivals?stopId=23220&x=1 " +
            "연락 010-1234-5678 a.b+c@gmail.com X-App-Token: abc123 key=secret"
        val out = ProblemReport.sanitize(raw)
        assertFalse(out, out.contains("36.350412"))
        assertFalse(out, out.contains("127.384519"))
        assertFalse(out, out.contains("stopId=23220"))
        assertFalse(out, out.contains("010-1234-5678"))
        assertFalse(out, out.contains("gmail.com"))
        assertFalse(out, out.contains("abc123"))
        assertFalse(out, out.contains("secret"))
        assertTrue(out, out.contains("https://proxy.example.dev/arrivals?…"))
    }

    @Test fun `정류장 번호나 버전 같은 짧은 숫자는 그대로`() {
        assertEquals("정류장 23220, 608번, 1.0.9", ProblemReport.sanitize("정류장 23220, 608번, 1.0.9"))
    }

    @Test fun `멈춤 기록에는 시각·버전·예외 위치가 들어가고 길면 자른다`() {
        val e = IllegalStateException("좌표 36.123456 에서 실패")
        val text = ProblemReport.crashText(e, "main", info, LocalDateTime.of(2026, 12, 17, 9, 30, 5))
        assertTrue(text.startsWith("멈춘 시각: 2026-12-17 09:30:05"))
        assertTrue(text.contains("앱: 1.0.9 (19)"))
        assertTrue(text.contains("IllegalStateException"))
        assertTrue(text.contains("ProblemReportTest"))
        assertFalse(text.contains("36.123456"))

        val long = RuntimeException("x".repeat(ProblemReport.MAX_TRACE * 2))
        assertTrue(ProblemReport.crashText(long, "main", info, LocalDateTime.now()).length < ProblemReport.MAX_TRACE + 300)
    }

    @Test fun `보낼 글 - 적은 내용, 버전, 휴대폰, 멈춤 기록`() {
        val text = ProblemReport.reportText("  위젯 시간이 안 바뀌어요  ", info, "멈춘 시각: …")
        assertTrue(text.startsWith("[나루 문제 보고]\n위젯 시간이 안 바뀌어요"))
        assertTrue(text.contains("앱 버전: 1.0.9 (19)"))
        assertTrue(text.contains("휴대폰: samsung SM-S918N · 안드로이드 API 37"))
        assertTrue(text.contains("--- 마지막 멈춤 기록 ---\n멈춘 시각: …"))
        assertTrue(ProblemReport.reportText("", info, null).contains("(적은 내용 없음)"))
        assertFalse(ProblemReport.reportText("", info, null).contains("멈춤 기록"))
        assertTrue(ProblemReport.reportText("가".repeat(900), info, null).length < 700)
    }
}
