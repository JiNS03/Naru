package com.daejeontransit.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 재부팅·앱 업데이트 뒤에는 예약된 알람이 사라지므로 다시 건다. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                context.transitApp.lastTrainScheduler.rescheduleAll()
                WidgetUpdater.updateNow(context)
            } finally {
                pending.finish()
            }
        }
    }
}
