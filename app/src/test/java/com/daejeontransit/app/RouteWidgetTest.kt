package com.daejeontransit.app

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.daejeontransit.app.data.directions.TravelMode
import com.daejeontransit.app.widget.RoutePick
import com.daejeontransit.app.widget.RouteRowText
import com.daejeontransit.app.widget.RouteWidgetConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** '나루 경로' 위젯 설정 저장과 한 줄 글 */
class RouteWidgetTest {
    @Test fun `설정을 저장했다 읽으면 같다`() {
        val c = RouteWidgetConfig("집", 36.3504, 127.3845, "KAIST 본원", 36.3721, 127.3604, TravelMode.BUS, 1, 3, false, 0)
        val p = mutablePreferencesOf()
        c.write(p)
        assertEquals(c, RouteWidgetConfig.read(p))
        assertTrue(c.ready)
        assertEquals("집 → KAIST 본원", c.header)
    }

    @Test fun `대전 밖이거나 깨진 좌표는 비운다`() {
        val p = mutablePreferencesOf()
        RouteWidgetConfig("서울", 37.56, 126.97, "KAIST", 36.37, 127.36).write(p)
        val r = RouteWidgetConfig.read(p)
        assertEquals("", r.fromName)
        assertFalse(r.ready)
        assertEquals("나루 경로", RouteWidgetConfig.read(mutablePreferencesOf()).header)
    }

    @Test fun `한 줄 글`() {
        assertEquals("608 → 911", RouteRowText.title(listOf("608", "911")))
        assertEquals("걸어서", RouteRowText.title(emptyList()))
        assertEquals("환승 없이 · 23분", RouteRowText.small(0, 22 * 60 + 10))
        assertEquals("환승 1 · 37분", RouteRowText.small(1, 37 * 60))
        assertEquals("곧", RouteRowText.big(0))
        assertEquals("5분", RouteRowText.big(5))
        assertEquals("–", RouteRowText.big(null))
        assertEquals("18:07 도착 · 파라곤아파트 승차", RouteRowText.subtitle("18:07", "파라곤아파트"))
        assertEquals("18:22 도착", RouteRowText.subtitle("18:22", null))
    }

    @Test fun `경로 위젯에서 앱으로 넘기는 값은 형식을 검사한다`() {
        val ok = com.daejeontransit.app.data.directions.RouteLink.of("파라곤아파트", 36.35, 127.38, "서대전네거리역", 36.32, 127.41, "608 → 911|파라곤아파트")
        assertEquals("608 → 911|파라곤아파트", ok!!.signature)
        assertEquals("KAIST 본원", com.daejeontransit.app.data.directions.RouteLink.of("집", 36.35, 127.38, "KAIST 본원", 36.37, 127.36, null)!!.toName)
        // 대전 밖, 너무 긴 이름, 이상한 글자, 빈 이름은 거절
        assertEquals(null, com.daejeontransit.app.data.directions.RouteLink.of("집", 37.56, 126.97, "학교", 36.37, 127.36, null))
        assertEquals(null, com.daejeontransit.app.data.directions.RouteLink.of("가".repeat(21), 36.35, 127.38, "학교", 36.37, 127.36, null))
        assertEquals(null, com.daejeontransit.app.data.directions.RouteLink.of("<script>", 36.35, 127.38, "학교", 36.37, 127.36, null))
        assertEquals(null, com.daejeontransit.app.data.directions.RouteLink.of(" ", 36.35, 127.38, "학교", 36.37, 127.36, null))
        // 표시만 이상하면 표시만 버리고 출발·도착은 쓴다 (목록으로 열림)
        assertEquals(null, com.daejeontransit.app.data.directions.RouteLink.of("집", 36.35, 127.38, "학교", 36.37, 127.36, "a<b")!!.signature)
    }

    @Test fun `고른 경로는 저장했다 읽으면 같고, 형식이 틀리면 버린다`() {
        val picks = listOf(RoutePick(listOf("30300001", "30300045"), "608 → 911"), RoutePick(listOf("30300002"), "급행1"))
        val c = RouteWidgetConfig(fromName = "집", fromLat = 36.35, fromLng = 127.38, toName = "학교", toLat = 36.37, toLng = 127.36, picks = picks)
        val p = mutablePreferencesOf()
        c.write(p)
        assertEquals(picks, RouteWidgetConfig.read(p).picks)
        assertEquals(picks[0], RoutePick.decode(picks[0].encode()))
        assertEquals(null, RoutePick.decode("|608"))
        assertEquals(null, RoutePick.decode("303 00001|608"))
        assertEquals(null, RoutePick.decode("30300001|<b>"))
        assertEquals(null, RoutePick.decode("1>2>3>4>5|너무 많이 갈아탐"))
        // 출발·도착이 없으면 고른 경로도 비운다
        val q = mutablePreferencesOf()
        c.copy(fromName = "", fromLat = 0.0, fromLng = 0.0).write(q)
        assertEquals(emptyList<RoutePick>(), RouteWidgetConfig.read(q).picks)
    }
}
