package com.daejeontransit.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.daejeontransit.app.alarm.LastTrainScheduler
import com.daejeontransit.app.data.Settings
import com.daejeontransit.app.data.bus.BusRepository
import com.daejeontransit.app.data.fav.AppDatabase
import com.daejeontransit.app.data.fav.FavoriteRepository
import com.daejeontransit.app.data.subway.TimetableRepository
import com.daejeontransit.app.widget.WidgetUpdater

/** 아주 작은 수동 의존성 컨테이너. 앱 규모가 커지면 Hilt로 바꾸면 된다. */
class TransitApp : Application() {
    val timetables by lazy { TimetableRepository(this) }
    val favorites by lazy { FavoriteRepository(AppDatabase.get(this).favoriteDao()) }
    val bus by lazy { BusRepository() }
    val settings by lazy { Settings(this) }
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
    }
}

val android.content.Context.transitApp: TransitApp get() = applicationContext as TransitApp
