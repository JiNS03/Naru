package com.daejeontransit.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

/** 화면 테마. 고르기 전에는 밝게. 저장은 이름으로 하므로 순서는 화면에 보이는 순서일 뿐이다. */
enum class ThemeMode(val label: String) { LIGHT("밝게"), DARK("어둡게"), SYSTEM("휴대폰 설정 따라가기") }

/** 앱을 열면 처음 보일 탭. NEARBY 는 '내 주변'이 길찾기 탭으로 합쳐지기 전 저장값과 맞추려고 이름을 그대로 둔다. */
enum class StartTab(val route: String, val label: String) {
    FAVORITES("favorites", "즐겨찾기"),
    NEARBY("directions", "길찾기·내 주변"),
    SEARCH("search", "검색"),
    SUBWAY("subway", "지하철"),
}

/** 즐겨찾기 화면에서 처음 보일 분류 */
enum class FavoriteKind(val label: String) { ALL("전체"), SUBWAY("지하철"), BUS("버스") }

/** 마지막으로 확인한 위치. 내 주변 지도를 바로 그리는 데만 쓰고 기기 밖으로 보내지 않는다. */
data class SavedLocation(val lat: Double, val lng: Double, val atMillis: Long)

/** 기기 안에만 저장하는 개인 설정. */
class Settings(private val context: Context) {
    private val leadKey = intPreferencesKey("last_train_lead_minutes")
    private val alertsKey = booleanPreferencesKey("last_train_alerts_enabled")
    private val nearbyRadiusKey = intPreferencesKey("nearby_radius_meters")
    private val themeKey = stringPreferencesKey("theme_mode")
    private val startTabKey = stringPreferencesKey("start_tab")
    private val favKindKey = stringPreferencesKey("favorite_kind")
    private val latKey = doublePreferencesKey("last_lat")
    private val lngKey = doublePreferencesKey("last_lng")
    private val locAtKey = longPreferencesKey("last_location_at")
    private val recentKey = stringPreferencesKey("recent_searches")
    private val tabOrderKey = stringPreferencesKey("tab_order")
    private val onboardingKey = booleanPreferencesKey("onboarding_done")
    private val widgetGuideKey = booleanPreferencesKey("widget_guide_seen")
    private val maxTransfersKey = intPreferencesKey("directions_max_transfers")

    /** 길찾기 최대 환승 횟수 0~3 (기본 3 = 제한 없음, 엔진 최대). 휴대폰에만 저장. */
    val maxTransfers: Flow<Int> = context.dataStore.data.map { (it[maxTransfersKey] ?: MAX_TRANSFERS).coerceIn(0, MAX_TRANSFERS) }

    suspend fun setMaxTransfers(n: Int) {
        context.dataStore.edit { it[maxTransfersKey] = n.coerceIn(0, MAX_TRANSFERS) }
    }

    /** 처음 소개(튜토리얼)를 봤는지 */
    val onboardingDone: Flow<Boolean> = context.dataStore.data.map { it[onboardingKey] ?: false }

    suspend fun setOnboardingDone(done: Boolean) {
        context.dataStore.edit { it[onboardingKey] = done }
    }

    /** 위젯 사용법을 봤거나 안내를 닫았는지 (즐겨찾기 화면의 안내 카드를 한 번만 보여 준다) */
    val widgetGuideSeen: Flow<Boolean> = context.dataStore.data.map { it[widgetGuideKey] ?: false }

    suspend fun setWidgetGuideSeen() {
        context.dataStore.edit { it[widgetGuideKey] = true }
    }

    private val updateOnKey = booleanPreferencesKey("update_notice_enabled")
    private val updateAtKey = longPreferencesKey("update_checked_at")
    private val updateLatestKey = stringPreferencesKey("update_latest")
    private val updateDismissedKey = stringPreferencesKey("update_dismissed")

    /** 새 버전 알림을 켰는지 (기본 켜짐). 끄면 하루 한 번 확인도 하지 않는다. */
    val updateNoticeEnabled: Flow<Boolean> = context.dataStore.data.map { it[updateOnKey] ?: true }

    /** 마지막으로 확인한 최신 버전 번호 */
    val latestVersion: Flow<String?> = context.dataStore.data.map { it[updateLatestKey] }

    /** 알림 카드를 닫은 버전. 더 새 버전이 나오면 다시 알린다. */
    val dismissedVersion: Flow<String?> = context.dataStore.data.map { it[updateDismissedKey] }

    suspend fun setUpdateNoticeEnabled(on: Boolean) {
        context.dataStore.edit { it[updateOnKey] = on }
    }

    suspend fun setLatestVersion(version: String, now: Long) {
        context.dataStore.edit { it[updateLatestKey] = version; it[updateAtKey] = now }
    }

    suspend fun dismissVersion(version: String) {
        context.dataStore.edit { it[updateDismissedKey] = version }
    }

    /** 알림이 켜져 있고 마지막 확인에서 하루가 지났는지 (시계를 뒤로 돌렸을 때도 다시 확인) */
    suspend fun updateCheckDue(now: Long): Boolean {
        val p = context.dataStore.data.first()
        return (p[updateOnKey] ?: true) && now - (p[updateAtKey] ?: 0L) !in 0 until UPDATE_INTERVAL_MS
    }

    private val defaultStationKey = stringPreferencesKey("subway_default_station")
    private val lastStationKey = stringPreferencesKey("subway_last_station")

    /** 지하철 탭에서 고정으로 먼저 열 역. 없으면 null */
    val defaultStation: Flow<String?> = context.dataStore.data.map { it[defaultStationKey] }

    /** 지하철 탭을 열 때 보여 줄 역: 기본 역 → 마지막에 본 역 → null(앱 기본값) */
    suspend fun subwayStartStation(): String? = context.dataStore.data.first().let { it[defaultStationKey] ?: it[lastStationKey] }

    suspend fun setDefaultStation(name: String?) {
        context.dataStore.edit { if (name == null) it.remove(defaultStationKey) else it[defaultStationKey] = name }
    }

    suspend fun setLastStation(name: String) {
        context.dataStore.edit { it[lastStationKey] = name }
    }

    /** 하단 탭 순서 (탭 route 목록). 저장값에 없는 탭은 기본 순서대로 뒤에 붙이고, 없어진 탭은 뺀다. */
    val tabOrder: Flow<List<String>> = context.dataStore.data.map { p ->
        val saved = p[tabOrderKey]?.split(",")?.filter { it in DEFAULT_TAB_ORDER }.orEmpty().distinct()
        saved + DEFAULT_TAB_ORDER.filter { it !in saved }
    }

    suspend fun setTabOrder(routes: List<String>) {
        context.dataStore.edit { it[tabOrderKey] = routes.joinToString(",") }
    }

    /** 막차 몇 분 전에 알릴지 (10~60, 기본 30). 도보 시간은 따로 뺀다. */
    val lastTrainLeadMinutes: Flow<Int> = context.dataStore.data.map { it[leadKey] ?: DEFAULT_LEAD }

    suspend fun lastTrainLead(): Int = lastTrainLeadMinutes.first()

    suspend fun setLastTrainLead(minutes: Int) {
        context.dataStore.edit { it[leadKey] = minutes.coerceIn(10, 60) }
    }

    /** 막차 알림 전체 켜기/끄기. 끄면 즐겨찾기별 알림 설정은 남겨 두고 예약만 하지 않는다. */
    val lastTrainAlertsEnabled: Flow<Boolean> = context.dataStore.data.map { it[alertsKey] ?: true }

    suspend fun alertsEnabled(): Boolean = lastTrainAlertsEnabled.first()

    suspend fun setAlertsEnabled(on: Boolean) {
        context.dataStore.edit { it[alertsKey] = on }
    }

    /** 내 주변 탭에서 정류장을 찾을 반경(m). [NEARBY_RADIUS_CHOICES] 중 하나, 기본 300. */
    val nearbyRadiusMeters: Flow<Int> = context.dataStore.data.map { it[nearbyRadiusKey]?.coerceIn(MIN_RADIUS, MAX_RADIUS) ?: DEFAULT_RADIUS }

    suspend fun setNearbyRadius(meters: Int) {
        context.dataStore.edit { it[nearbyRadiusKey] = meters.coerceIn(MIN_RADIUS, MAX_RADIUS) }
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { p ->
        p[themeKey]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.LIGHT
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[themeKey] = mode.name }
    }

    val startTab: Flow<StartTab> = context.dataStore.data.map { p ->
        p[startTabKey]?.let { runCatching { StartTab.valueOf(it) }.getOrNull() } ?: StartTab.FAVORITES
    }

    suspend fun startTabNow(): StartTab = startTab.first()

    suspend fun setStartTab(tab: StartTab) {
        context.dataStore.edit { it[startTabKey] = tab.name }
    }

    val favoriteKind: Flow<FavoriteKind> = context.dataStore.data.map { p ->
        p[favKindKey]?.let { runCatching { FavoriteKind.valueOf(it) }.getOrNull() } ?: FavoriteKind.ALL
    }

    suspend fun setFavoriteKind(kind: FavoriteKind) {
        context.dataStore.edit { it[favKindKey] = kind.name }
    }

    /**
     * 마지막 위치. 다음에 화면을 열 때 지도를 먼저 띄우는 데만 쓴다.
     * 약 100m 단위로 줄여 저장하고, 하루가 지나면 버린다 (휴대폰 안에만 있고 백업·이전에서도 빠진다).
     */
    suspend fun lastLocation(): SavedLocation? {
        val p = context.dataStore.data.first()
        val lat = p[latKey] ?: return null
        val lng = p[lngKey] ?: return null
        val at = p[locAtKey] ?: 0L
        if (System.currentTimeMillis() - at > LOCATION_MAX_AGE_MS) {
            clearLocation()
            return null
        }
        return SavedLocation(lat, lng, at)
    }

    suspend fun saveLocation(lat: Double, lng: Double) {
        context.dataStore.edit {
            it[latKey] = coarse(lat)
            it[lngKey] = coarse(lng)
            it[locAtKey] = System.currentTimeMillis()
        }
    }

    suspend fun clearLocation() {
        context.dataStore.edit {
            it.remove(latKey)
            it.remove(lngKey)
            it.remove(locAtKey)
        }
    }

    /** 최근 검색어 (최신순, 최대 [RECENT_MAX]개). */
    val recentSearches: Flow<List<String>> = context.dataStore.data.map { p ->
        p[recentKey]?.split(RECENT_SEP)?.filter { it.isNotBlank() }.orEmpty()
    }

    suspend fun addRecentSearch(query: String) {
        val q = query.trim().take(30)
        if (q.isEmpty()) return
        context.dataStore.edit { p ->
            val old = p[recentKey]?.split(RECENT_SEP)?.filter { it.isNotBlank() }.orEmpty()
            p[recentKey] = (listOf(q) + old.filter { it != q }).take(RECENT_MAX).joinToString(RECENT_SEP)
        }
    }

    suspend fun removeRecentSearch(query: String) {
        context.dataStore.edit { p ->
            val old = p[recentKey]?.split(RECENT_SEP)?.filter { it.isNotBlank() }.orEmpty()
            p[recentKey] = old.filter { it != query }.joinToString(RECENT_SEP)
        }
    }

    suspend fun clearRecentSearches() {
        context.dataStore.edit { it.remove(recentKey) }
    }

    companion object {
        /** 길찾기 최대 환승 (RaptorEngine.MAX_TRANSFERS 와 같다) */
        const val MAX_TRANSFERS = 3
        /** 저장한 마지막 위치를 이만큼만 둔다 (24시간) */
        const val LOCATION_MAX_AGE_MS = 24 * 60 * 60 * 1000L

        /** 소수점 셋째 자리(위도 약 110m)로 줄인다 */
        fun coarse(v: Double): Double = Math.round(v * 1000.0) / 1000.0
        const val UPDATE_INTERVAL_MS = 24 * 60 * 60 * 1000L
        const val DEFAULT_LEAD = 30
        const val DEFAULT_RADIUS = 300
        const val MIN_RADIUS = 100
        const val MAX_RADIUS = 2000
        /** 내 주변 반경 선택지(m) */
        val NEARBY_RADIUS_CHOICES = listOf(100, 200, 300, 500, 1000, 2000)
        const val RECENT_MAX = 5
        val DEFAULT_TAB_ORDER = listOf("favorites", "directions", "search", "subway", "settings")
        private const val RECENT_SEP = "\n"
    }
}
