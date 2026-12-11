package com.daejeontransit.app

import com.daejeontransit.app.data.fav.Favorite
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.data.fav.SubwayFavorites
import org.junit.Assert.assertEquals
import org.junit.Test

class SubwayFavoriteLabelTest {
    private fun fav(title: String) = Favorite(type = FavoriteType.SUBWAY, placeKey = "갈마", direction = "PANAM", title = title)

    @Test fun `기본 이름은 역 이름과 방향 표시로 나눈다`() {
        assertEquals("갈마역" to "판암행", SubwayFavorites.labels(fav("갈마역 판암행")))
    }

    @Test fun `역 이름만 남긴 이름도 방향은 따로 보인다`() {
        assertEquals("갈마역" to "판암행", SubwayFavorites.labels(fav("갈마역")))
    }

    @Test fun `역 이름 없이 바꾼 이름이면 방향 표시에 역도 쓴다`() {
        assertEquals("집 앞" to "갈마역 · 판암행", SubwayFavorites.labels(fav("집 앞")))
    }
}
