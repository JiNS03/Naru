package com.daejeontransit.app.data.fav

import com.daejeontransit.app.data.bus.parseRouteFilter

/**
 * 버스 즐겨찾기는 두 가지다. 둘 다 BUS_STOP 한 종류로 저장하므로 DB 구조를 바꿀 필요가 없다.
 * - 정류장 전체: routeFilter 가 비어 있음. 그 정류장에 오는 모든 노선을 보여 준다.
 * - 정류장의 노선 하나: routeFilter 에 노선ID 8자리 하나. "국립중앙과학관입구의 301번"처럼 그 버스만 보여 준다.
 * 정류장은 표지판 번호(5자리)나 정류소ID(7자리) 어느 쪽으로 저장됐든 찾을 수 있게 [stopIds] 를 여러 개 받는다.
 */
object BusFavorites {
    fun stop(favorites: List<Favorite>, stopIds: Set<String>): Favorite? =
        favorites.firstOrNull { it.type == FavoriteType.BUS_STOP && it.placeKey in stopIds && it.routeFilter.isBlank() }

    fun routeAtStop(favorites: List<Favorite>, stopIds: Set<String>, routeId: String): Favorite? =
        favorites.firstOrNull {
            it.type == FavoriteType.BUS_STOP && it.placeKey in stopIds && parseRouteFilter(it.routeFilter) == setOf(routeId)
        }

    fun newRouteAtStop(stopId: String, stopName: String, routeName: String, routeId: String): Favorite =
        Favorite(
            type = FavoriteType.BUS_STOP,
            placeKey = stopId,
            title = "${routeName}번 · $stopName",
            routeFilter = routeId,
        )

    /**
     * 화면에 쓸 (버스 번호, 정류장 이름). 버스 번호를 크게, 정류장을 그 아래 작게 쓴다.
     * 노선 즐겨찾기("608번 · 시청")는 저장된 이름에서 나누고, 이름을 바꿨으면 [arrivingRoute] 를 번호로 쓴다.
     * 정류장 전체 즐겨찾기는 지금 먼저 오는 버스 번호([arrivingRoute])를 번호로 쓴다. 번호를 모르면 null.
     */
    fun labels(favorite: Favorite, arrivingRoute: String?): Pair<String?, String> {
        val m = ROUTE_TITLE.matchEntire(favorite.title)
        if (parseRouteFilter(favorite.routeFilter).size == 1 && m != null) return m.groupValues[1] to m.groupValues[2]
        return arrivingRoute to favorite.title
    }

    /** 사용자 글은 짧게 (위젯·카드 한 줄) */
    const val MAX_NOTE = 15

    /**
     * 방향 표시: 사용자가 적은 글이 있으면 그것, 없으면 "OO 방면". 둘 다 없으면 null.
     * 기점·종점 이름이 화면에서 너무 눈에 띄어, 노선 번호 아래 작은 글로 쓴다.
     */
    fun directionLabel(favorite: Favorite, destination: String?): String? =
        favorite.note.trim().take(MAX_NOTE).ifBlank { null } ?: destination?.takeIf { it.isNotBlank() }?.let { "$it 방면" }

    private val ROUTE_TITLE = Regex("""^(.+?)번 · (.+)$""")

    /** "급행1", "201" 처럼 화면에 보일 노선 이름. 급행·첨단은 번호 앞에 붙여 같은 번호의 다른 노선과 구분한다. */
    fun routeName(routeNo: String, routeType: String?): String =
        if (routeType == "급행" || routeType == "첨단") "$routeType$routeNo" else routeNo
}
