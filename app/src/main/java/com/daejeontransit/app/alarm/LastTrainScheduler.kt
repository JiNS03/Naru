package com.daejeontransit.app.alarm

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.data.subway.Direction
import com.daejeontransit.app.data.subway.TimetableEngine
import com.daejeontransit.app.transitApp
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 막차 알림 예약. 시간표 기반이라 서버 없이 기기 안에서 예약한다.
 * 알림 시각 = 막차 - 도보 시간 - 미리 알림(기본 30분).
 */
class LastTrainScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)
    private val prefs = context.getSharedPreferences("last_train_alarms", Context.MODE_PRIVATE)

    suspend fun rescheduleAll() {
        val app = context.transitApp
        val lead = app.settings.lastTrainLead()
        // 설정에서 막차 알림을 모두 끄면 대상이 없는 것으로 보고 예약된 알림을 전부 취소한다.
        val targets = if (!app.settings.alertsEnabled()) emptyList()
        else app.favorites.all().filter { it.type == FavoriteType.SUBWAY && it.lastTrainAlert && it.direction != null }

        // 지난번에 예약했지만 이제 대상이 아닌 알림은 취소한다.
        val previous = prefs.getStringSet(KEY_IDS, emptySet()).orEmpty()
        val current = targets.map { it.id.toString() }.toSet()
        (previous - current).forEach { cancel(it.toLong()) }
        prefs.edit().putStringSet(KEY_IDS, current).apply()

        val now = LocalDateTime.now()
        for (fav in targets) {
            val direction = Direction.valueOf(fav.direction!!)
            var serviceDate = TimetableEngine.serviceDate(now)
            var trigger: LocalDateTime? = null
            var lastClock = ""
            // 오늘 알림 시각이 이미 지났으면 다음 운행일로 넘긴다.
            for (attempt in 0 until 2) {
                val deps = app.timetables.departures(fav.placeKey, direction, serviceDate.atTime(12, 0))
                val last = TimetableEngine.lastTrain(deps)
                if (last != null) {
                    val at = TimetableEngine.toDateTime(serviceDate, last.minuteOfServiceDay - fav.walkMinutes - lead)
                    if (at.isAfter(now)) {
                        trigger = at
                        lastClock = last.clock
                        break
                    }
                }
                serviceDate = serviceDate.plusDays(1)
            }
            trigger?.let { schedule(fav.id, fav.title, fav.placeKey, direction, lastClock, fav.walkMinutes, it) }
        }
    }

    private fun pendingIntent(id: Long, intent: Intent? = null): PendingIntent {
        val i = intent ?: Intent(context, LastTrainReceiver::class.java)
        return PendingIntent.getBroadcast(
            context, id.toInt(), i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    // 정확한 알람은 안드로이드 11 이하(권한 필요 없음)에서만 쓴다. lint 는 버전 분기를 따라가지 못한다.
    @SuppressLint("MissingPermission")
    private fun schedule(
        id: Long, title: String, station: String, direction: Direction,
        lastClock: String, walk: Int, at: LocalDateTime,
    ) {
        val intent = Intent(context, LastTrainReceiver::class.java).apply {
            putExtra(LastTrainReceiver.EXTRA_ID, id)
            putExtra(LastTrainReceiver.EXTRA_TITLE, title)
            putExtra(LastTrainReceiver.EXTRA_STATION, station)
            putExtra(LastTrainReceiver.EXTRA_DIRECTION, direction.name)
            putExtra(LastTrainReceiver.EXTRA_LAST_CLOCK, lastClock)
            putExtra(LastTrainReceiver.EXTRA_WALK, walk)
        }
        val pi = pendingIntent(id, intent)
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // 정확한 알람 권한(SCHEDULE_EXACT_ALARM)은 요청하지 않는다 (Play 정책: 알람·캘린더 앱 전용).
        // 안드로이드 11 이하는 권한 없이 정확한 알람이 되고, 12 이상은 5분 창으로 울린다.
        if (Build.VERSION.SDK_INT < 31) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        } else {
            // 정확한 알람 권한이 없으면 최대 5분 앞당겨 울리도록 창을 준다.
            alarmManager.setWindow(AlarmManager.RTC_WAKEUP, millis - 5 * 60_000, 5 * 60_000, pi)
        }
    }

    private fun cancel(id: Long) = alarmManager.cancel(pendingIntent(id))

    companion object {
        const val CHANNEL_ID = "last_train"
        private const val KEY_IDS = "scheduled_ids"
    }
}
