package com.daejeontransit.app.alarm

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.daejeontransit.app.MainActivity
import com.daejeontransit.app.R
import com.daejeontransit.app.transitApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class LastTrainReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "막차"
        val station = intent.getStringExtra(EXTRA_STATION)
        val lastClock = intent.getStringExtra(EXTRA_LAST_CLOCK).orEmpty()
        val walk = intent.getIntExtra(EXTRA_WALK, 0)

        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_STATION, station)
            putExtra(MainActivity.EXTRA_DIRECTION, intent.getStringExtra(EXTRA_DIRECTION))
        }
        val contentIntent = PendingIntent.getActivity(
            context, id.toInt(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = if (walk > 0) "막차 $lastClock · 걸어서 ${walk}분 걸려요" else "막차 $lastClock"
        val notification = NotificationCompat.Builder(context, LastTrainScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("$title 막차가 다가와요")
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            // 잠금 화면에서는 어느 역인지 숨기고 "막차 알림"만 보인다 (잠금을 풀면 전체 내용).
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, LastTrainScheduler.CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle("막차 알림")
                    .setContentText("잠금을 풀면 내용을 볼 수 있어요")
                    .build(),
            )
            .build()

        val allowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (allowed) NotificationManagerCompat.from(context).notify(id.toInt(), notification)

        // 다음 운행일 알림을 다시 예약한다.
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try { context.transitApp.lastTrainScheduler.rescheduleAll() } finally { pending.finish() }
        }
    }

    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_STATION = "station"
        const val EXTRA_DIRECTION = "direction"
        const val EXTRA_LAST_CLOCK = "last_clock"
        const val EXTRA_WALK = "walk"
    }
}
