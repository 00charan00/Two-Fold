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

/** Fired by the single renewal alarm: shows whatever is due and arms the next alarm. Reads nothing from the intent. */
@AndroidEntryPoint
class RenewalAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: RenewalAlarmScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                scheduler.sync()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to handle renewal alarm", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.twofold.app.action.RENEWAL_FIRE"
        private const val TAG = "RenewalAlarm"
    }
}
