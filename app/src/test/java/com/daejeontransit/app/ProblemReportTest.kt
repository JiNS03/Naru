package com.daejeontransit.app

import com.daejeontransit.app.data.ProblemReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 문제 보내기: 개인 정보 가리기와 보낼 글 모양 */
class ProblemReportTest {
    private val info = ProblemReport.AppInfo("1.0.10", 20, 37, "samsung SM-S918N")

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

    @Test fun `보낼 글 - 적은 내용, 버전, 휴대폰`() {
        val text = ProblemReport.reportText("  위젯 시간이 안 바뀌어요  ", info)
        assertTrue(text.startsWith("[나루 문제 보고]\n위젯 시간이 안 바뀌어요"))
        assertTrue(text.contains("앱 버전: 1.0.10 (20)"))
        assertTrue(text.contains("휴대폰: samsung SM-S918N · 안드로이드 API 37"))
        assertTrue(ProblemReport.reportText("", info).contains("(적은 내용 없음)"))
        assertTrue(ProblemReport.reportText("가".repeat(900), info).length < 700)
    }
}
