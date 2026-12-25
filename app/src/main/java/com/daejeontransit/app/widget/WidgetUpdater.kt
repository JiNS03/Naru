package com.daejeontransit.app.widget

import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.appwidget.state.getAppWidgetState
import java.util.concurrent.ConcurrentHashMap
import androidx.glance.GlanceId
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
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
 * - 버스: 받은 정보를 2분까지 다시 쓰며 화면이 켜져 있는 동안 1분마다 남은 시간을 줄여 보여 준다.
 *   서버에는 2분이 지났을 때, 15분 주기 WorkManager, 위젯을 눌렀을 때만 묻는다.
 *   앱에서 도착 정보를 새로 받으면 위젯도 그 정보로 바로 다시 그린다 ([nudge]).
 * - 위젯마다 설정([WidgetConfig])이 따로 있다.
 */
object WidgetUpdater {
    private const val WORK_NAME = "widget_refresh"

    /** 화면이 닫힌 뒤에도 끝내야 하는 위젯 갱신용 (설정 저장 직후 등) */
    val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val lastNudge = java.util.concurrent.atomic.AtomicLong(0)

    /**
     * 앱이 버스 도착 정보를 새로 받았을 때 위젯도 그 정보로 다시 그린다 (15초에 한 번까지).
     * 위젯은 받은 지 2분 안의 정보를 그대로 쓰므로 서버에 또 묻지 않는다.
     */
    fun nudge(context: Context) {
        val now = System.currentTimeMillis()
        val last = lastNudge.get()
        if (now - last < 15_000 || !lastNudge.compareAndSet(last, now)) return
        background.launch { runCatching { if (allIds(context).isNotEmpty()) updateNow(context) } }
    }

    /** 모든 위젯을 다시 계산해 그린다 (갱신 신호를 바꿔야 떠 있는 위젯도 새로 계산한다). */
    suspend fun updateNow(context: Context) {
        allIds(context).forEach { bump(context, it) }
    }

    /** 기본 위젯과 경로 위젯 전부 */
    suspend fun allIds(context: Context): List<GlanceId> {
        val m = GlanceAppWidgetManager(context)
        return m.getGlanceIds(TransitWidget::class.java) + m.getGlanceIds(TransitRouteWidget::class.java)
    }

    /** 이 위젯이 기본 위젯인지 경로 위젯인지 (홈 화면 위젯 번호의 제공자로 구분) */
    suspend fun widgetFor(context: Context, id: GlanceId): androidx.glance.appwidget.GlanceAppWidget {
        val routeIds = GlanceAppWidgetManager(context).getGlanceIds(TransitRouteWidget::class.java)
        return if (id in routeIds) TransitRouteWidget() else TransitWidget()
    }

    /** 위젯 하나를 다시 계산해 그린다. */
    suspend fun bump(context: Context, id: GlanceId) {
        updateAppWidgetState(context, id) { it[WidgetConfig.TICK] = System.currentTimeMillis() }
        widgetFor(context, id).update(context, id)
    }

    fun schedulePeriodic(context: Context) {
        val req = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** 위젯마다 다음에 다시 그려야 하는 시각. 알람은 하나라서 가장 이른 시각으로 맞춘다. */
    private val nextByWidget = ConcurrentHashMap<GlanceId, LocalDateTime>()

    /**
     * [id] 위젯이 [nextChange] 에 다시 그려지길 원한다 (null 이면 필요 없음).
     * 예전에는 위젯마다 알람을 덮어써서, 지하철 없는 위젯이 다른 위젯의 1분 갱신을 꺼 버릴 수 있었다.
     */
    suspend fun scheduleTick(context: Context, id: GlanceId, nextChange: LocalDateTime?) {
        val ids = allIds(context).toSet()
        nextByWidget.keys.retainAll(ids)
        if (nextChange != null && id in ids) nextByWidget[id] = nextChange else nextByWidget.remove(id)

        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            context, 0, Intent(context, WidgetTickReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val now = LocalDateTime.now()
        val wake = nextByWidget.values.filter { it.isAfter(now.minusMinutes(1)) }.minOrNull()
        if (wake == null) {
            am.cancel(pi)
            return
        }
        // 화면이 꺼져 있으면 깨우지 않는다 (RTC). 켜면 바로 맞춰진다.
        val at = if (wake.isAfter(now)) wake else now.plusSeconds(5)
        am.setAndAllowWhileIdle(AlarmManager.RTC, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
    }

    /**
     * 위젯마다 버스 정보를 새로 받고 다시 그린다 (15분 주기 작업).
     * 버스가 다니지 않는 새벽([isBusQuietHour])에는 받지 않고 다시 그리기만 한다 (버스 정보 호출 한도 아끼기).
     * 위젯의 ↻ 버튼은 새벽에도 받는다.
     */
    suspend fun refreshAll(context: Context, now: java.time.LocalTime = java.time.LocalTime.now()) {
        val manager = GlanceAppWidgetManager(context)
        val ids = manager.getGlanceIds(TransitWidget::class.java)
        val routeIds = manager.getGlanceIds(TransitRouteWidget::class.java)
        if (ids.isEmpty() && routeIds.isEmpty()) return
        if (isBusQuietHour(now)) {
            updateNow(context)
            return
        }
        ids.forEach { id ->
            val config = WidgetConfig.read(getAppWidgetState(context, PreferencesGlanceStateDefinition, id))
            runCatching { refreshBus(context, config) }
        }
        routeIds.forEach { id ->
            runCatching { RouteWidgetData.refresh(context, RouteWidgetConfig.read(getAppWidgetState(context, PreferencesGlanceStateDefinition, id))) }
        }
        updateNow(context)
    }
}

/**
 * 대전 시내버스가 다니지 않는 새벽 1시 30분~4시 59분.
 * 내장 시간표(bus_timetable.json, 2026-12-04)의 기점 출발은 가장 이른 것이 5:25, 가장 늦은 것이 23:40 이라
 * 막차가 종점까지 가는 시간을 넉넉히 잡았다.
 */
internal fun isBusQuietHour(t: java.time.LocalTime): Boolean = (t.hour == 1 && t.minute >= 30) || t.hour in 2..4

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
        WidgetUpdater.refreshAll(applicationContext)
        return Result.success()
    }
}
