package com.daejeontransit.app

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.daejeontransit.app.data.fav.FavGroup
import com.daejeontransit.app.data.fav.Favorite
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.widget.TransitWidget
import com.daejeontransit.app.widget.WidgetConfig
import com.daejeontransit.app.widget.WidgetKind
import com.daejeontransit.app.widget.WidgetSource
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetConfigTest {
    private val subA = Favorite(id = 1, type = FavoriteType.SUBWAY, placeKey = "시청", direction = "BANSEOK", title = "시청역 반석행", groupId = 10)
    private val busB = Favorite(id = 2, type = FavoriteType.BUS_STOP, placeKey = "12345", title = "집 앞", groupId = 20)
    private val subC = Favorite(id = 3, type = FavoriteType.SUBWAY, placeKey = "대동", direction = "PANAM", title = "대동역 판암행", groupId = 10)
    private val all = listOf(subA, busB, subC)

    @Test fun `기본은 즐겨찾기 순서대로 모두`() {
        assertEquals(all, WidgetConfig().select(all))
    }

    @Test fun `종류를 고르면 그 종류만`() {
        assertEquals(listOf(busB), WidgetConfig(kind = WidgetKind.BUS).select(all))
        assertEquals(listOf(subA, subC), WidgetConfig(kind = WidgetKind.SUBWAY).select(all))
    }

    @Test fun `그룹을 고르면 그 그룹만, 그룹이 없으면 빈 목록`() {
        assertEquals(listOf(subA, subC), WidgetConfig(source = WidgetSource.GROUP, groupId = 10).select(all))
        assertEquals(emptyList<Favorite>(), WidgetConfig(source = WidgetSource.GROUP, groupId = null).select(all))
    }

    @Test fun `직접 고르면 고른 순서대로, 지운 즐겨찾기는 빠진다`() {
        val c = WidgetConfig(source = WidgetSource.PICK, picked = listOf(3, 99, 1))
        assertEquals(listOf(subC, subA), c.select(all))
    }

    @Test fun `제목이 비면 그룹 이름 또는 즐겨찾기`() {
        val groups = listOf(FavGroup(id = 10, name = "출근", startMinute = 0, endMinute = 0))
        assertEquals("출근", WidgetConfig(source = WidgetSource.GROUP, groupId = 10).header(groups))
        assertEquals("즐겨찾기", WidgetConfig().header(groups))
        assertEquals("우리 집", WidgetConfig(title = "우리 집").header(groups))
    }

    @Test fun `저장한 설정을 그대로 읽는다`() {
        val c = WidgetConfig(WidgetSource.PICK, 10, listOf(3, 1), WidgetKind.BUS, "아침", false)
        val p = mutablePreferencesOf()
        c.write(p)
        assertEquals(c, WidgetConfig.read(p))
    }

    @Test fun `비어 있거나 깨진 값은 기본값`() {
        assertEquals(WidgetConfig(), WidgetConfig.read(mutablePreferencesOf()))
    }
}

class WidgetLookConfigTest {
    @Test fun `배경 투명도와 글자색을 저장하고 읽는다`() {
        val c = com.daejeontransit.app.widget.WidgetConfig(bgOpacity = 40, textTone = com.daejeontransit.app.widget.WidgetTextTone.LIGHT)
        val p = androidx.datastore.preferences.core.mutablePreferencesOf()
        c.write(p)
        org.junit.Assert.assertEquals(c, com.daejeontransit.app.widget.WidgetConfig.read(p))
    }

    @Test fun `예전 위젯은 불투명 배경과 자동 글자색`() {
        val c = com.daejeontransit.app.widget.WidgetConfig.read(androidx.datastore.preferences.core.mutablePreferencesOf())
        org.junit.Assert.assertEquals(100, c.bgOpacity)
        org.junit.Assert.assertEquals(com.daejeontransit.app.widget.WidgetTextTone.AUTO, c.textTone)
    }
}

/** 정류장 즐겨찾기를 버스마다 나누기 */
class StopRowsTest {
    private fun arr(no: String, id: String, sec: Int, waiting: Boolean = false) = com.daejeontransit.app.data.bus.BusArrival(
        routeNo = no, routeId = id, seconds = sec, message = if (waiting) com.daejeontransit.app.data.bus.BusArrival.WAITING_MESSAGE else null,
    )
    private val data = com.daejeontransit.app.data.bus.StopArrivals(
        stopId = "23220", fetchedAt = 0,
        arrivals = listOf(arr("612", "30300200", 400), arr("608", "30300130", 100), arr("608", "30300130", 900), arr("급행1", "30300100", 0, waiting = true)),
    )
    private val stop = com.daejeontransit.app.data.fav.Favorite(type = com.daejeontransit.app.data.fav.FavoriteType.BUS_STOP, placeKey = "23220", title = "파라곤아파트")

    @Test fun `고른 노선이 없으면 오는 버스마다, 먼저 오는 순서로`() {
        val parts = com.daejeontransit.app.widget.StopRows.split(stop, data)
        org.junit.Assert.assertEquals(listOf("30300130", "30300200", "30300100"), parts.map { it.routeFilter })
        org.junit.Assert.assertEquals("608번 · 파라곤아파트", parts.first().title)
    }

    @Test fun `고른 노선이 있으면 고른 순서대로, 지금 안 와도 줄을 만든다`() {
        val parts = com.daejeontransit.app.widget.StopRows.split(stop.copy(routeFilter = "30300200,30300999,30300130"), data)
        org.junit.Assert.assertEquals(listOf("30300200", "30300999", "30300130"), parts.map { it.routeFilter })
        org.junit.Assert.assertEquals("612번 · 파라곤아파트", parts.first().title)
    }

    @Test fun `도착 정보가 없으면 정류장 한 줄 그대로`() {
        org.junit.Assert.assertEquals(listOf(stop), com.daejeontransit.app.widget.StopRows.split(stop, null))
    }

    @Test fun `새벽 1시 30분부터 4시 59분까지는 주기 작업이 버스 정보를 받지 않는다`() {
        fun t(h: Int, m: Int) = java.time.LocalTime.of(h, m)
        org.junit.Assert.assertFalse(com.daejeontransit.app.widget.isBusQuietHour(t(1, 29)))
        org.junit.Assert.assertTrue(com.daejeontransit.app.widget.isBusQuietHour(t(1, 30)))
        org.junit.Assert.assertTrue(com.daejeontransit.app.widget.isBusQuietHour(t(4, 59)))
        org.junit.Assert.assertFalse(com.daejeontransit.app.widget.isBusQuietHour(t(5, 0)))
        org.junit.Assert.assertFalse(com.daejeontransit.app.widget.isBusQuietHour(t(23, 30)))
    }
}
