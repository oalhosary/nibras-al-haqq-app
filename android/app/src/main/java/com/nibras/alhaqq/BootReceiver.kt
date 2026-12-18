package com.nibras.alhaqq

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmScheduler(context).scheduleDhikrTextReminders()
        AlarmScheduler(context).scheduleFridayKahf()
    }
}
