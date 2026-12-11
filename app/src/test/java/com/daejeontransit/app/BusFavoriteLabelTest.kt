package com.daejeontransit.app

import com.daejeontransit.app.data.fav.BusFavorites
import com.daejeontransit.app.data.fav.Favorite
import com.daejeontransit.app.data.fav.FavoriteType
import org.junit.Assert.assertEquals
import org.junit.Test

class BusFavoriteLabelTest {
    @Test fun `노선 즐겨찾기는 저장된 이름에서 버스 번호와 정류장을 나눈다`() {
        val f = BusFavorites.newRouteAtStop("43210", "시청", "608", "30300100")
        assertEquals("608" to "시청", BusFavorites.labels(f, "999"))
    }

    @Test fun `급행 노선 이름도 그대로`() {
        val f = BusFavorites.newRouteAtStop("43210", "대동역3번출구", "급행1", "30300200")
        assertEquals("급행1" to "대동역3번출구", BusFavorites.labels(f, null))
    }

    @Test fun `정류장 전체 즐겨찾기는 지금 먼저 오는 버스 번호를 쓴다`() {
        val f = Favorite(type = FavoriteType.BUS_STOP, placeKey = "43210", title = "시청")
        assertEquals("608" to "시청", BusFavorites.labels(f, "608"))
        assertEquals(null to "시청", BusFavorites.labels(f, null))
    }

    @Test fun `이름을 바꾼 노선 즐겨찾기는 오는 버스 번호와 바꾼 이름`() {
        val f = Favorite(type = FavoriteType.BUS_STOP, placeKey = "43210", title = "집 앞 버스", routeFilter = "30300100")
        assertEquals("608" to "집 앞 버스", BusFavorites.labels(f, "608"))
    }
}
