package com.daejeontransit.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * 위젯 갱신 전략
 * - 지하철: 다음 출발까지 1분마다 숫자가 줄어야 하므로, 위젯을 그릴 때마다 '다음 분'에 한 번 더 그리도록 예약한다.
 *   (정확한 알람이 아니라서 절전 중에는 몇 분 늦을 수 있다. 화면을 켜면 바로 맞춰진다.)
 * - 버스: 15분 주기 WorkManager + 위젯을 누르면 즉시 새로고침.
 */
object WidgetUpdater {
    private const val WORK_NAME = "widget_refresh"

    suspend fun updateNow(context: Context) {
        TransitWidget().updateAll(context)
    }

    fun schedulePeriodic(context: Context) {
        val req = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** 위젯이 하나라도 있을 때만 다음 분에 다시 그린다. 다음 열차가 30분 넘게 남았으면 그 5분 전까지 쉰다. */
    suspend fun scheduleTick(context: Context, nextChange: LocalDateTime?) {
        val hasWidgets = GlanceAppWidgetManager(context).getGlanceIds(TransitWidget::class.java).isNotEmpty()
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            context, 0, Intent(context, WidgetTickReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (!hasWidgets || nextChange == null) {
            am.cancel(pi)
            return
        }
        val now = LocalDateTime.now()
        val nextMinute = now.withSecond(0).withNano(0).plusMinutes(1)
        val wake = if (nextChange.isAfter(now.plusMinutes(30))) nextChange.minusMinutes(5) else nextMinute
        val millis = wake.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setAndAllowWhileIdle(AlarmManager.RTC, millis, pi)
    }
}

class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try { WidgetUpdater.updateNow(context) } finally { pending.finish() }
        }
    }
}

class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        WidgetUpdater.updateNow(applicationContext)
        return Result.success()
    }
}
