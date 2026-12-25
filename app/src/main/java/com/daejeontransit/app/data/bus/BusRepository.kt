package com.daejeontransit.app.data.bus

import com.daejeontransit.app.BuildConfig
import com.daejeontransit.app.data.directions.PlaceHit
import com.daejeontransit.app.data.directions.PlaceSearch
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * 버스 실시간 도착 정보. 공공데이터 인증키는 앱에 없다. 앱은 우리 프록시만 부른다.
 * 같은 정류장을 20초 안에 다시 물으면 메모리에 있는 결과를 돌려준다.
 */
/**
 * [onFresh]: 서버에서 새 도착 정보를 받을 때마다 불린다 (출발 시각 배우기). 캐시로 돌려줄 때는 부르지 않는다.
 */
class BusRepository(private val onFresh: suspend (stopId: String, data: StopArrivals) -> Unit = { _, _ -> }) {
    private val api: BusApi by lazy {
        val client = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            // 프록시는 다른 주소로 넘기지 않는다. 따라가면 앱 토큰 머리글이 그 주소로도 갈 수 있어 막는다.
            .followRedirects(false)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("X-App-Token", BuildConfig.PROXY_APP_TOKEN)
                    .build()
                chain.proceed(req)
            }
            .build()
        val json = Json { ignoreUnknownKeys = true }
        Retrofit.Builder()
            .baseUrl(BuildConfig.PROXY_BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(BusApi::class.java)
    }

    private val cache = ConcurrentHashMap<String, Pair<Long, StopArrivals>>()

    fun isConfigured(): Boolean = !BuildConfig.PROXY_BASE_URL.contains("example.invalid")

    suspend fun arrivals(stopId: String, force: Boolean = false): Result<StopArrivals> {
        if (!STOP_ID.matches(stopId)) return Result.failure(IllegalArgumentException("정류장 번호는 표지판의 5자리 숫자예요"))
        val now = System.currentTimeMillis()
        if (!force) {
            cache[stopId]?.let { (at, value) -> if (now - at < 20_000) return Result.success(value) }
        }
        if (!isConfigured()) return Result.failure(IllegalStateException("프록시 주소가 설정되지 않았어요 (local.properties)"))
        val result = runCatching { api.arrivals(stopId) }.onSuccess { cache[stopId] = now to it }
        result.getOrNull()?.let { runCatching { onFresh(stopId, it) } }
        return result
    }

    fun lastKnown(stopId: String): StopArrivals? = cache[stopId]?.second

    suspend fun routeBuses(routeId: String): Result<RouteBuses> {
        if (!ROUTE_ID.matches(routeId)) return Result.failure(IllegalArgumentException("노선 번호가 올바르지 않아요"))
        if (!isConfigured()) return Result.failure(IllegalStateException("프록시 주소가 설정되지 않았어요 (local.properties)"))
        return runCatching { api.routeBuses(routeId) }
    }

    private val placeCache = ConcurrentHashMap<String, List<PlaceHit>>()

    /**
     * 장소 이름 검색. 검색어만 프록시로 보내고(위치는 보내지 않는다) 결과는 앱에서 한 번 더 거른다.
     * 같은 검색어는 앱이 켜져 있는 동안 다시 묻지 않는다.
     */
    suspend fun places(raw: String): Result<List<PlaceHit>> {
        val q = PlaceSearch.normalize(raw) ?: return Result.success(emptyList())
        placeCache[q]?.let { return Result.success(it) }
        if (!isConfigured()) return Result.failure(IllegalStateException("프록시 주소가 설정되지 않았어요 (local.properties)"))
        return runCatching { PlaceSearch.sanitize(api.places(q).places) }.onSuccess {
            if (placeCache.size > 100) placeCache.clear()
            placeCache[q] = it
        }
    }

    companion object {
        /** 표지판 5자리 번호, 또는 예전에 저장한 7자리 정류소ID */
        val STOP_ID = Regex("^(\\d{5}|\\d{7})$")
        val ROUTE_ID = Regex("^\\d{8}$")
    }
}
