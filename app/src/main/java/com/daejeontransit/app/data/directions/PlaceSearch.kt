package com.daejeontransit.app.data.directions

import kotlinx.serialization.Serializable
import java.text.Normalizer

/** 프록시 /places 응답 (카카오 로컬 키워드 검색을 이름·주소·분류·좌표만 남긴 것) */
@Serializable
data class PlaceResults(val query: String = "", val places: List<PlaceHit> = emptyList())

@Serializable
data class PlaceHit(
    val name: String,
    val address: String = "",
    val category: String = "",
    val lat: Double,
    val lng: Double,
)

/**
 * 길찾기 도착지용 장소 검색의 입력·출력 검증 (순수 계산, 단위 테스트 있음).
 * 서버(proxy/src/index.js)도 같은 규칙으로 한 번 더 거른다. 앱은 받은 글자를 그대로 화면 글자로만 쓰고
 * 해석·실행하지 않는다 (HTML·웹뷰·명령 없음).
 */
object PlaceSearch {
    /** 한글(자모 포함)·영문·숫자·공백과 . · - ( ) & ' 만, 1~30자. 서버 PLACE_QUERY 와 같다. */
    private val ALLOWED = Regex("""^[가-힣ㄱ-ㅎㅏ-ㅣA-Za-z0-9 .·\-()&']{1,30}$""")

    /** 대전광역시를 감싸는 사각형. 이 밖의 결과는 버린다. */
    const val MIN_LAT = 36.18
    const val MAX_LAT = 36.50
    const val MIN_LNG = 127.24
    const val MAX_LNG = 127.56

    /** 이보다 짧은 검색어는 서버에 묻지 않는다 */
    const val MIN_LENGTH = 2

    /** 검색어를 정리한다. 서버에 보내면 안 되는 글자가 있거나 너무 짧으면 null. */
    fun normalize(raw: String): String? {
        val q = Normalizer.normalize(raw, Normalizer.Form.NFC).replace(Regex("""\s+"""), " ").trim()
        return q.takeIf { it.length >= MIN_LENGTH && ALLOWED.matches(it) }
    }

    fun inDaejeon(lat: Double, lng: Double): Boolean =
        lat.isFinite() && lng.isFinite() && lat in MIN_LAT..MAX_LAT && lng in MIN_LNG..MAX_LNG

    /** 받은 결과를 한 번 더 거른다: 대전 밖·빈 이름은 빼고, 제어 문자를 지우고 길이를 자른다. */
    fun sanitize(hits: List<PlaceHit>): List<PlaceHit> = hits.asSequence()
        .filter { inDaejeon(it.lat, it.lng) }
        .map { it.copy(name = clean(it.name, 60), address = clean(it.address, 80), category = clean(it.category, 30)) }
        .filter { it.name.isNotEmpty() }
        .take(15)
        .toList()

    private fun clean(s: String, max: Int): String = s.filter { !it.isISOControl() && it != '<' && it != '>' }.trim().take(max)
}
