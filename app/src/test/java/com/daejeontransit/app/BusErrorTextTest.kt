package com.daejeontransit.app

import com.daejeontransit.app.data.bus.busErrorText
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class BusErrorTextTest {
    private fun http(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody(null)))

    @Test fun `시간 초과는 영어 그대로가 아니라 한국어 안내`() {
        val t = busErrorText(SocketTimeoutException("timeout"))
        assertFalse(t.contains("timeout"))
        assertEquals("응답이 늦어요. 잠시 뒤 다시 눌러 주세요.", t)
    }

    @Test fun `서버 코드별 안내`() {
        assertEquals("버스 정보 서버가 응답하지 않아요. 잠시 뒤 다시 눌러 주세요.", busErrorText(http(504)))
        assertEquals("요청이 많아요. 잠시 뒤 다시 눌러 주세요.", busErrorText(http(429)))
        assertEquals("인터넷 연결을 확인해 주세요.", busErrorText(UnknownHostException("x")))
    }

    @Test fun `원본 하루 한도 초과(503 quota_exceeded)는 따로 안내하고, 다른 503 은 그대로`() {
        val quota = HttpException(Response.error<Any>(503, """{"error":"quota_exceeded"}""".toResponseBody(null)))
        assertEquals("오늘 버스 정보 조회가 많아 잠시 쉬고 있어요. 10분쯤 뒤 다시 확인해 주세요.", busErrorText(quota))
        // 본문은 엿보기만 해서 다시 불러도 같다
        assertEquals("오늘 버스 정보 조회가 많아 잠시 쉬고 있어요. 10분쯤 뒤 다시 확인해 주세요.", busErrorText(quota))
        assertEquals("버스 정보 서버가 응답하지 않아요. 잠시 뒤 다시 눌러 주세요.", busErrorText(http(503)))
    }

    @Test fun `앱이 만든 한국어 안내는 그대로`() {
        assertEquals("정류장 번호는 표지판의 5자리 숫자예요", busErrorText(IllegalArgumentException("정류장 번호는 표지판의 5자리 숫자예요")))
    }
}
