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

    @Test fun `위젯 높이에 맞는 줄 수`() {
        assertEquals(1, TransitWidget.rowsFor(110f))
        assertEquals(3, TransitWidget.rowsFor(221f))
        assertEquals(6, TransitWidget.rowsFor(500f))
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
