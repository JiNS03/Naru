package com.daejeontransit.app.data.fav

import com.daejeontransit.app.data.subway.Direction

/**
 * 지하철 즐겨찾기를 화면에 쓸 (이름, 방향 표시).
 * 이름은 크게("갈마역"), 방향은 옆에 작은 표시("판암행")로 나눠 쓴다.
 * - 기본 이름("갈마역 판암행")이나 역·방향이 다 들어간 이름 → ("갈마역", "판암행")
 * - 역 이름만 넣어 바꾼 이름("갈마역") → ("갈마역", "판암행")
 * - 역 이름 없이 바꾼 이름("집 앞") → ("집 앞", "갈마역 · 판암행") : 어느 역인지 방향 표시에 같이 쓴다
 */
object SubwayFavorites {
    fun labels(favorite: Favorite): Pair<String, String> {
        val direction = runCatching { Direction.valueOf(favorite.direction ?: Direction.BANSEOK.name) }.getOrDefault(Direction.BANSEOK)
        val station = favorite.placeKey
        val title = favorite.title.trim()
        return when {
            title.contains(station) && title.contains(direction.shortLabel) -> "${station}역" to direction.shortLabel
            title.contains(station) -> title to direction.shortLabel
            else -> title to "${station}역 · ${direction.shortLabel}"
        }
    }
}
