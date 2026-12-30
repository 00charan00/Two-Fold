package com.twofold.app.data.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Fired by the single office alarm: shows whatever is due and arms the next alarm. Reads nothing from the intent. */
@AndroidEntryPoint
class OfficeAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: OfficeAlarmScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                scheduler.sync()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to handle office alarm", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.twofold.app.action.OFFICE_FIRE"
        private const val TAG = "OfficeAlarm"
    }
}
