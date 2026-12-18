package com.daejeontransit.app

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.daejeontransit.app.data.directions.TravelMode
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
}
