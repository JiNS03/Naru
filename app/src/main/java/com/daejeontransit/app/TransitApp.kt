package com.daejeontransit.app

import com.daejeontransit.app.data.bus.BusVehicles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.kakao.vectormap.KakaoMapSdk
import com.daejeontransit.app.alarm.LastTrainScheduler
import com.daejeontransit.app.data.Settings
import com.daejeontransit.app.data.UpdateChecker
import com.daejeontransit.app.data.bus.BusNetworkRepository
import com.daejeontransit.app.data.bus.BusRepository
import com.daejeontransit.app.data.bus.DepartureLog
import com.daejeontransit.app.data.directions.DirectionsRepository
import com.daejeontransit.app.data.fav.AppDatabase
import com.daejeontransit.app.data.fav.FavoriteRepository
import com.daejeontransit.app.data.subway.TimetableRepository
import com.daejeontransit.app.widget.WidgetUpdater

/** 아주 작은 수동 의존성 컨테이너. 앱 규모가 커지면 Hilt로 바꾸면 된다. */
class TransitApp : Application() {
    private val preloadScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val timetables by lazy { TimetableRepository(this) }
    val favorites by lazy { FavoriteRepository(AppDatabase.get(this).favoriteDao()) }
    /** 실제 출발 시각 기록 (휴대폰 안에만) */
    val departures by lazy { DepartureLog(this) }
    val bus by lazy {
        BusRepository { stopId, data ->
            departures.observe(stopId, data) { timetables.dayTypeFor(it).key }
            WidgetUpdater.nudge(this)
        }
    }
    val busNetwork by lazy { BusNetworkRepository(this) }
    /** 저상버스 차량 목록 (앱 내장) */
    val vehicles by lazy { BusVehicles(this) }
    val directions by lazy { DirectionsRepository(this, busNetwork, timetables) }
    /** 출발 전 버스가 정류장에 올 예상 시각 계산 */
    val eta by lazy { com.daejeontransit.app.data.bus.BusEta(busNetwork, directions) }
    val settings by lazy { Settings(this) }
    /** GitHub 릴리스 새 버전 확인 */
    val updates by lazy { UpdateChecker(this, settings) }
    val lastTrainScheduler by lazy { LastTrainScheduler(this) }

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(
            LastTrainScheduler.CHANNEL_ID,
            getString(R.string.channel_last_train),
            NotificationManager.IMPORTANCE_HIGH,
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        WidgetUpdater.schedulePeriodic(this)
        // 내 주변·검색을 처음 열 때 기다리지 않도록 정류장·노선 데이터를 미리 읽어 둔다.
        preloadScope.launch { busNetwork.isAvailable() }
        preloadScope.launch { vehicles.index }
        // 카카오맵은 키가 있을 때만 켠다. 키가 없으면 내 주변 탭은 목록만 보여 준다.
        if (BuildConfig.KAKAO_NATIVE_APP_KEY.isNotBlank()) KakaoMapSdk.init(this, BuildConfig.KAKAO_NATIVE_APP_KEY)
    }
}

val android.content.Context.transitApp: TransitApp get() = applicationContext as TransitApp
