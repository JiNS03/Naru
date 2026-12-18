package com.daejeontransit.app.data.directions

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 경로 위젯 한 줄을 눌렀을 때 앱 길찾기에서 그 경로를 바로 열기 위한 값.
 * 출발·도착 좌표와 이름, 그리고 어떤 경로였는지 알아볼 표시([signature]: 탈것 이름들 + 처음 타는 곳).
 * 앱을 다른 앱도 열 수 있어서 [of] 에서 형식을 검사한다 (대전 안 좌표, 짧은 이름, 정해진 글자만).
 */
data class RouteLink(
    val fromName: String,
    val fromLat: Double,
    val fromLng: Double,
    val toName: String,
    val toLat: Double,
    val toLng: Double,
    val signature: String?,
) {
    companion object {
        const val MAX_NAME = 20
        const val MAX_SIGNATURE = 120
        /** 이름·표시에 쓸 수 있는 글자: 한글·영숫자·공백과 몇 가지 기호 */
        private val SAFE = Regex("""^[\p{IsHangul}\p{L}\p{N} .,·()\-_→|/&']+$""")

        /** 값이 하나라도 이상하면 null */
        fun of(fromName: String?, fromLat: Double, fromLng: Double, toName: String?, toLat: Double, toLng: Double, signature: String?): RouteLink? {
            fun okName(s: String?) = s != null && s.isNotBlank() && s.length <= MAX_NAME && SAFE.matches(s)
            if (!okName(fromName) || !okName(toName)) return null
            if (!PlaceSearch.inDaejeon(fromLat, fromLng) || !PlaceSearch.inDaejeon(toLat, toLng)) return null
            val sig = signature?.takeIf { it.length <= MAX_SIGNATURE && SAFE.matches(it) }
            return RouteLink(fromName!!, fromLat, fromLng, toName!!, toLat, toLng, sig)
        }

        /** 앱이 받아서 아직 길찾기 화면이 처리하지 않은 요청 */
        val pending = MutableStateFlow<RouteLink?>(null)
    }
}

/** 경로를 알아볼 표시: "608 → 911|파라곤아파트". 위젯과 앱 길찾기가 같은 계산을 쓴다. */
fun tripSignature(trip: PlannedTrip): String {
    val net = trip.network
    val rides = trip.itinerary.legs.filterIsInstance<Leg.Ride>()
    val names = rides.joinToString(" → ") { r ->
        when (val p = net.patterns[r.pattern]) {
            is Pattern.Bus -> p.name
            is Pattern.Subway -> "1호선"
        }
    }
    val board = rides.firstOrNull()?.let { net.nodes[net.patterns[it.pattern].nodes[it.boardIndex]].name }.orEmpty()
    return "$names|$board"
}
